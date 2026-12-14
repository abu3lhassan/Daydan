package com.abu3lhassan.daydan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.ui.theme.DaydanPalette
import kotlin.math.cos
import kotlin.math.sin

/** Exponential ease-out: fast start, long settle. */
val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * Jewel colours from Ali's earlier app, carried into Daydan beside its gold: a violet and a teal that meet on a diagonal.
 * Gold stays for numerals and accents; the jewels colour surfaces only.
 */
object Jewel {
    val violet = Color(0xFFA78BFA)
    val lavender = Color(0xFFC4B5FD)
    val teal = Color(0xFF2DD4BF)

    /** Hero and dock wash: deep teal into deep violet (the earlier app's hero), softened by day. */
    fun wash(night: Boolean) = if (night) listOf(Color(0xFF0F3B3C).copy(alpha = 0.55f), Color(0xFF2A2352).copy(alpha = 0.55f))
        else listOf(Color(0xFFCFF3EE).copy(alpha = 0.70f), Color(0xFFE6DEFF).copy(alpha = 0.70f))

    /** The chosen item: violet into teal, clearly lit. */
    fun selected(night: Boolean) = if (night) listOf(violet.copy(alpha = 0.38f), teal.copy(alpha = 0.22f))
        else listOf(violet.copy(alpha = 0.30f), teal.copy(alpha = 0.20f))
}

/** True on the night scheme (the palette's background is dark). */
@Composable
fun isNight(): Boolean = MaterialTheme.colorScheme.background.luminanceApprox() < 0.3f

private fun Color.luminanceApprox() = 0.299f * red + 0.587f * green + 0.114f * blue

/** The gold that reads as text or an icon on the current scheme. */
@Composable
fun goldInk(): Color = if (isNight()) Color(DaydanPalette.gold) else Color(DaydanPalette.goldText)

/**
 * The ground every tab sits on: night ink (warm paper by day) under a maghrib glow and one faint horizon arc.
 * When [photo] is set, the user's own picture replaces the arc, under an ink veil that keeps text legible.
 */
@Composable
fun DaydanBackdrop(photo: androidx.compose.ui.graphics.ImageBitmap?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val night = isNight()
    val ground = if (night) listOf(Color(0xFF161C3A), Color(0xFF0C1022), Color(0xFF070912))
        else listOf(Color(0xFFFFF8EA), Color(0xFFF7F0E0), Color(0xFFF0E6D0))
    val gold = Color(DaydanPalette.gold)
    val ink = if (night) gold else Color(DaydanPalette.goldText)
    Box(modifier.background(Brush.verticalGradient(ground))) {
        if (photo != null) {
            androidx.compose.foundation.Image(photo, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.matchParentSize())
            // the veil: strong where text sits, lighter at the top so the picture still shows
            val veil = if (night) listOf(Color(0xFF0C1022).copy(alpha = 0.45f), Color(0xFF0C1022).copy(alpha = 0.80f), Color(0xFF070912).copy(alpha = 0.92f))
                else listOf(Color(0xFFFFF8EA).copy(alpha = 0.40f), Color(0xFFF7F0E0).copy(alpha = 0.82f), Color(0xFFF0E6D0).copy(alpha = 0.94f))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(veil)))
        } else Box(Modifier.matchParentSize().drawWithCache {
            val w = size.width
            val glow = Brush.radialGradient(listOf(gold.copy(alpha = if (night) 0.18f else 0.24f), Color.Transparent),
                center = Offset(w * 0.5f, -w * 0.2f), radius = w * 1.1f)
            // one faint echo of the hero's moon arc, far larger, as the sky's horizon
            val c = Offset(w * 0.5f, -w * 0.62f)
            val r = w * 1.02f
            onDrawBehind {
                drawRect(glow)
                drawArc(ink.copy(alpha = if (night) 0.10f else 0.14f), 24f, 132f, false, c - Offset(r, r),
                    androidx.compose.ui.geometry.Size(r * 2, r * 2), style = Stroke(1.dp.toPx()))
            }
        })
        content()
    }
}

/**
 * A layered glass surface: a translucent tint lit from the top, a thin rim that catches gold at its upper
 * edge, and a soft offset shadow. [emphasis] strengthens the rim for the one card that leads a screen.
 */
