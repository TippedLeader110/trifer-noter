package com.nousfercorp.triferNoter

import com.nousfercorp.triferNoter.data.db.RecordingStatus
import com.nousfercorp.triferNoter.storage.StorageBackupPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageBackupPolicyTest {
    @Test fun onlyStableAudioStatesAreIncludedInAutomaticBackup() {
        assertTrue(StorageBackupPolicy.canBackupRecording(RecordingStatus.SELESAI.name))
        assertTrue(StorageBackupPolicy.canBackupRecording(RecordingStatus.TERHENTI.name))
        assertTrue(StorageBackupPolicy.canBackupRecording(RecordingStatus.GAGAL.name))

        assertFalse(StorageBackupPolicy.canBackupRecording(RecordingStatus.MEREKAM.name))
        assertFalse(StorageBackupPolicy.canBackupRecording(RecordingStatus.FINALISASI.name))
        assertFalse(StorageBackupPolicy.canBackupRecording(RecordingStatus.MENTRANSKRIP.name))
        assertFalse(StorageBackupPolicy.canBackupRecording(RecordingStatus.MERAPIKAN.name))
    }
}
