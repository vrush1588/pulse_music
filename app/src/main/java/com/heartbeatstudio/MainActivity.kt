package com.heartbeatstudio

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.heartbeatstudio.music.HeartbeatViewModel
import com.heartbeatstudio.music.Screen
import com.heartbeatstudio.ui.AuroraBackground
import com.heartbeatstudio.ui.ConsentScreen
import com.heartbeatstudio.ui.HbBg
import com.heartbeatstudio.ui.HeartbeatTheme
import com.heartbeatstudio.ui.JamScreen
import com.heartbeatstudio.ui.ReadyScreen
import com.heartbeatstudio.ui.TrackScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Single Activity. Flow: Consent -> Ready -> Jam -> Track.
 *
 * Camera / privacy lifecycle (same rules as Pause Pal):
 *  - The camera starts ONLY from startCameraJam(): consent checkbox ticked + "Start jam" tapped +
 *    Android camera permission granted.
 *  - onPause() ends the jam, so the camera never runs in the background.
 *  - Simulated mode never touches the camera.
 */
class MainActivity : ComponentActivity() {

    private val vm: HeartbeatViewModel by viewModels()
    private lateinit var previewView: PreviewView
    private var cameraJob: Job? = null

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) beginCameraJam()
            else vm.permissionMessage =
                "Camera permission is needed to read your pulse and breathing. You can allow it in Android " +
                    "settings, or try simulated mode."
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark app: light status/navigation bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        // Force SDK telemetry OFF before anything else; it is only enabled per jam on opt-in.
        vm.presage.applyPrivacyDefaults()
        vm.presage.bind(this)

        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }

        setContent {
            HeartbeatTheme {
                val bgMood = when (vm.screen) {
                    Screen.Jam -> vm.mood
                    Screen.Track -> vm.lastSummary?.mainMood ?: vm.mood
                    else -> vm.startMood
                }
                AuroraBackground(bgMood) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) { AppContent() }
                }
            }
        }
    }

    @Composable
    private fun AppContent() {
        when (vm.screen) {
            Screen.Consent -> ConsentScreen(
                vm,
                onContinue = { if (vm.cameraConsent) vm.screen = Screen.Ready },
                onSimulated = { vm.beginJam(simulated = true) },
            )

            Screen.Ready -> {
                BackHandler { vm.screen = Screen.Consent }
                ReadyScreen(
                    vm,
                    onStart = ::startCameraJam,
                    onSimulated = { vm.beginJam(simulated = true) },
                    onBack = { vm.screen = Screen.Consent },
                )
            }

            Screen.Jam -> {
                BackHandler { finishJam() }
                KeepScreenOn(vm.active)
                LaunchedEffect(vm.active) {
                    while (vm.active) {
                        delay(1000)
                        if (vm.tick()) { finishJam(); break }
                    }
                }
                JamScreen(vm, previewView, onStop = ::finishJam)
            }

            Screen.Track -> {
                BackHandler { vm.newJam() }
                TrackScreen(vm, onShare = ::shareTrack)
            }
        }
    }

    @Composable
    private fun KeepScreenOn(on: Boolean) {
        val view = LocalView.current
        DisposableEffect(on) {
            view.keepScreenOn = on
            onDispose { view.keepScreenOn = false }
        }
    }

    private fun startCameraJam() {
        if (!vm.cameraConsent) { vm.screen = Screen.Consent; return }
        vm.permissionMessage = null
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) beginCameraJam() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun beginCameraJam() {
        if (!vm.cameraConsent || vm.active) return
        vm.beginJam(simulated = false)
        val previous = cameraJob
        cameraJob = lifecycleScope.launch {
            previous?.join()
            if (!vm.active || vm.presage.running) return@launch
            vm.presage.start(
                surfaceProvider = previewView.surfaceProvider,
                expressions = vm.expressionsOptIn,
                telemetry = vm.telemetryOptIn,
            )
        }
    }

    /** Stop camera + music, save the track, show it. */
    private fun finishJam() {
        if (!vm.active) return
        val previous = cameraJob
        cameraJob = lifecycleScope.launch {
            vm.presage.stop()
            previous?.join()
            vm.endJam()
        }
    }

    /** User-initiated only: shares ONE track through the Android share sheet. */
    private fun shareTrack(file: File) {
        val uri = runCatching { FileProvider.getUriForFile(this, "$packageName.tracks", file) }.getOrNull() ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Share your track"))
    }

    override fun onPause() {
        super.onPause()
        // Never keep the camera (or the music) running when the app is not in the foreground.
        finishJam()
    }
}
