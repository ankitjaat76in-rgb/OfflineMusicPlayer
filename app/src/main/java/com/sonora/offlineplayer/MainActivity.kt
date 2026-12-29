package com.sonora.offlineplayer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.sonora.offlineplayer.playback.PlaybackService
import com.sonora.offlineplayer.ui.PendingTagWrite
import com.sonora.offlineplayer.ui.SonoraMainScreen
import com.sonora.offlineplayer.ui.SonoraViewModel
import com.sonora.offlineplayer.ui.screens.PermissionScreen
import com.sonora.offlineplayer.ui.theme.SonoraTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SonoraViewModel by viewModels()

    private var hasAudioPermission by mutableStateOf(false)
    private var isPermanentlyDenied by mutableStateOf(false)
    private var openNowPlayingTrigger by mutableStateOf(false)
    private var activePendingTagWrite: PendingTagWrite? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        openNowPlayingTrigger = intent?.getBooleanExtra(PlaybackService.EXTRA_OPEN_NOW_PLAYING, false) == true
        refreshPermissionState()

        setContent {
            val preferences by viewModel.userPreferences.collectAsState()
            val albumColorTheme by viewModel.albumColorTheme.collectAsState()

            val writePermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                val pending = activePendingTagWrite
                activePendingTagWrite = null
                if (result.resultCode == Activity.RESULT_OK && pending != null) {
                    viewModel.onWritePermissionGranted(pending)
                }
            }

            val permissionsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { grants ->
                val audioPerm = requiredAudioPermission()
                val granted = grants[audioPerm] == true || hasRequiredAudioPermission()
                hasAudioPermission = granted
                if (granted) {
                    isPermanentlyDenied = false
                    viewModel.onStoragePermissionGranted()
                } else {
                    isPermanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
                        this@MainActivity,
                        audioPerm
                    )
                }
            }

            LaunchedEffect(Unit) {
                if (hasAudioPermission) {
                    viewModel.onStoragePermissionGranted()
                    // Ask POST_NOTIFICATIONS smoothly on Android 13+ if not yet granted
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    }
                }
            }

            LaunchedEffect(Unit) {
                viewModel.pendingTagWrite.collect { pending ->
                    activePendingTagWrite = pending
                    writePermissionLauncher.launch(
                        IntentSenderRequest.Builder(pending.intentSender).build()
                    )
                }
            }

            SonoraTheme(
                oledBlack = preferences.oledBlackEnabled,
                albumColorTheme = albumColorTheme,
                dynamicColorsEnabled = preferences.dynamicAlbumColorsEnabled
            ) {
                if (hasAudioPermission) {
                    SonoraMainScreen(
                        viewModel = viewModel,
                        openNowPlayingTrigger = openNowPlayingTrigger,
                        onConsumedOpenNowPlaying = { openNowPlayingTrigger = false }
                    )
                } else {
                    PermissionScreen(
                        isPermanentlyDenied = isPermanentlyDenied,
                        onRequestPermission = {
                            val toRequest = buildList {
                                add(requiredAudioPermission())
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            permissionsLauncher.launch(toRequest)
                        },
                        onOpenSettings = {
                            val uri = Uri.fromParts("package", packageName, null)
                            startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
                            )
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val previouslyGranted = hasAudioPermission
        refreshPermissionState()
        if (hasAudioPermission && !previouslyGranted) {
            viewModel.onStoragePermissionGranted()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(PlaybackService.EXTRA_OPEN_NOW_PLAYING, false)) {
            openNowPlayingTrigger = true
        }
    }

    private fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun hasRequiredAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, requiredAudioPermission()) ==
            PackageManager.PERMISSION_GRANTED

    private fun refreshPermissionState() {
        hasAudioPermission = hasRequiredAudioPermission()
        if (hasAudioPermission) {
            isPermanentlyDenied = false
        }
    }
}
