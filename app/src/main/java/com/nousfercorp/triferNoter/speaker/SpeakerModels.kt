package com.nousfercorp.triferNoter.speaker

import com.nousfercorp.triferNoter.asr.Downloader
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.security.MessageDigest

class SpeakerModels(private val dir: File, private val onInstalled: () -> Unit = {}) {
    val segmentation = File(dir, "model.int8.onnx")
    val embedding = File(dir, "campplus.onnx")

    fun install(report: (String) -> Unit) {
        dir.mkdirs()
        if (!verified(segmentation, SEG)) {
            val archive = File(dir, "model.tar.bz2")
            fetch(archive, "speaker-segmentation-models/sherpa-onnx-pyannote-segmentation-3-0.tar.bz2",
                ARCHIVE, 6958444, report)
            TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered())).use { tar ->
                while (true) {
                    val entry = tar.nextEntry ?: error("Model segmentasi tidak ditemukan")
                    if (entry.name.endsWith("/model.int8.onnx")) {
                        segmentation.outputStream().use { tar.copyTo(it) }
                        break
                    }
                }
            }
            check(verified(segmentation, SEG))
            archive.delete()
        }
        fetch(embedding, "speaker-recongition-models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx",
            VOICE, 29596979, report)
        runCatching { onInstalled() }
    }

    private fun fetch(file: File, path: String, hash: String, size: Long, report: (String) -> Unit) {
        if (verified(file, hash)) return
        val part = File(dir, file.name + ".part")
        if (part.length() >= size && !verified(part, hash)) part.delete()
        if (part.length() < size) {
            Downloader.download("https://github.com/k2-fsa/sherpa-onnx/releases/download/$path", part, file.name) {
                report("Unduh ${file.name} ${part.length() * 100 / size}%")
            }
        }
        if (!verified(part, hash)) {
            part.delete()
            error("SHA-256 tidak cocok. Coba lagi.")
        }
        check(part.renameTo(file))
    }

    companion object {
        private const val SEG = "d582f4b4c6b48205de7e0643c57df0df5615a3c176189be3fc461e9d18827b5d"
        private const val ARCHIVE = "24615ee884c897d9d2ba09bb4d30da6bb1b15e685065962db5b02e76e4996488"
        private const val VOICE = "98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5"

        fun verified(file: File, hash: String): Boolean {
            if (!file.isFile) return false
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) } == hash
        }
    }
}
