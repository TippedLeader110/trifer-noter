package com.nousfercorp.triferNoter.ui.detail
import androidx.room.withTransaction
import com.nousfercorp.triferNoter.speaker.*
import com.nousfercorp.triferNoter.data.db.record
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nousfercorp.triferNoter.data.RecordingRepository
import com.nousfercorp.triferNoter.data.db.Bookmark
import com.nousfercorp.triferNoter.data.db.Recording
import com.nousfercorp.triferNoter.data.db.Segment

class DetailViewModel(private val repo: RecordingRepository, private val id: Long, private val settings: DiarizationPreferences,
                      private val storageVault: com.nousfercorp.triferNoter.storage.StorageVault? = null) : ViewModel() {
    private val dao = repo.db.speakerDao()
    val speakerState = dao.observe(id).map { row ->
        (row?.decode() ?: Speakers()) to row?.status.orEmpty()
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Speakers() to "")
    val config = MutableStateFlow(settings.read())
    val threshold = MutableStateFlow(config.value.threshold)
    fun updateConfig(update: (DiarizationSettings) -> DiarizationSettings) {
        val fresh = update(config.value).validated()
        config.value = fresh
        threshold.value = fresh.threshold
        settings.write(fresh)
    }

    /** Applies the current alignment settings to this recording without running either model again. */
    fun realignSpeakers() {
        val cfg = config.value
        viewModelScope.launch(Dispatchers.IO) {
            val row = dao.get(id) ?: return@launch
            val aligned = row.decode().copy(
                fillNearest = cfg.fillNearest,
                minimumCoverage = cfg.minimumCoverage,
                maxNearestMs = cfg.maxNearestMs,
                clusteringThreshold = cfg.threshold,
                requestedSpeakerCount = cfg.speakerCount,
                processedAtMs = System.currentTimeMillis(),
            )
            dao.save(aligned.record(id, "Selesai"))
            notice.value = "Penyelarasan diperbarui tanpa menjalankan ulang transkripsi atau deteksi."
        }
    }
    val notice = MutableStateFlow("")
    val progress = MutableStateFlow<String?>(null)
    private var job: Job? = null

    fun change(update: (Speakers) -> Speakers) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.db.withTransaction {
                val old = dao.get(id) ?: return@withTransaction
                dao.save(update(old.decode()).record(id, old.status))
            }
        }
    }

    private var pending: Job? = null

    // Wait for Whisper to close and commit the new segments before allocating Sherpa.
    fun afterRefinement(dir: File, count: Int) {
        pending?.cancel()
        val before = segments.value.map { it.id }.toSet()
        pending = viewModelScope.launch {
            val refining = com.nousfercorp.triferNoter.data.db.RecordingStatus.MERAPIKAN.name
            withTimeoutOrNull(60_000) { repo.observe(id).first { it?.status == refining } } ?: return@launch
            val done = repo.observe(id).first { it?.status != refining } ?: return@launch
            if (done.error == null && dao.get(id)?.decode()?.people.isNullOrEmpty() &&
                repo.observeSegments(id).first().any { it.id !in before }
            ) process(dir, count)
        }
    }

    fun cancelDetection() = job?.cancel()

    fun process(dir: File, count: Int, remove: Boolean = false) {
        if (job?.isActive == true) return
        val path = recording.value?.audioPath
        if (!remove && path == null) return
        notice.value = ""
        job = viewModelScope.launch(Dispatchers.IO) {
            progress.value = "Menunggu"
            try {
                modelLock.withLock {
                    if (remove) {
                        notice.value = if (dir.deleteRecursively()) "Model dihapus" else "Gagal menghapus model"
                        return@withLock
                    }
                    val prior = dao.get(id) ?: Speakers().record(id, "")
                    dao.save(prior.copy(status = "Belum selesai"))
                    try {
                        val ctx = currentCoroutineContext()
                        val report: (String) -> Unit = {
                            ctx.ensureActive()
                            progress.value = it
                        }
                        report("Memeriksa model")
                        runCatching { storageVault?.restoreModels() }
                        val models = SpeakerModels(dir) { storageVault?.mirrorModels() }
                        models.install(report)
                        val cfg = config.value
                        val result = detect(File(checkNotNull(path)), models, cfg.speakerCount, cfg.threshold, report)
                            .copy(fillNearest = cfg.fillNearest, minimumCoverage = cfg.minimumCoverage, maxNearestMs = cfg.maxNearestMs, clusteringThreshold = cfg.threshold, requestedSpeakerCount = cfg.speakerCount, processedAtMs = System.currentTimeMillis())
                        ensureActive()
                        dao.save(result.record(id, "Selesai"))
                    } catch (e: Exception) {
                        val message = if (e is CancellationException) "Dibatalkan" else "Gagal: ${e.message}"
                        withContext(NonCancellable) {
                            if (repo.db.recordingDao().getById(id) != null) dao.save(prior.copy(status = message))
                        }
                        if (e is CancellationException) throw e
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice.value = "Gagal: ${e.message}"
            } finally {
                progress.value = null
            }
        }
    }

    private companion object {
        val modelLock = Mutex()
    }
    val recording: StateFlow<Recording?> =
        repo.observe(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val segments: StateFlow<List<Segment>> =
        repo.observeSegments(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val bookmarks: StateFlow<List<Bookmark>> =
        repo.observeBookmarks(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun editSegment(segmentId: Long, text: String) {
        viewModelScope.launch { repo.editSegment(segmentId, text) }
    }

    fun delete(onDone: () -> Unit) {
        val rec = recording.value ?: return
        viewModelScope.launch {
            repo.delete(rec)
            onDone()
        }
    }

    class Factory(private val repo: RecordingRepository, private val id: Long, private val settings: DiarizationPreferences,
                  private val storageVault: com.nousfercorp.triferNoter.storage.StorageVault? = null) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = DetailViewModel(repo, id, settings, storageVault) as T
    }
}
