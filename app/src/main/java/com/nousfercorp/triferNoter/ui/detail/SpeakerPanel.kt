package com.nousfercorp.triferNoter.ui.detail

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nousfercorp.triferNoter.data.db.Segment
import com.nousfercorp.triferNoter.speaker.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun Dot(person: Person) {
    Box(Modifier.size(13.dp).background(Color(person.color), CircleShape))
    Spacer(Modifier.width(8.dp))
}

@Composable
fun SpeakerLabel(data: Speakers, s: Segment, vm: DetailViewModel, enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    val names = remember(data, s) { data.labels(s.id, s.startMs, s.endMs) }
    Box {
        TextButton({ open = true }, enabled = enabled) {
            names.firstOrNull()?.let { Dot(it) }
            Text(names.label())
        }
        DropdownMenu(open, { open = false }) {
            fun assign(id: Int?) {
                vm.change { it.copy(edits = if (id == null) it.edits - s.id else it.edits + (s.id to id)) }
                open = false
            }
            DropdownMenuItem({ Text("Otomatis") }, { assign(null) })
            DropdownMenuItem({ Text("Tidak diketahui") }, { assign(-1) })
            data.people.forEach { person ->
                DropdownMenuItem({ Text(person.name) }, { assign(person.id) })
            }
        }
    }
}

@Composable
fun SpeakerPanel(vm: DetailViewModel, state: Pair<Speakers, String>, rows: List<Segment>,
                 audioDurationMs: Long, available: Boolean, progress: String?, enabled: Boolean, toggle: (Boolean) -> Unit,
                 count: String, setCount: (String) -> Unit) {
    val (data, status) = state
    val context = LocalContext.current
    val dir = File(context.noBackupFilesDir, "speakers")
    val notice by vm.notice.collectAsState()
    val settings by vm.config.collectAsState()
    val threshold by vm.threshold.collectAsState()
    var editing by remember { mutableStateOf<Person?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Pembicara", style = MaterialTheme.typography.titleLarge)
                    Text(if (data.people.isEmpty()) "Deteksi setelah transkrip tersedia" else "${data.people.size} pembicara · $status",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(enabled, toggle, enabled = progress == null)
            }
            if (progress != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(progress, style = MaterialTheme.typography.bodyMedium)
                TextButton({ vm.cancelDetection() }) { Text("Batalkan") }
            } else {
                if (notice.isNotEmpty()) Text(notice, color = MaterialTheme.colorScheme.error)
                if (enabled) {
                    Text("Model offline · unduhan awal 6,96 MB + 29,60 MB",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button({ if (data.people.isEmpty()) vm.process(dir, count.toIntOrNull() ?: 0) else confirm = true }, enabled = available) {
                            Text(if (data.people.isEmpty()) "Deteksi pembicara" else "Deteksi ulang")
                        }
                        if (data.people.isNotEmpty()) TextButton({ vm.realignSpeakers() }) { Text("Selaraskan ulang") }
                    }
                    TextButton({ advanced = !advanced }) { Text(if (advanced) "Tutup pengaturan" else "Pengaturan diarization") }
                    if (advanced) {
                        Text("Jumlah pembicara (0 = otomatis)")
                        OutlinedTextField(count, { if (it.length <= 2 && it.all(Char::isDigit)) setCount(it) }, singleLine = true)
                        OutlinedTextField(threshold.toString(), { it.toFloatOrNull()?.let { value -> vm.updateConfig { cfg -> cfg.copy(preset = "Custom", threshold = value) } } },
                            label = { Text("Threshold cosine (0–2)") }, singleLine = true)
                        Text("Nilai lebih tinggi mengizinkan jarak suara lebih besar dalam satu kelompok.", style = MaterialTheme.typography.bodySmall)
                        Slider(threshold, { value -> vm.updateConfig { it.copy(preset = "Custom", threshold = value) } }, valueRange = 0f..2f)
                        Text("Cakupan minimum ${(settings.minimumCoverage * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                        Slider(settings.minimumCoverage.toFloat(), { value -> vm.updateConfig { it.copy(preset = "Custom", minimumCoverage = value.toDouble()) } })
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(settings.fillNearest, { checked -> vm.updateConfig { it.copy(preset = "Custom", fillNearest = checked) } })
                            Spacer(Modifier.width(8.dp))
                            Text("Pembicara terdekat saat tidak ada irisan")
                        }
                        if (settings.fillNearest) {
                            Text("Jarak maksimum ${settings.maxNearestMs} ms")
                            Slider(settings.maxNearestMs.toFloat(), { value -> vm.updateConfig { it.copy(preset = "Custom", maxNearestMs = value.toLong()) } }, valueRange = 0f..5000f)
                        }
                        Text("Min active ratio tidak tersedia pada Sherpa-ONNX 1.13.8.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton({ vm.process(dir, 0, remove = true) }) { Text("Hapus model pembicara") }
                    }
                    if (data.people.isNotEmpty()) {
                        val aligned = data.copy(fillNearest = settings.fillNearest,
                            minimumCoverage = settings.minimumCoverage, maxNearestMs = settings.maxNearestMs)
                        val assignments = rows.map { aligned.assignment(it.id, it.startMs, it.endMs) }
                        val unknown = assignments.count { it.speakerId == null }
                        val overlap = assignments.count { it.method == "overlap" }
                        val nearest = assignments.count { it.method == "nearest" }
                        Text("$unknown segmen tanpa speaker · $overlap dari irisan · $nearest dari jarak", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(data.people, key = { it.id }) { person ->
                                AssistChip(onClick = { editing = person }, label = { Text(person.name) }, leadingIcon = { Dot(person) })
                            }
                        }
                    }
                }
                ExportMenu(data, rows, settings, audioDurationMs)
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text("Deteksi ulang?") },
        text = { Text("Hasil speaker sebelumnya akan diganti setelah proses baru berhasil. Koreksi manual perlu ditinjau kembali.") },
        confirmButton = { TextButton({ confirm = false; vm.process(dir, count.toIntOrNull() ?: 0) }) { Text("Lanjutkan") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Batal") } },
    )
    editing?.let { person ->
        var name by remember(person) { mutableStateOf(person.name) }
        AlertDialog(onDismissRequest = { editing = null }, title = { Text("Ubah pembicara") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(80) }, singleLine = true)
                data.people.filter { it != person }.forEach { target -> TextButton({ vm.change { it.merge(person.id, target.id) }; editing = null }) { Text("Gabungkan ke ${target.name}") } }
            } },
            confirmButton = { TextButton({ vm.change { it.rename(person.id, name) }; editing = null }, enabled = name.isNotBlank()) { Text("Simpan") } })
    }
}

