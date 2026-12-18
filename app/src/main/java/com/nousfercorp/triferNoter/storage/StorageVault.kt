package com.nousfercorp.triferNoter.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import com.nousfercorp.triferNoter.data.db.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Salinan pemulihan di folder SAF pilihan pengguna. Data kerja tetap berada di private app storage. */
class StorageVault(private val context: Context) {
    private data class BackupSnapshot(
        val recordings: List<Recording>, val chunks: List<Chunk>, val segments: List<Segment>,
        val bookmarks: List<Bookmark>, val speakers: List<SpeakerRecord>,
    )

    private val prefs = context.getSharedPreferences("storage_vault", Context.MODE_PRIVATE)
    fun selectedTree(): Uri? = prefs.getString("tree_uri", null)?.let(Uri::parse)
    fun saveTree(uri: Uri) { prefs.edit().putString("tree_uri", uri.toString()).apply() }

    fun mirrorModels() {
        val tree = selectedTree() ?: return
        val modelRoot = File(context.filesDir, "models")
        mirrorDirectory(tree, "models", modelRoot)
        mirrorDirectory(tree, "speaker-models", File(context.noBackupFilesDir, "speakers"))
    }

    fun restoreModels() {
        val tree = selectedTree() ?: return
        restoreDirectory(tree, "models", File(context.filesDir, "models"))
        restoreDirectory(tree, "speaker-models", File(context.noBackupFilesDir, "speakers"))
    }

    suspend fun backupDatabase(db: AppDatabase) {
        val tree = selectedTree() ?: return
        val snapshot = db.withTransaction {
            BackupSnapshot(
                db.recordingDao().getAllForBackup(), db.chunkDao().getAllForBackup(),
                db.segmentDao().getAllForBackup(), db.bookmarkDao().getAllForBackup(),
                db.speakerDao().getAllForBackup(),
            )
        }
        val recordings = snapshot.recordings.filter { StorageBackupPolicy.canBackupRecording(it.status) }
        val recordingIds = recordings.mapTo(HashSet()) { it.id }
        val chunks = snapshot.chunks.filter { it.recordingId in recordingIds }
        val segments = snapshot.segments.filter { it.recordingId in recordingIds }
        val bookmarks = snapshot.bookmarks.filter { it.recordingId in recordingIds }
        val speakers = snapshot.speakers.filter { it.recordingId in recordingIds }
        // Jangan salin WAV yang masih ditulis atau proses transkripsi/refine yang sedang berjalan.
        recordings.forEach { rec -> rec.audioPath?.let { path -> File(path).takeIf(File::isFile)?.let { mirrorFile(tree, "audio", "${rec.id}.wav", it) } } }

        val root = JSONObject().put("format", 1)
        root.put("recordings", JSONArray().apply { recordings.forEach { put(JSONObject()
            .put("id", it.id).put("title", it.title).put("createdAt", it.createdAt).put("durationMs", it.durationMs)
            .put("status", it.status).put("audioFile", if (it.audioPath == null) JSONObject.NULL else "${it.id}.wav")
            .put("language", it.language).put("error", it.error ?: JSONObject.NULL)) } })
        root.put("chunks", JSONArray().apply { chunks.forEach { put(JSONObject().put("id", it.id).put("recordingId", it.recordingId)
            .put("chunkIndex", it.chunkIndex).put("startMs", it.startMs).put("endMs", it.endMs).put("filePath", it.filePath).put("sttState", it.sttState)) } })
        root.put("segments", JSONArray().apply { segments.forEach { put(JSONObject().put("id", it.id).put("recordingId", it.recordingId)
            .put("startMs", it.startMs).put("endMs", it.endMs).put("text", it.text).put("edited", it.edited)) } })
        root.put("bookmarks", JSONArray().apply { bookmarks.forEach { put(JSONObject().put("id", it.id).put("recordingId", it.recordingId).put("timeMs", it.timeMs).put("label", it.label)) } })
        root.put("speakers", JSONArray().apply { speakers.forEach { put(JSONObject().put("recordingId", it.recordingId).put("status", it.status).put("payload", it.payload)) } })
        val payload = root.toString()
        val digest = sha256(payload)
        val backupKey = "database_hash_${sha256(tree.toString())}"
        val existingBackup = findChild(tree, "database", "trifer-noter-backup.json")
        if (prefs.getString(backupKey, null) == digest && existingBackup != null) return
        val file = existingBackup ?: ensureFile(tree, "database", "trifer-noter-backup.json", "application/json")
        val output = context.contentResolver.openOutputStream(file, "wt") ?: error("Tidak dapat menulis backup database")
        output.bufferedWriter().use { it.write(payload) }
        prefs.edit().putString(backupKey, digest).apply()
    }

