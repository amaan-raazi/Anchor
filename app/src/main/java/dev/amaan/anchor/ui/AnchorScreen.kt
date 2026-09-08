package dev.amaan.anchor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.amaan.anchor.core.RecoveryPolicy
import dev.amaan.anchor.core.formatClock
import dev.amaan.anchor.core.formatDuration
import java.time.LocalDate

/** Everything the home screen can ask the activity to do. */
data class SetupActions(
    val allowNotifications: () -> Unit,
    val allowExactAlarm: () -> Unit,
    val openAccessibility: () -> Unit,
    val openUsageAccess: () -> Unit,
    val connectHealth: () -> Unit,
)

@Composable
fun AnchorScreen(
    state: AnchorUiState,
    setup: SetupActions,
    onStartBlock: () -> Unit,
    onEndBlock: () -> Unit,
    onStartRecovery: (Int) -> Unit,
    onSnoozeRecovery: () -> Unit,
    onClearRecovery: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().background(AnchorBg).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("anchor", color = AnchorAccent, fontSize = 13.sp, letterSpacing = 2.sp)
            OutlinedButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, AnchorLine),
                modifier = Modifier.height(44.dp),
            ) { Text("settings", color = AnchorDim, fontSize = 13.sp) }
        }
        Spacer(Modifier.height(12.dp))

        if (state.isPaused) {
            Section("paused") {
                Text("back after ${state.pause?.until?.plusDays(1)}", color = AnchorFg, fontSize = 20.sp, fontWeight = FontWeight.Light)
            }
            return@Column
        }

        if (state.device.needsSetup) {
            SetupCard(state, setup)
            Spacer(Modifier.height(12.dp))
        }

        TodayCard(state, onStartBlock, onEndBlock)

        if (state.recoveryProposed || state.recoveryPlan != null) {
            Spacer(Modifier.height(12.dp))
            RecoveryCard(state, onStartRecovery, onSnoozeRecovery, onClearRecovery)
        }

        Spacer(Modifier.height(12.dp))
        ScreenTimeCard(state)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Section(label: String, trailing: String? = null, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AnchorCard),
        border = BorderStroke(1.dp, AnchorLine),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, color = AnchorAccent, fontSize = 11.sp, letterSpacing = 1.6.sp)
                trailing?.let { Text(it, color = AnchorDim, fontSize = 11.sp) }
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SetupCard(state: AnchorUiState, setup: SetupActions) {
    val d = state.device
    Section("setup") {
        if (!d.notifications) SetupRow("notifications", "allow", setup.allowNotifications)
        if (!d.exactAlarm) SetupRow("exact alarm", "allow", setup.allowExactAlarm)
        if (!d.serviceEnabled) SetupRow("app blocking", "enable", setup.openAccessibility)
        if (!d.usageAccess) SetupRow("screen time", "allow", setup.openUsageAccess)
        if (d.healthAvailable && !d.healthGranted) SetupRow("health connect · missed wakes from zepp", "connect", setup.connectHealth)
    }
}

