package com.nousfercorp.triferNoter
import com.nousfercorp.triferNoter.audio.WavWriter
import kotlinx.coroutines.*
import java.io.RandomAccessFile

import com.nousfercorp.triferNoter.data.db.*
import com.nousfercorp.triferNoter.speaker.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.sql.DriverManager

class SpeakerTest {
    private val a = Person(0, "Ana", 1)
    private val b = Person(1, "Budi", 2)
    private val data = Speakers(listOf(a, b), listOf(
        Turn(0, 2000, 0), Turn(500, 700, 1), Turn(2000, 3000, 1), Turn(10799000, 10800000, 0),
    ))
    private val s = Segment(42, 1, 0, 3000, "Selamat pagi, Pak.")

    @Test fun overlapAndInterruptions() {
        assertEquals(listOf(a), data.labels(1, 0, 2000))
        assertTrue(data.labels(1, 550, 650).isEmpty())
        assertEquals(listOf(a), data.labels(1, 700, 2000))
        assertEquals(listOf(b), data.labels(1, 2000, 3000))
    }

    @Test fun nearestRequiresNoOverlapAndRespectsLimit() {
        val nearest = data.copy(fillNearest = true, maxNearestMs = 1000)
        assertEquals("nearest", nearest.assignment(1, 3100, 3200).method)
        assertEquals("no_overlap", nearest.assignment(1, 5000, 5100).reason)
        assertEquals("low_coverage", nearest.assignment(1, 2900, 5000).reason)
        assertEquals("no_overlap", data.assignment(1, 3000, 5000, minimumCoverage = 0.0).reason)
    }

    @Test fun overlapDurationIsAggregatedBySpeakerWithoutDoubleCounting() {
        val diarization = Speakers(listOf(a, b), listOf(
            Turn(0, 800, 0), Turn(400, 1200, 0), Turn(1200, 1800, 1),
        ))
        val assigned = diarization.assignment(9, 0, 1800, minimumCoverage = 0.6)
        assertEquals(0, assigned.speakerId)
        assertEquals(1200, assigned.overlapMs)
        assertEquals(2.0 / 3.0, assigned.coverage, 0.0001)
        assertEquals("low_coverage", diarization.assignment(9, 0, 1800, minimumCoverage = 0.7).reason)
    }

    @Test fun zeroCoverageNeverLabelsSilenceAndEqualSpeakersStayUnknown() {
        val overlap = Speakers(listOf(a, b), listOf(Turn(0, 500, 0), Turn(0, 500, 1)))
        assertEquals("tie", overlap.assignment(7, 0, 500, minimumCoverage = 0.0).reason)
        assertEquals("no_overlap", overlap.assignment(7, 1000, 1500, minimumCoverage = 0.0).reason)
    }

    @Test fun configurationValuesAreValidatedAndNonFiniteNumbersReset() {
        val safe = DiarizationSettings(
            speakerCount = 99, threshold = Float.NaN, minimumCoverage = Double.POSITIVE_INFINITY,
            maxNearestMs = -10, preset = "not-a-preset",
        ).validated()
        assertEquals(12, safe.speakerCount)
        assertEquals(.9f, safe.threshold)
        assertEquals(.25, safe.minimumCoverage, 0.0)
        assertEquals(0L, safe.maxNearestMs)
        assertEquals("Default", safe.preset)
        assertEquals(0f, DiarizationSettings(threshold = -1f).validated().threshold)
        assertEquals(1.0, DiarizationSettings(minimumCoverage = 2.0).validated().minimumCoverage, 0.0)
    }

    @Test fun diagnosticsExportActualAssignmentMethodsAndActivity() {
        val diagnosticData = Speakers(listOf(a, b), listOf(
            Turn(0, 1000, 0), Turn(500, 1500, 1), Turn(1000, 1800, 0),
        ))
        val near = Segment(98, 1, 2500, 3000, "Baru selesai")
        val unknown = Segment(99, 1, 5000, 6000, "Tidak ada suara")
        val json = JSONObject(SpeakerDiagnostics.export(diagnosticData, listOf(s, near, unknown),
            DiarizationSettings(enabled = true, fillNearest = true), 6000, "diagnostic-json"))
        assertEquals(6000L, json.getLong("audio_duration_ms"))
        assertEquals(1800L, json.getLong("detected_speech_duration_ms"))
        assertEquals(1, json.getInt("unknown_segment_count"))
        assertEquals(1000L, json.getLong("unknown_transcription_duration_ms"))
        assertEquals("Pyannote 3.0 INT8", json.getString("model_segmentation"))
        val rows = json.getJSONArray("transcript_assignments")
        assertEquals("overlap", rows.getJSONObject(0).getString("assignment_method"))
        assertEquals("nearest", rows.getJSONObject(1).getString("assignment_method"))
        assertTrue(SpeakerDiagnostics.export(diagnosticData, listOf(s), DiarizationSettings(), 3000,
            "diagnostic-csv").contains("coverage_ratio"))
    }