@Composable
fun Modifier.glass(shape: Shape, emphasis: Boolean = false): Modifier {
    val night = isNight()
    val gold = Color(DaydanPalette.gold)
    val fill = if (night) Brush.linearGradient(listOf(Color(0xFF2E2F5C).copy(alpha = 0.80f), Color(0xFF1A1C38).copy(alpha = 0.86f), Color(0xFF16233A).copy(alpha = 0.86f)))
        else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.94f), Color(0xFFFFFDF7).copy(alpha = 0.82f)))
    val rim = if (night) Brush.verticalGradient(listOf(gold.copy(alpha = if (emphasis) 0.75f else 0.32f), Color.White.copy(alpha = 0.05f), gold.copy(alpha = if (emphasis) 0.22f else 0.06f)))
        else Brush.verticalGradient(listOf(gold.copy(alpha = if (emphasis) 0.95f else 0.55f), Color(DaydanPalette.goldText).copy(alpha = 0.06f), gold.copy(alpha = if (emphasis) 0.35f else 0.12f)))
    val shadow = if (night) Color.Black.copy(alpha = 0.55f) else Color(DaydanPalette.goldText).copy(alpha = 0.22f)
    return this
        .shadow(if (emphasis) 22.dp else 10.dp, shape, clip = false, ambientColor = shadow, spotColor = shadow)
        .background(fill, shape)
        .border(if (emphasis) 1.2.dp else 1.dp, rim, shape)
}

/** Presses sink slightly and spring back; nothing moves when animations are off. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource, reduced: Boolean): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !reduced) 0.97f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** A single sweep of light across the element, once, when it first appears. */
@Composable
fun Modifier.goldSheen(play: Boolean, reduced: Boolean): Modifier {
    val p = remember { Animatable(if (play && !reduced) 0f else 1f) }
    LaunchedEffect(Unit) { if (p.value < 1f) { kotlinx.coroutines.delay(260); p.animateTo(1f, tween(1400, easing = EaseOutExpo)) } }
    val gold = Color(DaydanPalette.gold)
    return drawWithContent {
        drawContent()
        val v = p.value
        if (v in 0.001f..0.999f) {
            val w = size.width
            val x = -w * 0.6f + v * w * 2.2f
            drawRect(Brush.linearGradient(listOf(Color.Transparent, gold.copy(alpha = 0.22f), Color.Transparent),
                start = Offset(x - w * 0.25f, 0f), end = Offset(x + w * 0.25f, size.height)))
        }
    }
}

/** Soft radial gold light behind a focal element. */
fun Modifier.goldGlow(alpha: Float): Modifier = drawBehind {
    drawCircle(Brush.radialGradient(listOf(Color(DaydanPalette.gold).copy(alpha = alpha), Color.Transparent),
        center = center, radius = size.minDimension * 0.9f), radius = size.minDimension * 0.9f)
}

