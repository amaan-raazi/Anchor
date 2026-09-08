package dev.amaan.anchor.core

const val MINUTES_PER_DAY = 1440

/** The wake anchor and the sleep target. Bedtime is derived; nothing else is configurable. */
data class AnchorConfig(
    val wakeMinutes: Int = 10 * 60,
    val sleepMinutes: Int = 8 * 60,
) {
    val bedMinutes: Int get() = wrap(wakeMinutes - sleepMinutes)
    val wakingMinutes: Int get() = forward(wakeMinutes, bedMinutes)

    companion object {
        val DEFAULT = AnchorConfig()
    }
}

fun wrap(minutes: Int): Int = ((minutes % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY

fun forward(from: Int, to: Int): Int = wrap(to - from)