@Composable
private fun SetupRow(text: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = AnchorFg, fontSize = 14.sp, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onClick, shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, AnchorAccent)) {
            Text(action, color = AnchorAccent, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TodayCard(state: AnchorUiState, onStartBlock: () -> Unit, onEndBlock: () -> Unit) {
    val config = state.effectiveConfig
    val defaults = state.blockDefaults
    // Hierarchy: the wake the band recorded is the fact of the day and is largest; the schedule is context.
    Section("today", trailing = "wake ${formatClock(config.wakeMinutes)} · bed ${formatClock(config.bedMinutes)}") {
        val wake = state.todayWake
        Text(
            wake?.let(::formatClock) ?: "—",
            color = if (state.todayLate) AnchorAmber else AnchorFg, fontSize = 40.sp, fontWeight = FontWeight.Light,
        )
        Text(
            when {
                wake == null -> "no wake yet · zepp"
                state.todayLate -> "late · zepp"
                else -> "woke · zepp"
            },
            color = if (state.todayLate) AnchorAmber else if (wake == null) AnchorDimmer else AnchorAccent, fontSize = 13.sp,
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.blockSummary ?: if (defaults.isEmpty) "no apps chosen" else "no block",
                color = AnchorDim, fontSize = 14.sp, modifier = Modifier.weight(1f),
            )
            if (state.blockActive) TextButton(onClick = onEndBlock) { Text("end", color = AnchorDimmer, fontSize = 12.sp) }
            else if (!defaults.isEmpty) TextButton(onClick = onStartBlock) { Text("start", color = AnchorAccent, fontSize = 12.sp) }
        }
        if (state.recoveryFinishedToday) {
            Text("back on ${formatClock(state.config.wakeMinutes)}", color = AnchorGreen, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun RecoveryCard(state: AnchorUiState, onStart: (Int) -> Unit, onSnooze: () -> Unit, onClear: () -> Unit) {
    val plan = state.recoveryPlan
    Section("recovery") {
        if (plan == null) {
            var step by remember { mutableIntStateOf(30) }
            val ladder = state.ladder(step)
            Text("${RecoveryPolicy.RUN_DAYS} late mornings", color = AnchorFg, fontSize = 15.sp)
            state.recoveryStartWake?.let { start ->
                Text(
                    "${formatClock(start)} → ${formatClock(state.config.wakeMinutes)} · ${ladder.size} day${if (ladder.size == 1) "" else "s"}",
                    color = AnchorDim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
                )
                Ladder(ladder)
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("step", color = AnchorDimmer, fontSize = 11.sp)
                RecoveryPolicy.STEPS.forEach { candidate -> Chip("${candidate}m", step == candidate) { step = candidate } }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onStart(step) }, enabled = state.recoveryStartWake != null,
                    modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AnchorAccent, contentColor = AnchorBg),
                ) { Text("start plan", fontWeight = FontWeight.SemiBold) }
                OutlinedButton(onClick = onSnooze, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, AnchorLine)) {
                    Text("not now", color = AnchorDim)
                }
            }
        } else {
            val ladder = state.ladder(plan.stepMinutes)
            Text(
                if (ladder.isEmpty()) "wake ${formatClock(plan.desiredWake)} · one more on-time morning"
                else "wake ${formatClock(plan.temporaryWake)} → ${formatClock(plan.desiredWake)} · ${ladder.size} day${if (ladder.size == 1) "" else "s"} left",
                color = AnchorFg, fontSize = 15.sp,
            )
            plan.lastReason?.let { Text(it, color = AnchorDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
            Ladder(ladder)
            state.health?.let {
                Text("last night ${formatDuration(it.sleepMinutes)}", color = AnchorDimmer, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            }
            TextButton(onClick = onClear) { Text("end plan", color = AnchorDimmer, fontSize = 12.sp) }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) AnchorFg else AnchorDim,
        fontSize = 12.sp,
        modifier = Modifier
            .background(if (selected) AnchorAccentSoft else AnchorBg, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
private fun Ladder(ladder: List<Int>) {
    if (ladder.isEmpty()) return
    Text(
        ladder.take(8).joinToString(" · ") { formatClock(it) } + if (ladder.size > 8) " · …" else "",
        color = AnchorDimmer, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun ScreenTimeCard(state: AnchorUiState) {
    var expanded by remember { mutableStateOf(false) }
    Section("screen time", trailing = if (state.device.usageAccess) null else "needs usage access") {
        Column(Modifier.clickable { expanded = !expanded }) {
            Text(formatDuration(state.screenTimeToday), color = AnchorFg, fontSize = 40.sp, fontWeight = FontWeight.Light)
            state.topAppsToday.forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(row.label.lowercase(), color = AnchorDim, fontSize = 13.sp)
                    Text(formatDuration(row.minutes), color = AnchorDim, fontSize = 13.sp)
                }
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                (1..6).forEach { offset ->
                    val date = LocalDate.now().minusDays(offset.toLong())
                    val total = state.usageSnapshots.filter { it.date == date }.sumOf { it.minutes }
                    Row(Modifier.fillMaxWidth().padding(top = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(date.toString(), color = AnchorDimmer, fontSize = 11.sp)
                        Text(formatDuration(total), color = AnchorDimmer, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