    @Test fun uncertainSilenceAndReturnAfterThreeHours() {
        assertTrue(data.labels(1, 3000, 5000).isEmpty())
        assertTrue(data.labels(1, 2900, 5000).isEmpty())
        assertTrue(data.labels(1, 0, 0).isEmpty())
        assertEquals(listOf(a), data.labels(1, 10799000, 10800000))
    }

    @Test fun oneToSixReturningVoices() {
        for (count in 1..6) {
            val index = VoiceIndex(count)
            fun voice(i: Int) = FloatArray(count) { if (it == i) 1f else 0f }
            repeat(count) { assertEquals(it, index.match(voice(it), emptySet())) }
            for (i in count - 1 downTo 0) assertEquals(i, index.match(voice(i), emptySet()))
            assertEquals(count, index.size)
            assertNull(index.match(FloatArray(count), emptySet()))
        }
    }

    @Test fun persistRenameReassignAndMerge() {
        val edited = data.copy(edits = mapOf(42L to 1)).rename(1, "Kepala Divisi")
        val restored = edited.record(1, "Selesai").decode()
        assertEquals(edited, restored)
        assertEquals("Kepala Divisi", restored.labels(42, 0, 500).label())
        val merged = restored.merge(1, 0)
        assertEquals(listOf(a), merged.labels(42, 0, 3000))
        assertEquals(listOf(a), merged.labels(99, 0, 3000))
    }

    @Test fun indonesianMixedTextExportedOnce() {
        for (format in listOf("txt", "md", "srt", "json")) {
            val text = data.export(listOf(s), format, true)
            assertEquals(2, text.split(s.text).size)
            assertTrue(text.contains("Ana"))
            assertFalse(data.export(listOf(s), format, false).contains("Ana"))
            if (format == "json") assertEquals(s.text, JSONArray(text).getJSONObject(0).getString("text"))
            if (format == "srt") assertTrue(text.contains("00:00:00,000 --> 00:00:03,000"))
        }
    }

    @Test fun missingAndCorruptFiles() {
        val file = File.createTempFile("model", ".onnx")
        try {
            val hash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
            assertTrue(SpeakerModels.verified(file, hash))
            file.writeText("corrupt")
            assertFalse(SpeakerModels.verified(file, hash))
            file.delete()
            assertFalse(SpeakerModels.verified(file, hash))
        } finally { file.delete() }
    }

    @Test fun migrateRealV1TablesAndCascade() {
        val schema = File("schemas/com.nousfercorp.triferNoter.data.db.AppDatabase/1.json")
        val entities = JSONObject(schema.readText()).getJSONObject("database").getJSONArray("entities")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            val sql = db.createStatement()
            sql.execute("PRAGMA foreign_keys=ON")
            repeat(entities.length()) {
                val entity = entities.getJSONObject(it)
                sql.execute(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
            }
            sql.execute("INSERT INTO recording VALUES(1,'Rapat',1,3000,'SELESAI','import.wav','id',NULL)")
            sql.execute("INSERT INTO segment VALUES(42,1,0,3000,'Selamat pagi',1)")
            sql.execute(SPEAKER_SQL)
            assertEquals("Selamat pagi", sql.executeQuery("SELECT text FROM segment").getString(1))
            sql.execute("INSERT INTO speaker_record VALUES(1,'Selesai','[]')")
            sql.execute("DELETE FROM recording WHERE id=1")
            assertFalse(sql.executeQuery("SELECT * FROM speaker_record").next())
        }
    }

    @Test fun importedPcmUsesExactOffsetsAndPadsOnlyAtEnd() = runBlocking {
        val file = File.createTempFile("import", ".wav")
        try {
            WavWriter(file).use {
                it.write(ShortArray(960000), 960000)
                it.write(shortArrayOf(-32768, 16384), 2)
            }
            val offsets = mutableListOf<Long>()
            readWindows(file, {}) { samples, length, offset, total ->
                offsets += offset
                assertEquals(960002L, total)
                if (offset > 0) {
                    assertEquals(2, length)
                    assertEquals(-1f, samples[0], 0f)
                    assertEquals(.5f, samples[1], 0f)
                    assertEquals(0f, samples[2], 0f)
                }
            }
            assertEquals(listOf(0L, 960000L), offsets)
        } finally { file.delete() }
    }

    @Test fun threeHoursBoundedAndCancellable() = runBlocking {
        val file = File.createTempFile("meeting", ".wav")
        val length = 3L * 3600 * 16000
        try {
            RandomAccessFile(file, "rw").use {
                it.write(WavWriter.header(16000, length * 2))
                it.setLength(44 + length * 2)
            }
            var seen = 0L
            var previous: FloatArray? = null
            readWindows(file, {}) { samples, n, offset, _ ->
                assertEquals(seen, offset)
                assertEquals(960000, samples.size)
                previous?.let { assertSame(it, samples) }
                previous = samples
                seen += n
            }
            assertEquals(length, seen)
            var calls = 0
            val task = launch {
                readWindows(file, {}) { _, _, _, _ ->
                    calls++
                    cancel()
                }
            }
            task.join()
            assertTrue(task.isCancelled)
            assertEquals(1, calls)
        } finally { file.delete() }
    }
}
