package dev.amaan.anchor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.amaan.anchor.core.Phase

val AnchorBg = Color(0xFF0B0A0D)
val AnchorBgNight = Color(0xFF100A0E)
val AnchorCard = Color(0xFF151218)
val AnchorLine = Color(0xFF28212F)
val AnchorFg = Color(0xFFECEAE7)
val AnchorDim = Color(0xFF91889D)
val AnchorDimmer = Color(0xFF4C4454)

val AnchorAccent = Color(0xFF966FD6)
val AnchorAmber = Color(0xFFC7A56A)
val AnchorRed = Color(0xFFC87388)
val AnchorGreen = Color(0xFF82B39A)

fun Phase.color(): Color = when (this) {
    Phase.DAY -> AnchorAccent
    Phase.WIND_DOWN -> AnchorAmber
    Phase.NIGHT -> AnchorRed
}

fun Phase.background(): Color = if (this == Phase.NIGHT) AnchorBgNight else AnchorBg

private val scheme = darkColorScheme(
    primary = AnchorAccent,
    onPrimary = AnchorBg,
    background = AnchorBg,
    onBackground = AnchorFg,
    surface = AnchorCard,
    onSurface = AnchorFg,
)

@Composable
fun AnchorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
