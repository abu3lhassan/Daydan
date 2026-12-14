package com.abu3lhassan.daydan.notes

import androidx.compose.material3.Icon
import com.abu3lhassan.daydan.ui.IconLabel
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.goldInk
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.ui.DaydanText

private fun DrawScope.drawStroke(s: InkStroke, scale: Float, colorOverride: Color? = null) {
    val p = s.points
    val color = colorOverride ?: Color(s.color)
    val w = (s.width * scale).coerceAtLeast(1f)
    if (p.size < 4) { drawCircle(color, w / 2, Offset(p[0] * scale, p[1] * scale)); return }
    val path = Path().apply {
        moveTo(p[0] * scale, p[1] * scale)
        var i = 2
        while (i + 1 < p.size) {
            // smooth with midpoints so a slow finger still draws a soft line
            val mx = (p[i - 2] + p[i]) / 2 * scale; val my = (p[i - 1] + p[i + 1]) / 2 * scale
            quadraticTo(p[i - 2] * scale, p[i - 1] * scale, mx, my)
            i += 2
        }
        lineTo(p[p.size - 2] * scale, p[p.size - 1] * scale)
    }
    drawPath(path, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A read-only drawing, scaled to the width it gets. */
@Composable
fun InkView(strokes: List<InkStroke>, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().aspectRatio(1f / Ink.ASPECT)) {
        strokes.forEach { drawStroke(it, size.width, if (it.color == INK_THEME) ink else null) }
    }
}

/** Stored colour meaning "the theme's text colour", so a black-ink note stays readable in dark mode. */
const val INK_THEME = 0

@Composable
fun InkPad(arabic: Boolean, strokes: List<InkStroke>, onChange: (List<InkStroke>) -> Unit) {
    val gold = goldInk()
    val palette = listOf(INK_THEME, gold.toArgb(), 0xFFD48A94.toInt(), 0xFF86A8D4.toInt(), 0xFF86B396.toInt())
    var color by remember { mutableStateOf(INK_THEME) }
    var thick by remember { mutableStateOf(false) }
    var eraser by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf<List<Float>>(emptyList()) }
    val ink = MaterialTheme.colorScheme.onSurface
    val current = rememberUpdated(strokes)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f / Ink.ASPECT)
                .border(1.dp, gold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .semantics { contentDescription = DaydanText.t(arabic, "مساحة الرسم", "Drawing area") }
                .pointerInput(eraser, color, thick) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val w = size.width.toFloat()
                        val pts = mutableListOf(down.position.x / w, down.position.y / w)
                        live = pts.toList()
                        while (true) {
                            val event = awaitPointerEvent()
                            val c = event.changes.firstOrNull { it.id == down.id } ?: break
                            c.consume()
                            if (!c.pressed) break
                            pts += c.position.x / w; pts += c.position.y / w
                            if (!eraser) live = pts.toList()
                        }
                        live = emptyList()
                        if (eraser) {
                            // remove every stroke the finger passed near
                            val r = 0.03f
                            val keep = current.value.filterNot { s ->
                                (0 until pts.size / 2).any { i ->
                                    (0 until s.points.size / 2).any { j ->
                                        val dx = s.points[2 * j] - pts[2 * i]; val dy = s.points[2 * j + 1] - pts[2 * i + 1]
                                        dx * dx + dy * dy < r * r
                                    }
                                }
                            }
                            if (keep.size != current.value.size) onChange(keep)
                        } else {
                            onChange(current.value + InkStroke(color, if (thick) 0.018f else 0.008f, pts.toFloatArray()))
                        }
                    }
                }
        ) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(1f / Ink.ASPECT)) {
                strokes.forEach { drawStroke(it, size.width, if (it.color == INK_THEME) ink else null) }
                if (live.size >= 2) drawStroke(InkStroke(color, if (thick) 0.018f else 0.008f, live.toFloatArray()), size.width, if (color == INK_THEME) ink else null)
            }
            if (strokes.isEmpty() && live.isEmpty()) Text(DaydanText.t(arabic, "اكتب أو ارسم بإصبعك", "Write or draw with your finger"),
                Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            palette.forEach { c ->
                val sel = !eraser && color == c
                Box(
                    Modifier.size(32.dp).background(if (c == INK_THEME) ink else Color(c), CircleShape)
                        .border(if (sel) 3.dp else 1.dp, if (sel) gold else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable(role = Role.RadioButton) { color = c; eraser = false }
                        .semantics { contentDescription = DaydanText.t(arabic, "لون القلم", "Pen colour") }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(onClick = { thick = !thick; eraser = false }, Modifier.heightIn(min = 48.dp)) {
                Text(DaydanText.t(arabic, if (thick) "خط عريض" else "خط رفيع", if (thick) "Thick" else "Thin"))
            }
            TextButton(onClick = { eraser = !eraser }, Modifier.heightIn(min = 48.dp)) {
                Text(DaydanText.t(arabic, "ممحاة", "Eraser"), color = if (eraser) gold else MaterialTheme.colorScheme.primary)
            }
            TextButton(onClick = { if (strokes.isNotEmpty()) onChange(strokes.dropLast(1)) }, Modifier.heightIn(min = 48.dp), enabled = strokes.isNotEmpty()) {
                Text(DaydanText.t(arabic, "تراجع", "Undo"))
            }
            TextButton(onClick = { onChange(emptyList()) }, Modifier.heightIn(min = 48.dp), enabled = strokes.isNotEmpty()) {
                Text(DaydanText.t(arabic, "امسح الرسم", "Clear"))
            }
        }
    }
}

@Composable
private fun <T> rememberUpdated(value: T) = remember { mutableStateOf(value) }.apply { this.value = value }

/** Checklist preview for cards: first lines, ticked ones struck through. */
@Composable
fun ChecklistPreview(items: List<CheckItem>, max: Int = 5) {
    Column {
        items.take(max).forEach { it ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (it.done) DaydanIcons.BoxChecked else DaydanIcons.Box, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(it.text, Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (it.done) TextDecoration.LineThrough else null,
                    color = if (it.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            }
        }
        if (items.size > max) Text("…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
