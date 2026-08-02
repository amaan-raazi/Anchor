package dev.amaan.anchor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.amaan.anchor.core.AnchorConfig
import dev.amaan.anchor.core.AnchorShift
import dev.amaan.anchor.core.formatClock
import dev.amaan.anchor.core.formatDuration
import dev.amaan.anchor.data.Pause
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    config: AnchorConfig,
    notificationsGranted: Boolean,
    pause: Pause?,
    targetWake: Int?,
    shiftProgress: AnchorShift.Progress?,
    onGrantNotifications: () -> Unit,
    onSetTarget: (Int?) -> Unit,
    onPause: (LocalDate) -> Unit,
    onResume: () -> Unit,
    onSave: (AnchorConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingAnchor by remember { mutableStateOf(false) }
    var advancedSchedule by remember { mutableStateOf(false) }
    var draft by remember(config) { mutableStateOf(config) }

    fun save(next: AnchorConfig) {
        draft = next
        onSave(next)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AnchorBg,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            if (editingAnchor) {
                TextButton(onClick = { editingAnchor = false }) {
                    Text("‹ settings", color = AnchorDim, fontSize = 13.sp)
                }
                Text("edit anchor", color = AnchorFg, fontSize = 22.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(12.dp))

                Stepper("wake anchor", formatClock(draft.wakeMinutes)) { delta ->
                    save(draft.copy(wakeMinutes = (draft.wakeMinutes + delta * 30 + 1440) % 1440))
                }

                ShiftSection(draft.wakeMinutes, targetWake, shiftProgress, onSetTarget)

                Spacer(Modifier.height(26.dp))
                HorizontalDivider(color = AnchorLine)
                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = { advancedSchedule = !advancedSchedule },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(11.dp),
                ) {
                    Text(
                        if (advancedSchedule) "hide advanced schedule" else "advanced schedule",
                        color = AnchorFg,
                    )
                }

                if (advancedSchedule) {
                    Stepper("sleep target", formatDuration(draft.sleepMinutes)) { delta ->
                        save(draft.copy(sleepMinutes = (draft.sleepMinutes + delta * 30).coerceIn(5 * 60, 11 * 60)))
                    }
                    Stepper("wind-down", "${draft.windDownMinutes} min") { delta ->
                        save(draft.copy(windDownMinutes = (draft.windDownMinutes + delta * 15).coerceIn(15, 120)))
                    }
                } else {
                    Text(
                        "${formatDuration(draft.sleepMinutes)} sleep · ${draft.windDownMinutes} min wind-down",
                        color = AnchorDimmer,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            } else {
                Text("settings", color = AnchorFg, fontSize = 22.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("anchor", color = AnchorFg, fontSize = 16.sp)
                        Text(
                            "${formatClock(draft.wakeMinutes)} · bed ${formatClock(draft.bedMinutes)}",
                            color = AnchorDimmer,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = { editingAnchor = true },
                        shape = RoundedCornerShape(9.dp),
                    ) { Text("edit", color = AnchorFg, fontSize = 13.sp) }
                }

                if (!notificationsGranted) {
                    PermissionRow(
                        text = "allow notifications for wind-down and out-of-bed checks.",
                        action = "allow",
                        onClick = onGrantNotifications,
                    )
                }
                PauseSection(pause, onPause, onResume, onDismiss)
            }

        }
    }
}


