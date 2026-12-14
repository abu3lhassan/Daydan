package com.abu3lhassan.daydan.astro

/** Angle helpers for the qibla compass, all in degrees clockwise from north. Pure. */
object CompassMath {
    /** Within this many degrees of the qibla the phone counts as facing it. */
    const val ALIGNED_DEGREES = 3f

    /** Signed shortest turn from [from] to [to], in (-180, 180]: positive turns clockwise (to the right). */
    fun delta(from: Float, to: Float): Float {
        var d = (to - from) % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    fun norm(a: Float): Float = ((a % 360f) + 360f) % 360f

    /** Moves [prev] a fraction [alpha] of the shortest way towards [next], so readings across north never spin the dial. */
    fun smooth(prev: Float, next: Float, alpha: Float): Float = norm(prev + delta(prev, next) * alpha)

    /** Continuous value for animation: [prevShown] may run past 360 or below 0; the result is the nearest equivalent of [next]. */
    fun unwrap(prevShown: Float, next: Float): Float = prevShown + delta(norm(prevShown), next)

    /** Once facing the qibla, it takes this much drift to count as turned away again. */
    const val RELEASE_DEGREES = 6f

    fun aligned(heading: Float, bearing: Float, wasAligned: Boolean = false): Boolean =
        kotlin.math.abs(delta(heading, bearing)) <= if (wasAligned) RELEASE_DEGREES else ALIGNED_DEGREES
}
