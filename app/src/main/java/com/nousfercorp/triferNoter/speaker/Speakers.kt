package com.nousfercorp.triferNoter.speaker

import kotlin.math.sqrt

data class Turn(val start: Long, val end: Long, val id: Int)
data class Person(val id: Int, val name: String, val color: Int)

data class Speakers(
    val people: List<Person> = emptyList(),
    val turns: List<Turn> = emptyList(),
    val edits: Map<Long, Int> = emptyMap(),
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
        )
    }

    // Prefix maxima allow binary search even when speakers overlap.
    private val lastEnd by lazy {
        var end = 0L
        LongArray(turns.size) { i ->
            end = maxOf(end, turns[i].end)
            end
        }
    }

    // Segments have no word times. Keep the original text intact even for mixed speech.
    fun labels(segment: Long, start: Long, end: Long): List<Person> {
        edits[segment]?.let { id -> return people.filter { it.id == id } }
        if (end <= start) return emptyList()
        var coverage = 0L
        var cursor = start
        val ids = linkedSetOf<Int>()
        var low = 0
        var high = turns.size
        while (low < high) {
            val mid = (low + high) / 2
            if (lastEnd[mid] <= start) low = mid + 1 else high = mid
        }
        for (i in low until turns.size) {
            val turn = turns[i]
            if (turn.start >= end) break
            if (turn.end <= start) continue
            val until = minOf(end, turn.end)
            if (until - maxOf(start, turn.start) < minOf(80L, end - start)) continue
            ids += turn.id
            coverage += (until - maxOf(cursor, turn.start)).coerceAtLeast(0)
            cursor = maxOf(cursor, until)
        }
        if (coverage * 4 < end - start) return emptyList()
        return ids.mapNotNull { id -> people.find { it.id == id } }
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
