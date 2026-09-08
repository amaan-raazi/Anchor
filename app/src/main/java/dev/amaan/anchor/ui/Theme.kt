package dev.amaan.anchor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Near-black with a violet cast, one purple accent, amber for anything that needs a hand. */
val AnchorBg = Color(0xFF0D0A14)
val AnchorCard = Color(0xFF171126)
val AnchorLine = Color(0xFF2E2347)
val AnchorFg = Color(0xFFEFEAF7)
val AnchorDim = Color(0xFF9F92BD)
val AnchorDimmer = Color(0xFF5E5078)

val AnchorAccent = Color(0xFF9B72E0)
val AnchorAccentSoft = Color(0xFF2C2045)
val AnchorAmber = Color(0xFFC7A56A)
val AnchorGreen = Color(0xFF82B39A)

private val scheme = darkColorScheme(
    primary = AnchorAccent,
    onPrimary = AnchorBg,
    background = AnchorBg,
    onBackground = AnchorFg,
    surface = AnchorCard,
    onSurface = AnchorFg,
    outline = AnchorLine,
)

@Composable
fun AnchorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
