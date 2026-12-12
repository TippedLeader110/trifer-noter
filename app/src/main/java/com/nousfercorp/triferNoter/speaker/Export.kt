package com.nousfercorp.triferNoter.speaker

import com.nousfercorp.triferNoter.data.db.Segment
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private fun clock(ms: Long) = String.format(Locale.ROOT, "%02d:%02d:%02d,%03d",
    ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000)

fun Speakers.export(rows: List<Segment>, format: String, include: Boolean): String {
    val json = JSONArray()
    val text = StringBuilder()
    rows.forEachIndexed { i, s ->
        val names = if (include && people.isNotEmpty()) labels(s.id, s.startMs, s.endMs).label() else null
        val prefix = names?.let { "$it: " }.orEmpty()
        val start = clock(s.startMs)
        when (format) {
            "json" -> json.put(JSONObject().put("startMs", s.startMs).put("endMs", s.endMs)
                .put("speaker", names).put("text", s.text))
            "srt" -> text.appendLine(i + 1).appendLine("$start --> ${clock(s.endMs)}")
                .appendLine(prefix + s.text).appendLine()
            "md" -> text.appendLine("**[$start] $prefix** ${s.text}").appendLine()
            else -> text.appendLine("[$start] $prefix${s.text}")
        }
    }
    return if (format == "json") json.toString(2) else text.toString()
}
