package com.abu3lhassan.daydan.ui.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/** Daydan's motion tokens. Screens use these only; no screen sets its own durations. */
enum class MotionToken(val durationMs: Int) { Micro(100), Short(200), Exit(150), Medium(300), Long(450) }

object Motion {
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Staggered entry of Today's sections, once per cold start. */
    const val STAGGER_MS = 40

    /** Upper bound for any motion in the app. */
    const val MAX_MS = 500

    fun easing(token: MotionToken): Easing = when (token) {
        MotionToken.Micro -> Standard
        MotionToken.Exit -> EmphasizedAccelerate
        else -> EmphasizedDecelerate
    }

    /** [reduced] = the system "remove animations" setting: everything jumps to its end state. */
    fun <T> spec(token: MotionToken, reduced: Boolean, delayMs: Int = 0): FiniteAnimationSpec<T> =
        if (reduced) snap() else tween(token.durationMs, delayMs, easing(token))

    fun <T> springSpec(reduced: Boolean): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
}

