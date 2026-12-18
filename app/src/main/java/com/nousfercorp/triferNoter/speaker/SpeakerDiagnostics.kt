package com.nousfercorp.triferNoter.speaker

import com.nousfercorp.triferNoter.data.db.Segment
import org.json.JSONArray
import org.json.JSONObject

/** Offline export of assignments and timing diagnostics; coverage is temporal coverage, not confidence. */
object SpeakerDiagnostics {
    fun export(data: Speakers, rows: List<Segment>, settings: DiarizationSettings, audioDurationMs: Long, format: String): String {
        val aligned = data.copy(fillNearest = settings.fillNearest,
            minimumCoverage = settings.minimumCoverage, maxNearestMs = settings.maxNearestMs)
        val assignments = rows.map { row -> row to aligned.assignment(row.id, row.startMs, row.endMs) }
        val activity = data.people.associate { person ->
            person to unionDuration(data.turns.filter { it.id == person.id })
        }
        val unknown = assignments.filter { it.second.speakerId == null }
        val overlap = assignments.count { it.second.method == "overlap" }
        val nearest = assignments.count { it.second.method == "nearest" }
        if (format == "diagnostic-csv") {
            val header = listOf("model_segmentation", "model_embedding", "threshold", "minimum_coverage",
                "fill_nearest", "max_nearest_ms", "speaker_count", "audio_duration_ms",
                "segment_id", "text", "start_ms", "end_ms", "speaker_id", "overlap_ms",
                "coverage_ratio", "assignment_method", "nearest_distance_ms", "unknown_reason")
            val prefix = listOf("Pyannote 3.0 INT8", "3D-Speaker CAM++", settings.threshold.toString(),
                settings.minimumCoverage.toString(), settings.fillNearest.toString(), settings.maxNearestMs.toString(),
                data.people.size.toString(), audioDurationMs.toString())
            return buildString {
                appendLine(header.joinToString(",") { csv(it) })
                assignments.forEach { (row, result) ->
                    val values = prefix + listOf(row.id.toString(), row.text, row.startMs.toString(), row.endMs.toString(),
                        result.speakerId?.toString().orEmpty(), result.overlapMs.toString(), result.coverage.toString(),
                        result.method, result.distanceMs?.toString().orEmpty(), result.reason.orEmpty())
                    appendLine(values.joinToString(",") { csv(it) })
                }
            }
        }
        val root = JSONObject()
            .put("audio_duration_ms", audioDurationMs)
            .put("detected_speaker_count", data.people.size)
            .put("detected_speech_duration_ms", unionDuration(data.turns))
            .put("unknown_segment_count", unknown.size)
            .put("unknown_transcription_duration_ms", unknown.sumOf { (row, _) -> (row.endMs - row.startMs).coerceAtLeast(0) })
            .put("overlap_assignment_count", overlap)
            .put("nearest_assignment_count", nearest)
            .put("model_segmentation", "Pyannote 3.0 INT8")
            .put("model_embedding", "3D-Speaker CAM++ VoxCeleb 16 kHz")
            .put("clustering_threshold", settings.threshold.toDouble())
            .put("minimum_speaker_coverage", settings.minimumCoverage)
            .put("fill_nearest", settings.fillNearest)
            .put("maximum_nearest_distance_ms", settings.maxNearestMs)
            .put("requested_speaker_count", settings.speakerCount)
            .put("processed_at_ms", data.processedAtMs)
        val people = JSONArray()
        data.people.forEach { person -> people.put(JSONObject()
            .put("speaker_id", person.id).put("display_name", person.name)
            .put("activity_duration_ms", activity[person] ?: 0L)) }
        val timeline = JSONArray()
        data.turns.forEach { turn -> timeline.put(JSONObject()
            .put("speaker_id", turn.id).put("start_ms", turn.start).put("end_ms", turn.end)) }
        val detail = JSONArray()
        assignments.forEach { (row, result) -> detail.put(JSONObject()
            .put("segment_id", row.id).put("text", row.text)
            .put("start_ms", row.startMs).put("end_ms", row.endMs)
            .put("speaker_id", result.speakerId ?: JSONObject.NULL)
            .put("overlap_ms", result.overlapMs).put("coverage_ratio", result.coverage)
            .put("assignment_method", result.method)
            .put("nearest_distance_ms", result.distanceMs ?: JSONObject.NULL)
            .put("unknown_reason", result.reason ?: JSONObject.NULL)) }
        return root.put("speakers", people).put("activity_timeline", timeline)
            .put("transcript_assignments", detail).toString(2)
    }

    private fun unionDuration(turns: List<Turn>): Long {
        var cursor = Long.MIN_VALUE
        var total = 0L
        turns.asSequence().filter { it.end > it.start }.sortedBy { it.start }.forEach { turn ->
            val start = maxOf(turn.start, cursor)
            if (turn.end > start) total += turn.end - start
            cursor = maxOf(cursor, turn.end)
        }
        return total
    }

    private fun csv(value: String) = "\"${value.replace("\"", "\"\"")}\""
}
