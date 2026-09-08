package dev.amaan.anchor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.amaan.anchor.block.BlockDefaults
import dev.amaan.anchor.block.BudgetMode
import dev.amaan.anchor.core.AnchorConfig
import dev.amaan.anchor.core.formatClock
import dev.amaan.anchor.core.formatDuration
import dev.amaan.anchor.data.Pause
import java.time.LocalDate

/** Four things: the anchor, the block, permissions, pause. Everything saves as you tap. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    config: AnchorConfig,
    onSave: (AnchorConfig) -> Unit,
    blockDefaults: BlockDefaults,
    onSaveBlockDefaults: (BlockDefaults) -> Unit,
    device: DeviceState,
    setup: SetupActions,
    pause: Pause?,
    onPause: (LocalDate) -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(config) { mutableStateOf(config) }
    fun save(next: AnchorConfig) { draft = next; onSave(next) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = AnchorBg, dragHandle = null) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp)) {
            Heading("anchor")
            Stepper("wake", formatClock(draft.wakeMinutes)) { delta -> save(draft.copy(wakeMinutes = (draft.wakeMinutes + delta * 30 + 1440) % 1440)) }
            Stepper("sleep", formatDuration(draft.sleepMinutes)) { delta -> save(draft.copy(sleepMinutes = (draft.sleepMinutes + delta * 30).coerceIn(5 * 60, 11 * 60))) }
            Text("bed ${formatClock(draft.bedMinutes)}", color = AnchorDimmer, fontSize = 12.sp)

            Divider()
            BlockSection(blockDefaults, onSaveBlockDefaults)

            Divider()
            PermissionsSection(device, setup)

            Divider()
            PauseSection(pause, onPause, onResume, onDismiss)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun BlockSection(saved: BlockDefaults, onSave: (BlockDefaults) -> Unit) {
    val apps = rememberLaunchableApps()
    var picking by remember { mutableStateOf(false) }
    val chosen = apps.filter { it.packageName in saved.packages }

    Heading("block")
    Row(
        Modifier.fillMaxWidth().clickable { picking = true }.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
            chosen.take(6).forEach { app ->
                app.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))) }
            }
            Text(
                when (saved.packages.size) { 0 -> "no apps"; 1 -> "1 app"; else -> "${saved.packages.size} apps" },
                color = if (saved.isEmpty) AnchorDimmer else AnchorDim, fontSize = 14.sp,
                modifier = Modifier.padding(start = if (chosen.isEmpty()) 0.dp else 20.dp),
            )
        }
        Text(if (chosen.isEmpty()) "choose" else "edit", color = AnchorAccent, fontSize = 13.sp)
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("budget", color = AnchorDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Chip("hourly", saved.mode == BudgetMode.HOURLY) { onSave(saved.copy(mode = BudgetMode.HOURLY, minutes = 10)) }
        Chip("daily", saved.mode == BudgetMode.DAILY) { onSave(saved.copy(mode = BudgetMode.DAILY, minutes = 120)) }
    }
    val options = if (saved.mode == BudgetMode.HOURLY) listOf(5, 10, 15, 30) else listOf(30, 60, 120, 180)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (saved.mode == BudgetMode.HOURLY) "per hour" else "per day", color = AnchorDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
        options.forEach { option -> Chip("${option}m", saved.minutes == option) { onSave(saved.copy(minutes = option)) } }
    }

    if (picking) {
        AppPicker(
            apps = apps, chosen = saved.packages,
            onToggle = { pkg -> onSave(saved.copy(packages = if (pkg in saved.packages) saved.packages - pkg else saved.packages + pkg)) },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun PermissionsSection(d: DeviceState, setup: SetupActions) {
    Heading("permissions")
    PermissionRow("notifications", d.notifications, setup.allowNotifications)
    PermissionRow("exact alarm", d.exactAlarm, setup.allowExactAlarm)
    PermissionRow("app blocking", d.serviceEnabled, setup.openAccessibility)
    PermissionRow("screen time", d.usageAccess, setup.openUsageAccess)
    if (d.healthAvailable) PermissionRow("health connect · missed wakes from zepp", d.healthGranted, setup.connectHealth)
}

@Composable
private fun PermissionRow(label: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = AnchorFg, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(if (on) "on" else "off", color = if (on) AnchorAccent else AnchorAmber, fontSize = 13.sp)
    }
}

@Composable
private fun PauseSection(pause: Pause?, onPause: (LocalDate) -> Unit, onResume: () -> Unit, onDismiss: () -> Unit) {
    Heading("pause")
    if (pause != null) {
        val left = pause.daysLeft(LocalDate.now())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (left > 0) "$left day${if (left == 1L) "" else "s"} left" else "back tomorrow", color = AnchorAmber, fontSize = 14.sp)
            OutlinedButton(onClick = { onResume(); onDismiss() }, shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, AnchorAccent)) {
                Text("resume", color = AnchorAccent, fontSize = 13.sp)
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 14, 30).forEach { days ->
                OutlinedButton(
                    onClick = { onPause(LocalDate.now().plusDays(days - 1L)); onDismiss() },
                    modifier = Modifier.weight(1f).height(42.dp), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, AnchorLine),
                ) { Text("$days days", color = AnchorDim, fontSize = 13.sp) }
            }
        }
    }
}

@Composable
private fun Heading(title: String) {
    Text(title, color = AnchorAccent, fontSize = 11.sp, letterSpacing = 1.6.sp)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Divider() {
    Spacer(Modifier.height(20.dp))
    HorizontalDivider(color = AnchorLine)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun Stepper(label: String, value: String, onChange: (Int) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = AnchorDim, fontSize = 14.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { onChange(-1) }, shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, AnchorLine)) { Text("−", color = AnchorFg) }
            Text(value, color = AnchorFg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp))
            OutlinedButton(onClick = { onChange(1) }, shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, AnchorLine)) { Text("+", color = AnchorFg) }
        }
    }
}