@Composable
private fun ExportMenu(data: Speakers, rows: List<Segment>, settings: DiarizationSettings, audioDurationMs: Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var include by rememberSaveable { mutableStateOf(true) }
    var format by rememberSaveable { mutableStateOf("txt") }
    var open by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use {
                        it.write(when (format) {
                            "diagnostic-json", "diagnostic-csv" -> SpeakerDiagnostics.export(
                                data, rows, settings, audioDurationMs,
                                if (format == "diagnostic-json") "diagnostic-json" else "diagnostic-csv",
                            )
                            else -> data.export(rows, format, include)
                        })
                    }
                }
            }
            Toast.makeText(context, if (result.isSuccess) "Tersimpan" else "Ekspor gagal", Toast.LENGTH_SHORT).show()
        }
    }
    if (data.people.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(include, { include = it })
        Text("Ekspor dengan nama pembicara")
    }
    Box {
        TextButton({ open = true }) { Text("Ekspor transkrip") }
        DropdownMenu(open, { open = false }) {
            listOf("txt", "md", "json", "srt", "diagnostic-json", "diagnostic-csv").forEach { ext ->
                DropdownMenuItem({ Text(when (ext) { "diagnostic-json" -> "Diagnostik JSON"; "diagnostic-csv" -> "Diagnostik CSV"; else -> ext.uppercase() }) }, {
                    open = false
                    format = ext
                    save.launch(if (ext.startsWith("diagnostic-")) "Diagnostik-pembicara.${ext.removePrefix("diagnostic-")}" else "Transkrip.$ext")
                })
            }
        }
    }
}