/** Daydan's own line icons: one 1.8 stroke on a 24 grid, so every icon has the same weight. */
object DaydanIcons {
    private fun icon(name: String, mirror: Boolean = false, block: PathBuilder.() -> Unit) = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f, autoMirror = mirror,
    ).path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block).build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy); arcToRelative(r, r, 0f, true, true, 2 * r, 0f); arcToRelative(r, r, 0f, true, true, -2 * r, 0f); close()
    }

    /** A crescent over a horizon line: the day, counted the Hijri way. */
    val Today = icon("today") {
        moveTo(15.5f, 4.5f)
        arcTo(7f, 7f, 0f, true, false, 19.5f, 13.5f)
        arcTo(5.5f, 5.5f, 0f, false, true, 15.5f, 4.5f); close()
        moveTo(3f, 20.5f); lineTo(21f, 20.5f)
    }
    /** A prayer niche: an arch inside an arch. */
    val Prayer = icon("prayer") {
        moveTo(4.5f, 21f); lineTo(4.5f, 11f); arcTo(7.5f, 7.5f, 0f, false, true, 19.5f, 11f); lineTo(19.5f, 21f)
        moveTo(9f, 21f); lineTo(9f, 14.5f); arcTo(3f, 3f, 0f, false, true, 15f, 14.5f); lineTo(15f, 21f)
        moveTo(3f, 21f); lineTo(21f, 21f)
    }
    val Calendar = icon("calendar") {
        moveTo(6f, 5f); lineTo(18f, 5f); arcToRelative(2.5f, 2.5f, 0f, false, true, 2.5f, 2.5f); lineTo(20.5f, 18f)
        arcToRelative(2.5f, 2.5f, 0f, false, true, -2.5f, 2.5f); lineTo(6f, 20.5f); arcToRelative(2.5f, 2.5f, 0f, false, true, -2.5f, -2.5f)
        lineTo(3.5f, 7.5f); arcToRelative(2.5f, 2.5f, 0f, false, true, 2.5f, -2.5f); close()
        moveTo(3.5f, 9.5f); lineTo(20.5f, 9.5f)
        moveTo(8f, 3f); lineTo(8f, 6.5f); moveTo(16f, 3f); lineTo(16f, 6.5f)
        moveTo(8f, 13.5f); lineTo(8.01f, 13.5f); moveTo(12f, 13.5f); lineTo(12.01f, 13.5f); moveTo(16f, 13.5f); lineTo(16.01f, 13.5f)
        moveTo(8f, 17f); lineTo(8.01f, 17f); moveTo(12f, 17f); lineTo(12.01f, 17f)
    }
    val Countdown = icon("countdown") {
        moveTo(6.5f, 3f); lineTo(17.5f, 3f); moveTo(6.5f, 21f); lineTo(17.5f, 21f)
        moveTo(8f, 3f); curveTo(8f, 8f, 12f, 9.5f, 12f, 12f); curveTo(12f, 14.5f, 8f, 16f, 8f, 21f)
        moveTo(16f, 3f); curveTo(16f, 8f, 12f, 9.5f, 12f, 12f); curveTo(12f, 14.5f, 16f, 16f, 16f, 21f)
        moveTo(10f, 18.5f); lineTo(14f, 18.5f)
    }
    val Notes = icon("notes") {
        moveTo(7f, 3.5f); lineTo(14f, 3.5f); lineTo(19f, 8.5f); lineTo(19f, 18.5f); arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
        lineTo(7f, 20.5f); arcToRelative(2f, 2f, 0f, false, true, -2f, -2f); lineTo(5f, 5.5f); arcToRelative(2f, 2f, 0f, false, true, 2f, -2f); close()
        moveTo(14f, 3.5f); lineTo(14f, 8.5f); lineTo(19f, 8.5f)
        moveTo(8.5f, 12.5f); lineTo(15.5f, 12.5f); moveTo(8.5f, 16f); lineTo(13f, 16f)
    }
    val Places = icon("places") {
        moveTo(12f, 21f); curveTo(12f, 21f, 5f, 14.8f, 5f, 9.6f); arcTo(7f, 7f, 0f, false, true, 19f, 9.6f); curveTo(19f, 14.8f, 12f, 21f, 12f, 21f); close()
        circle(12f, 9.6f, 2.4f)
    }
    val Add = icon("add") { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }
    val Settings = icon("settings") {
        moveTo(4f, 7f); lineTo(7f, 7f); moveTo(11f, 7f); lineTo(20f, 7f); circle(9f, 7f, 2f)
        moveTo(4f, 12f); lineTo(13f, 12f); moveTo(17f, 12f); lineTo(20f, 12f); circle(15f, 12f, 2f)
        moveTo(4f, 17f); lineTo(5f, 17f); moveTo(9f, 17f); lineTo(20f, 17f); circle(7f, 17f, 2f)
    }
    /** Three lines, the middle one shorter. */
    val Menu = icon("menu") { moveTo(4f, 6.5f); lineTo(20f, 6.5f); moveTo(4f, 12f); lineTo(14f, 12f); moveTo(4f, 17.5f); lineTo(20f, 17.5f) }
    /** Points back: right in Arabic, left in English. */
    val Back = icon("back", mirror = true) { moveTo(19f, 12f); lineTo(5f, 12f); moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f) }
    val Heart = icon("heart") {
        moveTo(12f, 20f); curveTo(12f, 20f, 3.5f, 14.8f, 3.5f, 9f); curveTo(3.5f, 6.3f, 5.6f, 4.5f, 8f, 4.5f)
        curveTo(9.8f, 4.5f, 11.2f, 5.5f, 12f, 7f); curveTo(12.8f, 5.5f, 14.2f, 4.5f, 16f, 4.5f)
        curveTo(18.4f, 4.5f, 20.5f, 6.3f, 20.5f, 9f); curveTo(20.5f, 14.8f, 12f, 20f, 12f, 20f); close()
    }
    val Pin = icon("pin") {
        moveTo(8.5f, 3.5f); lineTo(15.5f, 3.5f)
        moveTo(10f, 3.5f); lineTo(10f, 9f); lineTo(6.5f, 13.5f); lineTo(17.5f, 13.5f); lineTo(14f, 9f); lineTo(14f, 3.5f)
        moveTo(12f, 13.5f); lineTo(12f, 20.5f)
    }
    val Star = icon("star") {
        moveTo(12f, 3.5f); lineTo(14.6f, 8.9f); lineTo(20.5f, 9.7f); lineTo(16.2f, 13.8f); lineTo(17.3f, 19.7f)
        lineTo(12f, 16.9f); lineTo(6.7f, 19.7f); lineTo(7.8f, 13.8f); lineTo(3.5f, 9.7f); lineTo(9.4f, 8.9f); close()
    }
    /** The same star, filled: a starred item. */
    val StarFilled: ImageVector = ImageVector.Builder(name = "starFilled", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .path(fill = SolidColor(Color.Black), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineJoin = StrokeJoin.Round) {
            moveTo(12f, 3.5f); lineTo(14.6f, 8.9f); lineTo(20.5f, 9.7f); lineTo(16.2f, 13.8f); lineTo(17.3f, 19.7f)
            lineTo(12f, 16.9f); lineTo(6.7f, 19.7f); lineTo(7.8f, 13.8f); lineTo(3.5f, 9.7f); lineTo(9.4f, 8.9f); close()
        }.build()
    /** An empty box, and the box ticked: checklist items. */
    val Box = icon("box") {
        moveTo(6f, 4.5f); lineTo(18f, 4.5f); arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, 1.5f); lineTo(19.5f, 18f)
        arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, 1.5f); lineTo(6f, 19.5f); arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, -1.5f)
        lineTo(4.5f, 6f); arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, -1.5f); close()
    }
    val BoxChecked = icon("boxChecked") {
        moveTo(6f, 4.5f); lineTo(18f, 4.5f); arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, 1.5f); lineTo(19.5f, 18f)
        arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, 1.5f); lineTo(6f, 19.5f); arcToRelative(1.5f, 1.5f, 0f, false, true, -1.5f, -1.5f)
        lineTo(4.5f, 6f); arcToRelative(1.5f, 1.5f, 0f, false, true, 1.5f, -1.5f); close()
        moveTo(8f, 12.5f); lineTo(11f, 15.5f); lineTo(16.5f, 9f)
    }
    val Tag = icon("tag") {
        moveTo(3.5f, 11.5f); lineTo(3.5f, 5.5f); arcToRelative(2f, 2f, 0f, false, true, 2f, -2f); lineTo(11.5f, 3.5f)
        lineTo(20.5f, 12.5f); lineTo(12.5f, 20.5f); close()
        circle(8f, 8f, 1.3f)
    }
    /** An admission ticket: a card with a notch on each side. */
    val Ticket = icon("ticket") {
        moveTo(3.5f, 7f); lineTo(20.5f, 7f); lineTo(20.5f, 10f); arcToRelative(2f, 2f, 0f, false, false, 0f, 4f); lineTo(20.5f, 17f)
        lineTo(3.5f, 17f); lineTo(3.5f, 14f); arcToRelative(2f, 2f, 0f, false, false, 0f, -4f); close()
        moveTo(14.5f, 7f); lineTo(14.5f, 8.5f); moveTo(14.5f, 11.25f); lineTo(14.5f, 12.75f); moveTo(14.5f, 15.5f); lineTo(14.5f, 17f)
    }
    val Clock = icon("clock") { circle(12f, 12.5f, 8f); moveTo(12f, 8.5f); lineTo(12f, 12.5f); lineTo(15f, 14.5f) }
    /** An open door: doors-open time. */
    val Door = icon("door") {
        moveTo(3.5f, 20.5f); lineTo(20.5f, 20.5f)
        moveTo(6f, 20.5f); lineTo(6f, 3.5f); lineTo(18f, 3.5f); lineTo(18f, 20.5f)
        moveTo(6f, 3.5f); lineTo(13f, 6f); lineTo(13f, 20.5f)
        moveTo(10.5f, 12.5f); lineTo(10.51f, 12.5f)
    }
    val Chart = icon("chart") {
        moveTo(3.5f, 20.5f); lineTo(20.5f, 20.5f)
        moveTo(7f, 20.5f); lineTo(7f, 13f); moveTo(12f, 20.5f); lineTo(12f, 7f); moveTo(17f, 20.5f); lineTo(17f, 10.5f)
    }
    val Warning = icon("warning") {
        moveTo(12f, 3.5f); lineTo(21f, 19.5f); lineTo(3f, 19.5f); close()
        moveTo(12f, 9.5f); lineTo(12f, 13.5f); moveTo(12f, 16.5f); lineTo(12.01f, 16.5f)
    }
    val Check = icon("check") { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) }
    val Close = icon("close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val Pen = icon("pen") {
        moveTo(4f, 20f); lineTo(4.8f, 16f); lineTo(15.5f, 5.3f); arcToRelative(2f, 2f, 0f, false, true, 2.8f, 0f); lineTo(18.7f, 5.7f)
        arcToRelative(2f, 2f, 0f, false, true, 0f, 2.8f); lineTo(8f, 19.2f); close()
        moveTo(13.5f, 7.3f); lineTo(16.7f, 10.5f)
    }
    val Checklist = icon("checklist") {
        moveTo(3.5f, 6.5f); lineTo(5f, 8f); lineTo(7.5f, 5f); moveTo(10.5f, 6.5f); lineTo(20.5f, 6.5f)
        moveTo(3.5f, 14f); lineTo(5f, 15.5f); lineTo(7.5f, 12.5f); moveTo(10.5f, 14f); lineTo(20.5f, 14f)
        moveTo(10.5f, 19.5f); lineTo(17f, 19.5f)
    }
}

