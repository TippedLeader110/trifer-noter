package com.nousfercorp.triferNoter.speaker

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

data class DiarizationSettings(
    val enabled: Boolean = false,
    val speakerCount: Int = 0,
    val threshold: Float = 0.9f,
    val minimumCoverage: Double = 0.25,
    val fillNearest: Boolean = false,
    val maxNearestMs: Long = 1000,
    val preset: String = "Default",
) {
    fun validated() = copy(
        speakerCount = speakerCount.coerceIn(0, 12),
        threshold = (threshold.takeIf { it.isFinite() } ?: 0.9f).coerceIn(0f, 2f),
        minimumCoverage = (minimumCoverage.takeIf { it.isFinite() } ?: 0.25).coerceIn(0.0, 1.0),
        maxNearestMs = maxNearestMs.coerceIn(0, 5000),
        preset = preset.takeIf { it in setOf("Default", "Sensitive", "Meeting", "Interview", "Custom") } ?: "Default",
    )
}

class DiarizationPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("speaker_settings", Context.MODE_PRIVATE)
    fun read() = DiarizationSettings(
        prefs.getBoolean("enabled", false), prefs.getInt("speaker_count", 0), prefs.getFloat("threshold", .9f),
        prefs.getFloat("coverage", .25f).toDouble(), prefs.getBoolean("fill_nearest", false), prefs.getLong("nearest_ms", 1000), prefs.getString("preset", "Default") ?: "Default",
    ).validated()
    fun write(value: DiarizationSettings) {
        val s = value.validated()
        prefs.edit {
            putBoolean("enabled", s.enabled)
            putInt("speaker_count", s.speakerCount)
            putFloat("threshold", s.threshold)
            putFloat("coverage", s.minimumCoverage.toFloat())
            putBoolean("fill_nearest", s.fillNearest)
            putLong("nearest_ms", s.maxNearestMs)
            putString("preset", s.preset)
        }
    }
}
