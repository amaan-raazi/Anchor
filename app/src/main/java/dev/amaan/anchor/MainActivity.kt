package dev.amaan.anchor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.amaan.anchor.ui.AnchorScreen
import dev.amaan.anchor.ui.AnchorTheme
import dev.amaan.anchor.ui.AnchorViewModel
import dev.amaan.anchor.ui.SettingsSheet
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val viewModel: AnchorViewModel by viewModels()
    private val permissionEpoch = MutableStateFlow(0)

    override fun onResume() {
        super.onResume()
        permissionEpoch.value += 1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AnchorTheme {
                val state by viewModel.state.collectAsState()
                val permissionVersion by permissionEpoch.collectAsState()
                val context = LocalContext.current
                var showSettings by remember { mutableStateOf(false) }

                val notificationPermission = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { }

                AnchorScreen(
                    state = state,
                    onStart = viewModel::startSession,
                    onEnd = viewModel::endSession,
                    onLogWake = viewModel::logWakeNow,
                    onOpenSettings = { showSettings = true },
                )

                if (showSettings) {
                    @Suppress("UNUSED_VARIABLE")
                    val refreshPermissions = permissionVersion
                    SettingsSheet(
                        config = state.config,
                        notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED,
                        pause = state.pause,
                        targetWake = state.targetWake,
                        shiftProgress = state.shiftProgress,
                        onGrantNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onSetTarget = viewModel::setTargetWake,
                        onPause = viewModel::pauseUntil,
                        onResume = viewModel::resume,
                        onSave = viewModel::updateConfig,
                        onDismiss = { showSettings = false },
                    )
                }
            }
        }
    }

}
