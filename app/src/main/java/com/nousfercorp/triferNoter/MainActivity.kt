package com.nousfercorp.triferNoter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.app.PictureInPictureParams
import android.media.projection.MediaProjectionManager
import android.util.Rational
import android.widget.Toast
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.navArgument
import com.nousfercorp.triferNoter.ui.detail.DetailScreen
import com.nousfercorp.triferNoter.ui.detail.DetailViewModel
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.nousfercorp.triferNoter.ai.AiPrefs
import com.nousfercorp.triferNoter.asr.ModelState
import com.nousfercorp.triferNoter.ui.send.SendToAiScreen
import com.nousfercorp.triferNoter.importer.ImportController
import com.nousfercorp.triferNoter.importer.ImportService
import com.nousfercorp.triferNoter.importer.JobKind
import com.nousfercorp.triferNoter.refine.RefineService
import com.nousfercorp.triferNoter.recording.Phase
import com.nousfercorp.triferNoter.recording.RecordingController
import com.nousfercorp.triferNoter.recording.RecordingService
import com.nousfercorp.triferNoter.ui.about.AboutScreen
import com.nousfercorp.triferNoter.ui.home.HomeScreen
import com.nousfercorp.triferNoter.ui.home.HomeViewModel
import com.nousfercorp.triferNoter.ui.record.RecordScreen
import com.nousfercorp.triferNoter.ui.theme.TriferNoterTheme