    /** Restore only into a fresh local DB, so an existing install can never be overwritten accidentally. */
    suspend fun restoreDatabaseIfEmpty(db: AppDatabase): Int {
        val tree = selectedTree() ?: return 0
        val fileUri = findChild(tree, "database", "trifer-noter-backup.json") ?: return 0
        val json = context.contentResolver.openInputStream(fileUri)?.bufferedReader()?.use { JSONObject(it.readText()) } ?: return 0
        require(json.optInt("format") == 1) { "Format backup tidak didukung" }
        if (db.recordingDao().getAllForBackup().isNotEmpty()) return 0
        val rows = json.getJSONArray("recordings")
        val restored = ArrayList<Recording>()
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i); val id = o.getLong("id")
            val internalAudio = File(File(context.filesDir, "recordings").apply { mkdirs() }, "$id.wav")
            val backupAudio = findChild(tree, "audio", "$id.wav")
            if (backupAudio != null) context.contentResolver.openInputStream(backupAudio)?.use { input ->
                internalAudio.outputStream().use { output -> input.copyTo(output) }
            }
            restored += Recording(id, o.getString("title"), o.getLong("createdAt"), o.optLong("durationMs"), o.optString("status"),
                internalAudio.takeIf { it.exists() }?.absolutePath, o.optString("language", "id"), o.optString("error").takeIf { it.isNotEmpty() && it != "null" })
        }
        fun array(name: String) = json.optJSONArray(name) ?: JSONArray()
        val chunks = (0 until array("chunks").length()).map { i -> array("chunks").getJSONObject(i).let { o ->
            Chunk(o.getLong("id"), o.getLong("recordingId"), o.getInt("chunkIndex"), o.getLong("startMs"), o.getLong("endMs"), o.getString("filePath"), o.optString("sttState", "BELUM")) } }
        val segments = (0 until array("segments").length()).map { i -> array("segments").getJSONObject(i).let { o ->
            Segment(o.getLong("id"), o.getLong("recordingId"), o.getLong("startMs"), o.getLong("endMs"), o.getString("text"), o.optBoolean("edited")) } }
        val bookmarks = (0 until array("bookmarks").length()).map { i -> array("bookmarks").getJSONObject(i).let { o ->
            Bookmark(o.getLong("id"), o.getLong("recordingId"), o.getLong("timeMs"), o.optString("label")) } }
        val speakers = (0 until array("speakers").length()).map { i -> array("speakers").getJSONObject(i).let { o ->
            SpeakerRecord(o.getLong("recordingId"), o.getString("status"), o.getString("payload")) } }
        db.withTransaction {
            if (db.recordingDao().getAllForBackup().isNotEmpty()) return@withTransaction
            db.recordingDao().insertAll(restored)
            db.chunkDao().insertAll(chunks)
            db.segmentDao().insertAll(segments)
            db.bookmarkDao().insertAll(bookmarks)
            db.speakerDao().saveAll(speakers)
        }
        return restored.size
    }

    private fun mirrorDirectory(tree: Uri, folder: String, source: File) {
        if (!source.exists()) return
        source.walkTopDown().filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".restore.part") }.forEach { file ->
            val relative = file.relativeTo(source).invariantSeparatorsPath
            val parts = relative.split('/')
            var parent = folder
            parts.dropLast(1).forEach { parent = "$parent/$it" }
            mirrorFile(tree, parent, parts.last(), file)
        }
    }

    private fun restoreDirectory(tree: Uri, folder: String, target: File) {
        val folderUri = ensurePath(tree, folder, directory = true)
        copyTree(folderUri, target)
    }

    private fun copyTree(folderUri: Uri, target: File) {
        target.mkdirs()
        val docId = DocumentsContract.getDocumentId(folderUri)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folderUri, docId)
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0); val name = cursor.getString(1); val mime = cursor.getString(2)
                val uri = DocumentsContract.buildDocumentUriUsingTree(folderUri, id)
                val out = File(target, name)
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) copyTree(uri, out)
                else if (!out.exists() || out.length() == 0L) {
                    val part = File(target, "$name.restore.part").apply { delete() }
                    val inputStream = context.contentResolver.openInputStream(uri) ?: error("Tidak dapat membaca model $name")
                    inputStream.use { input ->
                        part.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (!part.renameTo(out)) error("Gagal memulihkan model $name")
                }
            }
        }
    }

    private fun mirrorFile(tree: Uri, folder: String, name: String, source: File) {
        val key = "mirror_${sha256("${tree}/$folder/$name") }"
        val fingerprint = "${source.length()}:${source.lastModified()}"
        val existing = findChild(tree, folder, name)
        if (prefs.getString(key, null) == fingerprint && existing != null) return
        val destination = existing ?: ensureFile(tree, folder, name, "application/octet-stream")
        val output = context.contentResolver.openOutputStream(destination, "wt") ?: error("Tidak dapat menulis $name")
        output.use { out -> source.inputStream().use { it.copyTo(out) } }
        prefs.edit().putString(key, fingerprint).apply()
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }

    private fun ensureFile(tree: Uri, folder: String, name: String, mime: String): Uri {
        val parent = ensurePath(tree, folder, directory = true)
        return findChild(parent, name) ?: DocumentsContract.createDocument(context.contentResolver, parent, mime, name)
            ?: error("Tidak dapat membuat $name di folder pilihan")
    }

    private fun ensurePath(tree: Uri, path: String, directory: Boolean): Uri {
        var current = tree
        if (path.isBlank()) return current
        for (part in path.split('/')) {
            current = findChild(current, part) ?: DocumentsContract.createDocument(context.contentResolver, current,
                if (directory || part != path.substringAfterLast('/')) DocumentsContract.Document.MIME_TYPE_DIR else "application/octet-stream", part)
                ?: error("Tidak dapat membuat folder $part")
        }
        return current
    }

    private fun findChild(parent: Uri, name: String): Uri? {
        val parentId = runCatching { DocumentsContract.getDocumentId(parent) }.getOrNull() ?: return null
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent, parentId)
        context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) if (c.getString(1) == name) return DocumentsContract.buildDocumentUriUsingTree(parent, c.getString(0))
        }
        return null
    }

    private fun findChild(tree: Uri, folder: String, name: String): Uri? {
        var parent = tree
        for (part in folder.split('/')) parent = findChild(parent, part) ?: return null
        return findChild(parent, name)
    }
}
