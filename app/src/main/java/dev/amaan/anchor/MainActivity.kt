package dev.amaan.anchor

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import dev.amaan.anchor.health.HealthConnectSleepDataSource
import dev.amaan.anchor.ui.AnchorScreen
import dev.amaan.anchor.ui.AnchorTheme
import dev.amaan.anchor.ui.AnchorViewModel
import dev.amaan.anchor.ui.SettingsSheet
import dev.amaan.anchor.ui.SetupActions

class MainActivity : ComponentActivity() {

    private val viewModel: AnchorViewModel by viewModels()
    private val healthConnect by lazy { HealthConnectSleepDataSource(this) }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDeviceState()
        viewModel.refreshSchedule()
        viewModel.refreshUsage()
        viewModel.refreshHealth()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AnchorTheme {
                val state by viewModel.state.collectAsState()
                var showSettings by remember { mutableStateOf(false) }

                val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refreshDeviceState() }
                val healthPermission = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
                    viewModel.refreshDeviceState()
                    viewModel.refreshHealth(force = true)
                }
                val allowNotifications = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }

                // First launch: ask for the one permission Android lets us ask for in-app.
                LaunchedEffect(Unit) { if (!viewModel.notificationsGranted()) allowNotifications() }

                val setup = SetupActions(
                        allowNotifications = allowNotifications,
                        allowExactAlarm = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                        },
                        openAccessibility = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        openUsageAccess = { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                        connectHealth = {
                            if (state.device.healthGranted) startActivity(HealthConnectClient.getHealthConnectManageDataIntent(this))
                            else healthPermission.launch(healthConnect.readPermissions)
                        },
                    )

                AnchorScreen(
                    state = state,
                    setup = setup,
                    onStartBlock = viewModel::startBlock,
                    onEndBlock = viewModel::endBlock,
                    onStartRecovery = viewModel::startRecovery,
                    onSnoozeRecovery = viewModel::snoozeRecovery,
                    onClearRecovery = viewModel::clearRecovery,
                    onOpenSettings = { showSettings = true },
                )

                if (showSettings) {
                    SettingsSheet(
                        config = state.config,
                        onSave = viewModel::updateConfig,
                        blockDefaults = state.blockDefaults,
                        onSaveBlockDefaults = viewModel::saveBlockDefaults,
                        device = state.device,
                        setup = setup,
                        pause = state.pause,
                        onPause = viewModel::pauseUntil,
                        onResume = viewModel::resume,
                        onDismiss = { showSettings = false },
                    )
                }
            }
        }
    }
}
