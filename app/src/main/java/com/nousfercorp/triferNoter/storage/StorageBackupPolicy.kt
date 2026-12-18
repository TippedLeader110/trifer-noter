package com.nousfercorp.triferNoter.storage

import com.nousfercorp.triferNoter.data.db.RecordingStatus

/** Backup only stable recordings; an open WAV must never be mirrored as if it were complete. */
internal object StorageBackupPolicy {
    private val stableStatuses = setOf(
        RecordingStatus.SELESAI.name,
        RecordingStatus.TERHENTI.name,
        RecordingStatus.GAGAL.name,
    )

    fun canBackupRecording(status: String): Boolean = status in stableStatuses
}
