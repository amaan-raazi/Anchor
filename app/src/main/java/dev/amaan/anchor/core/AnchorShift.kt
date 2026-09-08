package dev.amaan.anchor.core

/** Wake-time comparison helpers shared by the home screen and the recovery policy. */
object AnchorShift {

    const val GRACE_MINUTES = 30

    enum class WakeStatus { ON_TIME, LATE }

    fun wakeStatus(anchorMinutes: Int, loggedMinutes: Int): WakeStatus =
        if (signedDistance(anchorMinutes, loggedMinutes) > GRACE_MINUTES) WakeStatus.LATE
        else WakeStatus.ON_TIME

    /** Shortest signed clock distance from [current] to [target], negative when [target] is earlier. */
    fun signedDistance(current: Int, target: Int): Int {
        val forwardGap = forward(current, target)
        return if (forwardGap <= MINUTES_PER_DAY - forwardGap) forwardGap
        else forwardGap - MINUTES_PER_DAY
    }

    fun isHit(anchorMinutes: Int, loggedMinutes: Int): Boolean =
        signedDistance(anchorMinutes, loggedMinutes) <= GRACE_MINUTES
}
