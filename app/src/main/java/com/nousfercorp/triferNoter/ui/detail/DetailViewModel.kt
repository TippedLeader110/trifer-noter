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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DetailViewModel(private val repo: RecordingRepository, private val id: Long) : ViewModel() {
    private val dao = repo.db.speakerDao()
    val speakerState = dao.observe(id).map { row ->
        (row?.decode() ?: Speakers()) to row?.status.orEmpty()
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Speakers() to "")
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

    fun cancelDetection() = job?.cancel()

    fun process(dir: File, count: Int, remove: Boolean = false) {
        if (job?.isActive == true) return
        val path = recording.value?.audioPath ?: return
        job = viewModelScope.launch(Dispatchers.IO) {
            progress.value = "Menunggu"
            try {
                modelLock.withLock {
                    if (remove) {
                        check(dir.deleteRecursively())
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
                        val models = SpeakerModels(dir)
                        models.install(report)
                        val result = detect(File(path), models, count, report)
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

    class Factory(private val repo: RecordingRepository, private val id: Long) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = DetailViewModel(repo, id) as T
    }
}
