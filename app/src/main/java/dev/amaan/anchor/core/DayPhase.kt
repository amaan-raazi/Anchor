package dev.amaan.anchor.core

import kotlin.math.roundToInt

const val MINUTES_PER_DAY = 1440

data class AnchorConfig(
    val wakeMinutes: Int = 10 * 60,
    val sleepMinutes: Int = 8 * 60,
    val windDownMinutes: Int = 30,
) {
    val bedMinutes: Int get() = wrap(wakeMinutes - sleepMinutes)
    val windStartMinutes: Int get() = wrap(bedMinutes - windDownMinutes)
    val wakingMinutes: Int get() = forward(wakeMinutes, bedMinutes)

    companion object {
        val DEFAULT = AnchorConfig()
    }
}

enum class Phase { DAY, WIND_DOWN, NIGHT }

data class DayState(
    val phase: Phase,
    val config: AnchorConfig,
    val sinceWake: Int,
    val minutesLeftOfDay: Int,
    val minutesToBed: Int,
    val minutesToWake: Int,
) {
    val fractionRemaining: Float
        get() = when (phase) {
            Phase.NIGHT -> {
                val nightLength = MINUTES_PER_DAY - config.wakingMinutes
                if (nightLength <= 0) 0f else minutesToWake.toFloat() / nightLength
            }
            else -> {
                val waking = config.wakingMinutes
                if (waking <= 0) 0f else minutesLeftOfDay.toFloat() / waking
            }
        }.coerceIn(0f, 1f)

    val percentGone: Int
        get() = if (phase == Phase.NIGHT || config.wakingMinutes <= 0) 100
        else ((1f - minutesLeftOfDay.toFloat() / config.wakingMinutes) * 100).roundToInt()
}

fun wrap(minutes: Int): Int = ((minutes % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY

fun forward(from: Int, to: Int): Int = wrap(to - from)

fun phaseAt(nowMinutes: Int, config: AnchorConfig = AnchorConfig.DEFAULT): DayState {
    val now = wrap(nowMinutes)
    val sinceWake = forward(config.wakeMinutes, now)
    val windOffset = forward(config.wakeMinutes, config.windStartMinutes)
    val waking = config.wakingMinutes

    val phase = when {
        sinceWake < windOffset -> Phase.DAY
        sinceWake < waking -> Phase.WIND_DOWN
        else -> Phase.NIGHT
    }

    return DayState(
        phase = phase,
        config = config,
        sinceWake = sinceWake,
        minutesLeftOfDay = if (phase == Phase.NIGHT) 0 else waking - sinceWake,
        minutesToBed = forward(now, config.bedMinutes),
        minutesToWake = forward(now, config.wakeMinutes),
    )
}