class MainActivity : ComponentActivity() {
    private var pipMode by mutableStateOf(false)
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode = isInPictureInPictureMode
    }

    private fun enterTranscriptPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
            setPictureInPictureParams(params)
            enterPictureInPictureMode(params)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as NoterApp).container
        setContent {
            TriferNoterTheme {
                val navController = rememberNavController()
                val aiPrefs = remember { AiPrefs(applicationContext) }
                val diarizationPrefs = remember { com.nousfercorp.triferNoter.speaker.DiarizationPreferences(applicationContext) }
                val accelerationPrefs = remember { com.nousfercorp.triferNoter.asr.AsrRuntimePreferences(applicationContext) }
                var accelerationProvider by remember { mutableStateOf(accelerationPrefs.provider()) }
                var storageFolderLabel by remember {
                    mutableStateOf(container.storageVault.selectedTree()?.lastPathSegment?.substringAfterLast(':') ?: "Belum dipilih")
                }
                var micDenied by remember { mutableStateOf(false) }
                var showRecordSource by remember { mutableStateOf(false) }
                var requestInternalAfterPermission by remember { mutableStateOf(false) }
                val modelState by container.modelStore.state.collectAsState()
                val whisperState by container.whisperModel.state.collectAsState()

                fun startAndOpen() {
                    micDenied = false
                    if (RecordingController.state.value.phase == Phase.IDLE) {
                        RecordingService.send(this@MainActivity, RecordingService.ACTION_START)
                    }
                    navController.navigate(ROUTE_RECORD) { launchSingleTop = true }
                }

                val projectionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult(),
                ) { result ->
                    val data = result.data
                    if (result.resultCode == RESULT_OK && data != null) {
                        RecordingService.startInternalAudio(this@MainActivity, result.resultCode, data)
                        navController.navigate(ROUTE_RECORD) { launchSingleTop = true }
                    } else {
                        Toast.makeText(this@MainActivity, "Izin audio perangkat dibatalkan.", Toast.LENGTH_SHORT).show()
                    }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) { result ->
                    if (result[Manifest.permission.RECORD_AUDIO] == true || hasMic()) {
                        if (requestInternalAfterPermission) {
                            requestInternalAfterPermission = false
                            projectionLauncher.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
                        } else startAndOpen()
                    } else micDenied = true
                }

                val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) {
                        // Simpan izin baca selama mungkin (bila penyedia berkas mendukung); abaikan bila tidak.
                        runCatching {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ImportService.enqueue(this@MainActivity, uri)
                        Toast.makeText(this@MainActivity, R.string.import_started, Toast.LENGTH_SHORT).show()
                    }
                }

                val storageFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                    if (uri != null) {
                        runCatching {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                            container.storageVault.saveTree(uri)
                            storageFolderLabel = uri.lastPathSegment?.substringAfterLast(':') ?: "Folder dipilih"
                            container.appScope.launch {
                                try {
                                    container.storageVault.restoreModels()
                                    container.modelStore.refresh()
                                    container.whisperModel.refresh()
                                    val restored = container.storageVault.restoreDatabaseIfEmpty(container.database)
                                    if (restored == 0) {
                                        container.storageVault.mirrorModels()
                                        container.storageVault.backupDatabase(container.database)
                                    }
                                    runOnUiThread {
                                        Toast.makeText(this@MainActivity,
                                            if (restored > 0) "$restored rekaman dan model dipulihkan" else "Folder backup aktif; data lokal dicadangkan",
                                            Toast.LENGTH_LONG).show()
                                    }
                                } catch (e: Exception) {
                                    runOnUiThread { Toast.makeText(this@MainActivity, "Pemulihan gagal: ${e.message}", Toast.LENGTH_LONG).show() }
                                }
                            }
                        }.onFailure { Toast.makeText(this@MainActivity, "Folder tidak dapat digunakan: ${it.message}", Toast.LENGTH_LONG).show() }
                    }
                }

                NavHost(navController = navController, startDestination = ROUTE_HOME) {
                    composable(ROUTE_HOME) {
                        val vm: HomeViewModel = viewModel(
                            factory = HomeViewModel.Factory(container.recordings),
                        )
                        HomeScreen(
                            viewModel = vm,
                            diarizationPrefs = diarizationPrefs,
                            micDenied = micDenied,
                            onOpenRecording = { id -> navController.navigate("$ROUTE_DETAIL/$id") },
                            modelState = modelState,
                            onImportClick = {
                                if (modelState is ModelState.Ready) {
                                    importLauncher.launch(arrayOf("audio/*", "video/*", "application/ogg"))
                                } else {
                                    Toast.makeText(this@MainActivity, R.string.import_need_model, Toast.LENGTH_LONG).show()
                                }
                            },
                            onCancelImport = { id ->
                                if (ImportController.progress.value[id]?.kind == JobKind.REFINE) {
                                    RefineService.cancel(this@MainActivity, id)
                                } else {
                                    ImportService.cancel(this@MainActivity, id)
                                }
                            },
                            onDownloadModel = { container.appScope.launch { container.modelStore.download() } },
                            onChooseStorageFolder = { storageFolderLauncher.launch(container.storageVault.selectedTree()) },
                            storageFolderLabel = storageFolderLabel,
                            accelerationProvider = accelerationProvider,
                            onAccelerationProviderChange = { provider ->
                                accelerationProvider = provider
                                accelerationPrefs.setProvider(provider)
                            },
                            onRecordClick = {
                                when {
                                    RecordingController.state.value.phase != Phase.IDLE ->
                                        navController.navigate(ROUTE_RECORD) { launchSingleTop = true }
                                    else -> showRecordSource = true
                                }
                            },
                            onOpenAbout = { navController.navigate(ROUTE_ABOUT) { launchSingleTop = true } },
                            onOpenSettings = {
                                startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        .setData(Uri.fromParts("package", packageName, null)),
                                )
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    composable(
                        route = "$ROUTE_DETAIL/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.LongType }),
                    ) { entry ->
                        val id = entry.arguments?.getLong("id") ?: return@composable
                        val vm: DetailViewModel = viewModel(
                            key = "detail-$id",
                            factory = DetailViewModel.Factory(container.recordings, id, diarizationPrefs, container.storageVault),
                        )
                        DetailScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            whisperState = whisperState,
                            onDownloadWhisper = { container.appScope.launch { container.whisperModel.download() } },
                            onRefine = { RefineService.enqueue(this@MainActivity, id) },
                            onSendToAi = { navController.navigate("$ROUTE_SEND/$id") },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    composable(
                        route = "$ROUTE_SEND/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.LongType }),
                    ) { entry ->
                        val id = entry.arguments?.getLong("id") ?: return@composable
                        val vm: DetailViewModel = viewModel(
                            key = "send-$id",
                            factory = DetailViewModel.Factory(container.recordings, id, diarizationPrefs),
                        )
                        SendToAiScreen(
                            viewModel = vm,
                            prefs = aiPrefs,
                            onBack = { navController.popBackStack() },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    composable(ROUTE_ABOUT) {
                        AboutScreen(onBack = { navController.popBackStack() }, modifier = Modifier.fillMaxSize())
                    }
                    composable(ROUTE_RECORD) {
                        RecordScreen(
                            onFinished = { navController.popBackStack(ROUTE_HOME, inclusive = false) },
                            onEnterPip = { enterTranscriptPip() },
                            pipMode = pipMode,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                if (showRecordSource) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showRecordSource = false },
                        title = { androidx.compose.material3.Text("Pilih sumber audio") },
                        text = { androidx.compose.material3.Text("Audio perangkat dapat menangkap suara media yang diizinkan aplikasi lain. Mikrofon merekam suara sekitar.") },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                showRecordSource = false
                                if (hasMic()) startAndOpen() else permissionLauncher.launch(requiredPermissions())
                            }) { androidx.compose.material3.Text("Mikrofon") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                showRecordSource = false
                                if (!hasMic()) {
                                    requestInternalAfterPermission = true
                                    permissionLauncher.launch(requiredPermissions())
                                } else {
                                    projectionLauncher.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
                                }
                            }) { androidx.compose.material3.Text("Audio perangkat") }
                        },
                    )
                }
            }
        }
    }

    private fun hasMic() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }

    private companion object {
        const val ROUTE_HOME = "home"
        const val ROUTE_RECORD = "record"
        const val ROUTE_DETAIL = "detail"
        const val ROUTE_SEND = "send"
        const val ROUTE_ABOUT = "about"
    }
}