@Composable
private fun ShiftSection(
    currentWake: Int,
    targetWake: Int?,
    progress: AnchorShift.Progress?,
    onSetTarget: (Int?) -> Unit,
) {
    Spacer(Modifier.height(26.dp))
    HorizontalDivider(color = AnchorLine)
    Spacer(Modifier.height(16.dp))

    var enabled by remember(targetWake) { mutableStateOf(targetWake != null) }
    var target by remember(targetWake, currentWake) {
        mutableIntStateOf(targetWake ?: (currentWake - AnchorShift.STEP_MINUTES + 1440) % 1440)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("gradually move my anchor", color = AnchorFg, fontSize = 16.sp)
        Switch(
            checked = enabled,
            onCheckedChange = { checked ->
                enabled = checked
                onSetTarget(if (checked) target else null)
            },
        )
    }

    if (!enabled) {
        Text(
            "off keeps the wake anchor fixed.",
            color = AnchorDimmer,
            fontSize = 12.5.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
    } else {
        Text(
            "moves 30 minutes after 5 successful days out of 7.",
            color = AnchorDimmer,
            fontSize = 12.5.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )

        Stepper("target wake", formatClock(target)) { delta ->
            target = (target + delta * AnchorShift.STEP_MINUTES + 1440) % 1440
            onSetTarget(target)
        }

        Text(
            AnchorShift.summary(
                progress ?: AnchorShift.Progress(0, 5, 0, 7, target == currentWake, false),
                currentWake,
                target,
            ),
            color = AnchorDim,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
private fun PauseSection(
    pause: Pause?,
    onPause: (LocalDate) -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
) {
    Spacer(Modifier.height(26.dp))
    HorizontalDivider(color = AnchorLine)
    Spacer(Modifier.height(16.dp))

    if (pause != null) {
        val left = pause.daysLeft(LocalDate.now())
        Text("paused", color = AnchorAmber, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "everything is off until ${pause.until}" +
                if (left > 0) " · $left day${if (left == 1L) "" else "s"} left." else " · back tomorrow.",
            color = AnchorDimmer,
            fontSize = 12.5.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
        )
        OutlinedButton(
            onClick = { onResume(); onDismiss() },
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(11.dp),
        ) { Text("resume now", color = AnchorFg, fontSize = 14.sp) }
    } else {
        var days by remember { mutableIntStateOf(7) }

        Text("pause", color = AnchorFg, fontSize = 16.sp)
        Text(
            "stops reminders without breaking the streak.",
            color = AnchorDimmer,
            fontSize = 12.5.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )

        Stepper("length", "$days day${if (days == 1) "" else "s"}") { delta ->
            days = (days + delta).coerceIn(1, 365)
        }

        Text(
            "back on ${LocalDate.now().plusDays(days.toLong())}",
            color = AnchorDim,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 10.dp, bottom = 12.dp),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 14, 30).forEach { preset ->
                OutlinedButton(
                    onClick = { days = preset },
                    modifier = Modifier.weight(1f).height(40.dp),
                    shape = RoundedCornerShape(9.dp),
                ) { Text("$preset", color = AnchorDim, fontSize = 12.sp) }
            }
        }

        Button(
            onClick = { onPause(LocalDate.now().plusDays(days - 1L)); onDismiss() },
            modifier = Modifier.fillMaxWidth().height(46.dp).padding(top = 10.dp),
            shape = RoundedCornerShape(11.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AnchorAmber,
                contentColor = AnchorBg,
            ),
        ) { Text("pause $days day${if (days == 1) "" else "s"}", fontWeight = FontWeight.SemiBold) }

    }
}

@Composable
private fun Stepper(label: String, value: String, onChange: (Int) -> Unit) {
    Column {
        HorizontalDivider(color = AnchorLine)
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = AnchorDim, fontSize = 14.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { onChange(-1) },
                    shape = RoundedCornerShape(9.dp),
                ) { Text("−", color = AnchorFg) }
                Text(
                    value,
                    color = AnchorFg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
                OutlinedButton(
                    onClick = { onChange(1) },
                    shape = RoundedCornerShape(9.dp),
                ) { Text("+", color = AnchorFg) }
            }
        }
    }
}

@Composable
private fun PermissionRow(text: String, action: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = AnchorAmber, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onClick, shape = RoundedCornerShape(9.dp)) {
            Text(action, color = AnchorFg, fontSize = 13.sp)
        }
    }
}
