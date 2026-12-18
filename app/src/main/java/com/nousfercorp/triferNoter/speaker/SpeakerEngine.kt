package com.nousfercorp.triferNoter.speaker

import android.graphics.Color
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val WINDOW = 60 * 16000

suspend fun detect(file: File, models: SpeakerModels, count: Int, threshold: Float = 0.9f, report: (String) -> Unit): Speakers {
    val context = currentCoroutineContext()
    val config = OfflineSpeakerDiarizationConfig(
        segmentation = OfflineSpeakerSegmentationModelConfig(
            pyannote = OfflineSpeakerSegmentationPyannoteModelConfig(models.segmentation.path),
            numThreads = 2,
        ),
        clustering = FastClusteringConfig(numClusters = if (count > 0) count else -1, threshold = threshold),
        embedding = SpeakerEmbeddingExtractorConfig(models.embedding.path, numThreads = 2),
        minDurationOff = 0.25f,
    )
    val index = VoiceIndex(if (count == 0) Int.MAX_VALUE else count)
    val turns = mutableListOf<Turn>()
    val engine = OfflineSpeakerDiarization(config = config)
    var extractor: SpeakerEmbeddingExtractor? = null
    try {
        check(engine.sampleRate() == 16000)
        readWindows(file, report) { samples, n, offset, total ->
            val groups = engine.process(samples).groupBy { it.speaker }
            val used = mutableSetOf<Int>()
            for (group in groups.values.sortedBy { rows -> rows.minOf { it.start } }) {
                context.ensureActive()
                val id = when {
                    count == 1 -> 0
                    total <= WINDOW && (count == 0 || groups.size <= count) -> used.size
                    else -> {
                        val model = extractor ?: SpeakerEmbeddingExtractor(config = config.embedding)
                            .also { extractor = it }
                        val longest = group.maxBy { it.end - it.start }
                        val from = (longest.start * 16000).toInt().coerceIn(0, n)
                        val to = minOf(n, (longest.end * 16000).toInt(), from + 160000)
                        if (to - from < 6400) continue
                        val stream = model.createStream()
                        try {
                            stream.acceptWaveform(samples.copyOfRange(from, to), 16000)
                            stream.inputFinished()
                            if (!model.isReady(stream)) continue
                            index.match(model.compute(stream), if (count > 0 && used.size >= count) emptySet() else used)
                                ?: continue
                        } finally {
                            stream.release()
                        }
                    }
                }
                used += id
                for (row in group) {
                    val start = offset / 16 + (row.start * 1000).toLong()
                    val end = minOf((offset + n) / 16, offset / 16 + (row.end * 1000).toLong())
                    if (end > start) turns += Turn(start, end, id)
                }
            }
        }
    } finally {
        extractor?.release()
        engine.release()
    }
    context.ensureActive()
    check(turns.isNotEmpty()) { "Pembicara belum terdeteksi" }
    val people = turns.map { it.id }.distinct().sorted().map {
        Person(it, "Speaker ${it + 1}", Color.HSVToColor(floatArrayOf(it * 137.508f % 360, .73f, .82f)))
    }
    return Speakers(people, turns.sortedBy { it.start })
}

internal suspend fun readWindows(
    file: File,
    report: (String) -> Unit,
    consume: (samples: FloatArray, n: Int, offset: Long, total: Long) -> Unit,
) {
    val context = currentCoroutineContext()
    RandomAccessFile(file, "r").use { wav ->
        // Both ImportService and RecordingService use WavWriter's fixed PCM header.
        wav.seek(44)
        val total = (wav.length() - 44) / 2
        require(total > 0)
        val bytes = ByteArray(WINDOW * 2)
        val shorts = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val buffer = FloatArray(WINDOW)
        var offset = 0L
        while (offset < total) {
            context.ensureActive()
            report("Deteksi ${offset * 100 / total}%")
            val n = minOf(WINDOW.toLong(), total - offset).toInt()
            wav.readFully(bytes, 0, n * 2)
            val samples = if (n == WINDOW) buffer else FloatArray(maxOf(n, 16000))
            for (i in 0 until n) samples[i] = shorts.get(i) / 32768f
            consume(samples, n, offset, total)
            offset += n
        }
    }
}
