package dev.amaan.anchor.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

fun formatDuration(minutes: Int): String {
    val m = minutes.coerceAtLeast(0)
    val h = m / 60
    return if (h > 0) String.format(Locale.UK, "%dh %02dm", h, m % 60)
    else String.format(Locale.UK, "%dm", m % 60)
}

fun formatDuration(minutes: Long): String = formatDuration(minutes.toInt())

fun formatClock(minutes: Int): String {
    val m = wrap(minutes)
    return String.format(Locale.UK, "%02d:%02d", m / 60, m % 60)
}

fun LocalDateTime.minutesSinceMidnight(): Int = hour * 60 + minute

fun LocalDate.key(): String = toString()