/** A drawn icon tinted gold, then the text: replaces emoji in labels so every icon has the same stroke. */
@Composable
fun IconLabel(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    color: Color = androidx.compose.ui.graphics.Color.Unspecified,
    style: androidx.compose.ui.text.TextStyle = androidx.compose.material3.LocalTextStyle.current,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    iconSize: androidx.compose.ui.unit.Dp = 18.dp,
    tint: Color = goldInk(),
) {
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = tint, modifier = androidx.compose.ui.Modifier.size(iconSize))
        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(8.dp))
        androidx.compose.material3.Text(text, color = color, style = style, fontWeight = fontWeight, maxLines = maxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/**
 * The month as a dial: thirty ticks on an arc over today's numeral, day 1 on the reading side, today lit in gold.
 * Draw behind a box whose centre holds the numeral.
 */
@Composable
fun Modifier.moonDial(day: Int): Modifier {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val gold = Color(DaydanPalette.gold)
    val ink = goldInk()
    val night = isNight()
    return drawBehind {
        val c = Offset(size.width / 2, size.height * 0.62f)
        val r = minOf(size.width * 0.40f, size.height * 0.56f)
        val start = 200f; val sweep = 140f
        fun at(deg: Float, rr: Float) = Offset(c.x + rr * cos(Math.toRadians(deg.toDouble())).toFloat(), c.y + rr * sin(Math.toRadians(deg.toDouble())).toFloat())
        fun angle(d: Int) = if (rtl) start + sweep - sweep * (d - 1) / 29f else start + sweep * (d - 1) / 29f
        val hair = 1.dp.toPx()
        drawArc(ink.copy(alpha = if (night) 0.28f else 0.32f), start, sweep, false, c - Offset(r, r),
            androidx.compose.ui.geometry.Size(r * 2, r * 2), style = Stroke(hair))
        for (d in 1..30) {
            val a = angle(d)
            val major = d == 1 || d % 5 == 0
            drawLine(ink.copy(alpha = if (d <= day) 0.70f else if (major) 0.42f else 0.22f),
                at(a, r), at(a, r - (if (major) 9.dp else 5.dp).toPx()), hair, StrokeCap.Round)
        }
        val pt = at(angle(day.coerceIn(1, 30)), r)
        drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = 0.6f), Color.Transparent), center = pt, radius = 18.dp.toPx()), 18.dp.toPx(), pt)
        drawCircle(gold, 4.dp.toPx(), pt)
    }
}
