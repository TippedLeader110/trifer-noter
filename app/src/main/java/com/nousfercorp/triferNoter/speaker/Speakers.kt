package com.nousfercorp.triferNoter.speaker

import kotlin.math.sqrt

data class Turn(val start: Long, val end: Long, val id: Int)
data class Person(val id: Int, val name: String, val color: Int)

data class Speakers(
    val people: List<Person> = emptyList(),
    val turns: List<Turn> = emptyList(),
    val edits: Map<Long, Int> = emptyMap(),
    val fillNearest: Boolean = false,
    val minimumCoverage: Double = 0.25,
    val maxNearestMs: Long = 1000,
    val clusteringThreshold: Float = 0.9f,
    val requestedSpeakerCount: Int = 0,
    val processedAtMs: Long = 0,
) {
    fun rename(id: Int, name: String) = copy(people = people.map {
        if (it.id == id && name.isNotBlank()) it.copy(name = name.trim()) else it
    })

    fun merge(from: Int, into: Int): Speakers {
        require(from != into && people.any { it.id == into })
        return Speakers(
            people.filterNot { it.id == from },
            turns.map { if (it.id == from) it.copy(id = into) else it },
            edits.mapValues { if (it.value == from) into else it.value },
            fillNearest, minimumCoverage, maxNearestMs, clusteringThreshold, requestedSpeakerCount, processedAtMs,
        )
    }

    data class Assignment(val speakerId: Int?, val overlapMs: Long = 0, val coverage: Double = 0.0,
                          val method: String = "unknown", val distanceMs: Long? = null,
                          val reason: String? = null)

    fun assignment(segment: Long, start: Long, end: Long, minimumCoverage: Double = this.minimumCoverage,
                   maxDistanceMs: Long = maxNearestMs): Assignment {
        edits[segment]?.let { id ->
            return if (people.any { it.id == id }) Assignment(id, method = "manual")
            else Assignment(null, method = "manual", reason = "manual_unknown")
        }
        if (start < 0 || end <= start) return Assignment(null, reason = "invalid_timestamps")
        val intervals = turns.filter { it.end > it.start && it.start < end && it.end > start }
            .groupBy { it.id }
        val totals = intervals.mapValues { (_, group) ->
            var total = 0L
            var cursor = start
            group.sortedBy { it.start }.forEach { turn ->
                val from = maxOf(start, turn.start, cursor)
                val to = minOf(end, turn.end)
                if (to > from) total += to - from
                cursor = maxOf(cursor, to)
            }
            total
        }.filterValues { it > 0 }
        if (totals.isNotEmpty()) {
            val sorted = totals.entries.sortedByDescending { it.value }
            val best = sorted.first()
            val ratio = best.value.toDouble() / (end - start)
            if (sorted.size > 1 && sorted[1].value == best.value)
                return Assignment(null, best.value, ratio, reason = "tie")
            if (ratio < minimumCoverage.coerceIn(0.0, 1.0))
                return Assignment(null, best.value, ratio, reason = "low_coverage")
            return Assignment(best.key, best.value, ratio, "overlap")
        }
        if (fillNearest) {
            val candidates = turns.filter { it.end > it.start && it.id in people.map { p -> p.id } }
                .map { turn -> turn.id to when { turn.end <= start -> start - turn.end; turn.start >= end -> turn.start - end; else -> 0L } }
            val min = candidates.minOfOrNull { it.second }
            if (min != null && min <= maxDistanceMs.coerceAtLeast(0)) {
                val ids = candidates.filter { it.second == min }.map { it.first }.distinct()
                if (ids.size == 1) return Assignment(ids.first(), method = "nearest", distanceMs = min)
                return Assignment(null, distanceMs = min, reason = "ambiguous_nearest")
            }
        }
        return Assignment(null, reason = "no_overlap")
    }

    fun labels(segment: Long, start: Long, end: Long): List<Person> {
        val id = assignment(segment, start, end).speakerId
        return people.filter { it.id == id }
    }

}

fun List<Person>.label() = joinToString(" / ") { it.name }.ifEmpty { "Tidak diketahui" }

// Local cluster numbers restart in each window. Match normalized embeddings across windows.
class VoiceIndex(private val limit: Int) {
    private val centers = mutableListOf<FloatArray>()
    val size get() = centers.size

    fun match(vector: FloatArray, used: Set<Int>): Int? {
        val norm = sqrt(dot(vector, vector))
        if (!norm.isFinite() || norm <= 0f) return null
        val unit = FloatArray(vector.size) { vector[it] / norm }
        val best = centers.indices.filterNot { it in used }.maxByOrNull { dot(unit, centers[it]) }
        if (best == null || dot(unit, centers[best]) < 0.5f) {
            if (size < limit) {
                centers.add(unit)
                return centers.lastIndex
            }
            if (best == null) return null
        }
        val center = centers[best]
        if (dot(unit, center) >= 0.5f) {
            for (i in center.indices) center[i] = center[i] * 0.8f + unit[i] * 0.2f
            val length = sqrt(dot(center, center))
            for (i in center.indices) center[i] /= length
        }
        return best
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }
}
