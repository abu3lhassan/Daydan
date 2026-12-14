package com.abu3lhassan.daydan.prayer

import androidx.compose.material3.Icon
import com.abu3lhassan.daydan.ui.IconLabel
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.goldInk
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.Surface
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abu3lhassan.daydan.astro.CompassMath
import com.abu3lhassan.daydan.astro.Qibla
import com.abu3lhassan.daydan.settings.Places
import com.abu3lhassan.daydan.ui.DaydanCard
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.motion.rememberReducedMotion
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val KAABA_LAT = 21.4225
private const val KAABA_LON = 39.8262

/** Live compass reading: a smoothed true-north heading, a continuous dial angle and the sensor's own accuracy. */
private class CompassReading(val available: Boolean) {
    var heading by mutableStateOf<Float?>(null)
    /** The heading without wrapping at north, so the dial never spins the long way round. */
    var dial by mutableFloatStateOf(0f)
    var accuracy by mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
}

@Composable
private fun rememberCompass(lat: Double, lon: Double): CompassReading {
    val context = LocalContext.current
    val sm = remember { context.getSystemService(SensorManager::class.java) }
    val rotation = remember { sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val accel = remember { sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val magnet = remember { sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }
    val reading = remember { CompassReading(rotation != null || (accel != null && magnet != null)) }
    // magnetic north to true north for this place and year
    val declination = remember(lat, lon) { GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination }
    DisposableEffect(sm, declination) {
        if (sm == null || !reading.available) return@DisposableEffect onDispose {}
        val r = FloatArray(9); val remapped = FloatArray(9); val o = FloatArray(3)
        val gravity = FloatArray(3); val field = FloatArray(3); var haveG = false; var haveM = false
        fun heading(): Float {
            val (ax, ay) = when (displayRotation(context)) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(r, ax, ay, remapped)
            SensorManager.getOrientation(remapped, o)
            // phone held up like a camera: take the direction the back of the phone faces
            // shortcut: upright reading is portrait-only; landscape upright falls back to the top edge
            if (abs(o[1]) > Math.toRadians(50.0) && ax == SensorManager.AXIS_X) {
                SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
                SensorManager.getOrientation(remapped, o)
            }
            return CompassMath.norm(Math.toDegrees(o[0].toDouble()).toFloat() + declination)
        }
        fun push(h: Float) {
            val prev = reading.heading
            val next = if (prev == null) h else CompassMath.smooth(prev, h, 0.18f)
            reading.dial = if (prev == null) next else CompassMath.unwrap(reading.dial, next)
            reading.heading = next
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> { SensorManager.getRotationMatrixFromVector(r, e.values); push(heading()) }
                    Sensor.TYPE_ACCELEROMETER -> { e.values.copyInto(gravity); haveG = true }
                    Sensor.TYPE_MAGNETIC_FIELD -> { e.values.copyInto(field); haveM = true }
                }
                if (rotation == null && haveG && haveM && SensorManager.getRotationMatrix(r, null, gravity, field)) push(heading())
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {
                if (s?.type == Sensor.TYPE_MAGNETIC_FIELD || s?.type == Sensor.TYPE_ROTATION_VECTOR) reading.accuracy = a
            }
        }
        if (rotation != null) sm.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_GAME)
        else { sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME); sm.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_GAME) }
        // the magnetometer's accuracy is what the figure-8 calibration fixes; listen to it even with the fused sensor
        if (rotation != null && magnet != null) sm.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm.unregisterListener(listener) }
    }
    return reading
}

@Suppress("DEPRECATION")
private fun displayRotation(context: Context): Int =
    if (Build.VERSION.SDK_INT >= 30) context.display?.rotation ?: Surface.ROTATION_0
    else context.getSystemService(WindowManager::class.java)?.defaultDisplay?.rotation ?: Surface.ROTATION_0

