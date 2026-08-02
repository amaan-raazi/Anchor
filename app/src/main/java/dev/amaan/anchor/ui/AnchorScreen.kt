package dev.amaan.anchor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.amaan.anchor.core.AnchorShift
import dev.amaan.anchor.core.Phase
import dev.amaan.anchor.core.formatClock
import dev.amaan.anchor.core.formatDuration

@Composable
fun AnchorScreen(
    state: AnchorUiState,
    onStart: (String) -> Unit,
    onEnd: () -> Unit,
    onLogWake: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val phase = state.day.phase

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(phase.background())
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Header(state, onOpenSettings)

        Spacer(Modifier.height(18.dp))

        if (state.isPaused) {
            PausedBanner(state, onOpenSettings)
            return@Column
        }

        DrainRing(
            fraction = state.day.fractionRemaining,
            color = phase.color(),
            windDownFraction = windDownFraction(state),
        ) {
            RingCentre(state)
        }

        Spacer(Modifier.height(24.dp))

        val anchorDifference = AnchorShift.signedDistance(state.config.wakeMinutes, state.nowMinutes)
        if (!state.loggedToday && anchorDifference in -180..240) {
            WakeCard(state, onLogWake)
            Spacer(Modifier.height(11.dp))
        }

        FocusCard(state, onStart, onEnd)
        Spacer(Modifier.height(24.dp))
    }
}

private fun windDownFraction(state: AnchorUiState): Float {
    val waking = state.config.wakingMinutes
    if (waking <= 0) return -1f
    val offset = dev.amaan.anchor.core.forward(state.config.wakeMinutes, state.config.windStartMinutes)
    return if (state.day.phase == Phase.NIGHT) -1f else offset.toFloat() / waking
}

@Composable
private fun PausedBanner(state: AnchorUiState, onOpenSettings: () -> Unit) {
    val pause = state.pause ?: return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(top = 60.dp, bottom = 40.dp),
    ) {
        Text("paused", color = AnchorDimmer, fontSize = 34.sp, fontWeight = FontWeight.Light)
        Text(
            "back on ${pause.until.plusDays(1)}",
            color = AnchorDimmer,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(
            "nothing is running. your streak is untouched.",
            color = AnchorDimmer,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 26.dp),
        )
        TextButton(onClick = onOpenSettings, modifier = Modifier.padding(top = 8.dp)) {
            Text("resume early", color = AnchorDim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Header(state: AnchorUiState, onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("anchor ", color = AnchorDim, fontSize = 12.sp)
                Text(
                    formatClock(state.config.wakeMinutes),
                    color = AnchorFg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (state.streak > 0) "  ·  held ${state.streak}d" else "  ·  not held yet",
                    color = AnchorDim,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                state.recentWakes.forEach { logged ->
                    Box(
                        Modifier
                            .size(6.dp)
                            .background(
                                color = when {
                                    logged == null -> AnchorDimmer
                                    AnchorShift.isHit(state.config.wakeMinutes, logged) -> AnchorGreen
                                    else -> AnchorRed.copy(alpha = 0.45f)
                                },
                                shape = CircleShape,
                            )
                    )
                }
            }
        }
        TextButton(onClick = onOpenSettings) {
            Text("settings", color = AnchorDim, fontSize = 12.sp)
        }
    }
}

@Composable
private fun RingCentre(state: AnchorUiState) {
    val day = state.day
    val phase = day.phase

    val big: String
    val sub: String
    when (phase) {
        Phase.NIGHT -> {
            big = formatDuration(day.minutesToWake)
            sub = "to anchor · ${formatDuration(day.minutesToWake)} available for sleep"
        }
        Phase.WIND_DOWN -> {
            big = formatDuration(day.minutesToBed)
            sub = "to bed · wind down"
        }
        Phase.DAY -> {
            big = formatDuration(day.sinceWake)
            sub = "of today gone · ${day.percentGone}% gone\n" +
                "wind-down ${formatClock(state.config.windStartMinutes)} · " +
                "bed ${formatClock(state.config.bedMinutes)}"
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 12.dp),
    ) {
        Text(
            text = big,
            color = phase.color(),
            fontSize = 44.sp,
            fontWeight = FontWeight.Light,
        )
        Text(
            text = sub,
            color = AnchorDim,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = formatClock(state.nowMinutes),
            color = AnchorDimmer,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 5.dp),
        )
    }
}

@Composable
private fun AnchorCardShell(label: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = AnchorCard),
    ) {
        Column(Modifier.padding(15.dp)) {
            Text(
                label,
                color = AnchorDimmer,
                fontSize = 10.sp,
                letterSpacing = 1.4.sp,
            )
            Spacer(Modifier.height(9.dp))
            content()
        }
    }
}

@Composable
private fun WakeCard(state: AnchorUiState, onLogWake: () -> Unit) {
    val diff = AnchorShift.signedDistance(state.config.wakeMinutes, state.nowMinutes)
    val message = when {
        diff in -30..30 -> "at your anchor."
        diff > 30 -> "${formatDuration(diff)} after your anchor."
        else -> "${formatDuration(-diff)} before your anchor."
    }

    AnchorCardShell("morning") {
        Text(message, color = AnchorDim, fontSize = 14.sp)
        Spacer(Modifier.height(13.dp))
        Button(
            onClick = onLogWake,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(11.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = state.day.phase.color(),
                contentColor = AnchorBg,
            ),
        ) { Text("i'm out of bed", fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun FocusCard(
    state: AnchorUiState,
    onStart: (String) -> Unit,
    onEnd: () -> Unit,
) {
    var task by remember { mutableStateOf("") }
    val session = state.session

    AnchorCardShell("focus") {
        if (session == null) {
            OutlinedTextField(
                value = task,
                onValueChange = { task = it },
                placeholder = { Text("one thing. what is it?", color = AnchorDimmer) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = AnchorFg,
                    unfocusedTextColor = AnchorFg,
                    focusedBorderColor = AnchorLine,
                    unfocusedBorderColor = AnchorLine,
                    cursorColor = AnchorAccent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    onStart(task); task = ""
                }),
            )
            Spacer(Modifier.height(13.dp))
            Button(
                onClick = { onStart(task); task = "" },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = state.day.phase.color(),
                    contentColor = AnchorBg,
                ),
            ) { Text("start", fontWeight = FontWeight.SemiBold) }
        } else {
            val elapsed = ((System.currentTimeMillis() - session.startedAt) / 60_000L).toInt()

            Text(session.task, color = AnchorFg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Stat(formatDuration(elapsed), "elapsed")
            Spacer(Modifier.height(13.dp))
            OutlinedButton(
                onClick = onEnd,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(11.dp),
            ) { Text("done", color = AnchorDim, fontSize = 14.sp) }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(value, color = AnchorFg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(" $label", color = AnchorDim, fontSize = 12.sp)
    }
}
