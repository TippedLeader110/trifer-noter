package com.nousfercorp.triferNoter.data.db

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nousfercorp.triferNoter.speaker.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

const val SPEAKER_SQL = "CREATE TABLE speaker_record (recordingId INTEGER NOT NULL PRIMARY KEY, " +
    "status TEXT NOT NULL, payload TEXT NOT NULL, FOREIGN KEY(recordingId) REFERENCES recording(id) ON DELETE CASCADE)"

val SPEAKER_MIGRATION = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(SPEAKER_SQL)
}

@Entity(
    tableName = "speaker_record",
    foreignKeys = [ForeignKey(entity = Recording::class, parentColumns = ["id"],
        childColumns = ["recordingId"], onDelete = ForeignKey.CASCADE)],
)
data class SpeakerRecord(@PrimaryKey val recordingId: Long, val status: String, val payload: String) {
    fun decode(): Speakers {
        val data = JSONArray(payload)
        return Speakers(
            data.rows(0).map { Person(it.getInt(0), it.getString(1), it.getInt(2)) },
            data.rows(1).map { Turn(it.getLong(0), it.getLong(1), it.getInt(2)) },
            data.rows(2).associate { it.getLong(0) to it.getInt(1) },
            data.optBoolean(3, false),
            data.optDouble(4, 0.25),
            data.optLong(5, 1000),
            data.optDouble(6, 0.9).toFloat(),
            data.optInt(7, 0),
            data.optLong(8, 0),
        )
    }

    private fun JSONArray.rows(i: Int) = getJSONArray(i).let { rows ->
        List(rows.length()) { rows.getJSONArray(it) }
    }
}

fun Speakers.record(id: Long, status: String) = SpeakerRecord(id, status, JSONArray()
    .put(JSONArray(people.map { listOf(it.id, it.name, it.color) }))
    .put(JSONArray(turns.map { listOf(it.start, it.end, it.id) }))
    .put(JSONArray(edits.map { listOf(it.key, it.value) })).put(fillNearest).put(minimumCoverage).put(maxNearestMs).put(clusteringThreshold).put(requestedSpeakerCount).put(processedAtMs).toString())

@Dao
interface SpeakerDao {
    @Query("SELECT * FROM speaker_record ORDER BY recordingId") suspend fun getAllForBackup(): List<SpeakerRecord>
    @Query("SELECT * FROM speaker_record WHERE recordingId = :id")
    fun observe(id: Long): Flow<SpeakerRecord?>

    @Query("SELECT * FROM speaker_record WHERE recordingId = :id")
    suspend fun get(id: Long): SpeakerRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(row: SpeakerRecord)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAll(rows: List<SpeakerRecord>)

    @Query("DELETE FROM speaker_record") suspend fun deleteAll()
}