@Composable
internal fun QiblaCard(arabic: Boolean, lat: Double, lon: Double) {
    val bearing = remember(lat, lon) { Qibla.bearing(lat, lon).toFloat() }
    val km = remember(lat, lon) { Places.distanceKm(lat, lon, KAABA_LAT, KAABA_LON) }
    val compass = rememberCompass(lat, lon)
    val heading = compass.heading
    val reduced = rememberReducedMotion()
    val view = LocalView.current
    val gold = goldInk()
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    var aligned by remember { mutableStateOf(false) }
    LaunchedEffect(bearing) {
        snapshotFlow { compass.heading }.collect { h -> aligned = h != null && CompassMath.aligned(h, bearing, aligned) }
    }
    val turn = heading?.let { CompassMath.delta(it, bearing) }
    val glow by animateFloatAsState(if (aligned) 1f else 0f, tween(if (reduced) 0 else 320), label = "glow")
    LaunchedEffect(aligned) {
        if (aligned) view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
    }
    val needsCalibration = heading != null && compass.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
    val measurer = rememberTextMeasurer()
    val cardinals = remember(arabic) {
        if (arabic) listOf("ش", "ق", "ج", "غ") else listOf("N", "E", "S", "W")
    }
    val labelStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    val kaabaBlack = Color(0xFF15120C)

    DaydanCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(DaydanText.t(arabic, "القبلة", "Qibla"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${bearing.roundToInt()}°", style = MaterialTheme.typography.titleMedium, color = gold, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(288.dp).semantics {
                contentDescription = DaydanText.t(arabic, "بوصلة القبلة", "Qibla compass")
            }) {
                val c = center
                val r = size.minDimension / 2 - 22.dp.toPx()
                fun at(deg: Float, radius: Float) = Math.toRadians(deg - 90.0).let { Offset(c.x + radius * cos(it).toFloat(), c.y + radius * sin(it).toFloat()) }
                if (glow > 0f) drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = 0.32f * glow), Color.Transparent), c, r * 1.15f), r * 1.15f, c)
                drawCircle(gold.copy(alpha = 0.05f + 0.05f * glow), r, c)
                drawCircle(gold.copy(alpha = 0.6f), r, c, style = Stroke(1.5.dp.toPx()))
                drawCircle(faint.copy(alpha = 0.22f), r * 0.64f, c, style = Stroke(1.dp.toPx()))
                val dial = -compass.dial
                rotate(dial, c) {
                    for (i in 0 until 72) {
                        val deg = i * 5f
                        val major = i % 18 == 0; val mid = i % 6 == 0
                        val len = (if (major) 14 else if (mid) 9 else 5).dp.toPx()
                        drawLine(if (major) gold else faint.copy(alpha = if (mid) 0.8f else 0.45f), at(deg, r - 2.dp.toPx()), at(deg, r - 2.dp.toPx() - len),
                            strokeWidth = (if (major) 2.5f else 1f).dp.toPx(), cap = StrokeCap.Round)
                    }
                    // the turn from north to the qibla, as a gold arc on the rim
                    val sweep = if (bearing > 180f) bearing - 360f else bearing
                    drawArc(gold.copy(alpha = 0.45f), -90f, sweep, false, Offset(c.x - r + 7.dp.toPx(), c.y - r + 7.dp.toPx()),
                        Size(2 * (r - 7.dp.toPx()), 2 * (r - 7.dp.toPx())), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    drawLine(gold, c, at(bearing, r - 30.dp.toPx()), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }
                // letters and the Kaaba stay upright while the dial turns under them
                cardinals.forEachIndexed { i, s ->
                    val layout = measurer.measure(s, labelStyle.copy(color = if (i == 0) gold else ink))
                    val p = at(i * 90f + dial, r - 30.dp.toPx())
                    drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
                }
                val k = at(bearing + dial, r - 30.dp.toPx())
                val side = 22.dp.toPx()
                drawRoundRect(kaabaBlack, Offset(k.x - side / 2, k.y - side / 2), Size(side, side), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                drawRect(gold, Offset(k.x - side / 2, k.y - side * 0.22f), Size(side, side * 0.16f))
                if (aligned) drawRoundRect(gold, Offset(k.x - side / 2 - 3.dp.toPx(), k.y - side / 2 - 3.dp.toPx()), Size(side + 6.dp.toPx(), side + 6.dp.toPx()),
                    androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                // where the phone points: a fixed mark above the dial
                val top = c.y - r - 4.dp.toPx()
                drawPath(Path().apply { moveTo(c.x, top + 14.dp.toPx()); lineTo(c.x - 8.dp.toPx(), top); lineTo(c.x + 8.dp.toPx(), top); close() }, if (aligned) gold else ink)
                drawCircle(gold, 4.dp.toPx(), c)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (turn != null) {
                    if (aligned) Icon(DaydanIcons.Check, null, Modifier.size(40.dp), tint = gold)
                    else Text("${abs(turn).roundToInt()}°", fontSize = 34.sp, fontWeight = FontWeight.Light, color = ink)
                    Text(
                        when {
                            aligned -> DaydanText.t(arabic, "القبلة", "Qibla")
                            turn > 0 -> DaydanText.t(arabic, "أدر يمينًا", "Turn right")
                            else -> DaydanText.t(arabic, "أدر يسارًا", "Turn left")
                        },
                        style = MaterialTheme.typography.labelLarge, color = if (aligned) gold else faint,
                    )
                }
            }
        }
        Text(
            when {
                !compass.available -> DaydanText.t(arabic, "جوالك ما فيه حسّاس بوصلة. القبلة ${bearing.roundToInt()}° من الشمال: وجّه رأس الجوال إلى الشمال ثم استدر بهذا القدر باتجاه عقارب الساعة.",
                    "Your phone has no compass sensor. The qibla is ${bearing.roundToInt()}° clockwise from north.")
                heading == null -> DaydanText.t(arabic, "جارٍ قراءة البوصلة…", "Reading the compass…")
                aligned -> DaydanText.t(arabic, "أنت متّجه إلى القبلة.", "You are facing the qibla.")
                else -> DaydanText.t(arabic, "أمسك الجوال مستويًا أمامك، واستدر حتى تصير الكعبة تحت العلامة.", "Hold the phone flat in front of you and turn until the Kaaba sits under the mark.")
            },
            style = MaterialTheme.typography.bodyMedium, color = if (aligned) gold else ink,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (needsCalibration) Text(
            DaydanText.t(arabic, "البوصلة تحتاج معايرة: حرّك الجوال في الهواء على شكل رقم ٨ عدة مرات، وابتعد عن المعادن والمغناطيس وغطاء الجوال المغناطيسي.",
                "The compass needs calibrating: move the phone in a figure 8 a few times, away from metal, magnets and magnetic cases."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            DaydanText.t(arabic, "${bearing.roundToInt()}° من الشمال الحقيقي · المسافة إلى الكعبة ${"%,d".format(km.roundToInt())} كم",
                "${bearing.roundToInt()}° from true north · ${"%,d".format(km.roundToInt())} km to the Kaaba"),
            style = MaterialTheme.typography.bodySmall, color = faint, modifier = Modifier.padding(top = 6.dp),
        )
    }
}
