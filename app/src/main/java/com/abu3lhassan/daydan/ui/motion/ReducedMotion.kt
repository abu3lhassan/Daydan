package com.abu3lhassan.daydan.ui.motion

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

/** True when the system "remove animations" setting is on (animator scale 0). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Today's sections enter 40 ms apart, once per cold start; never blocks input. */
object ColdStart { var staggered = false }

@Composable
fun Modifier.staggerIn(index: Int, enabled: Boolean, reduced: Boolean): Modifier {
    if (!enabled || reduced) return this
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, Motion.spec(MotionToken.Short, reduced, delayMs = index * Motion.STAGGER_MS)) }
    return this.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 24f }
}
