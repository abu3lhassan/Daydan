package com.abu3lhassan.daydan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.ui.theme.DaydanPalette

val CardShape = RoundedCornerShape(24.dp)
val ChipShape = RoundedCornerShape(12.dp)

/** Gold hairline, decorative only. */
@Composable
fun goldHairline() = BorderStroke(1.dp, Color(DaydanPalette.gold).copy(alpha = 0.55f))

/**
 * Daydan's one container: a glass surface. [hairline] marks the card that leads its screen (stronger gold rim).
 * Tappable cards sink a little under the finger.
 */
@Composable
fun DaydanCard(modifier: Modifier = Modifier, hairline: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val reduced = com.abu3lhassan.daydan.ui.motion.rememberReducedMotion()
    Column(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.pressScale(interaction, reduced) else Modifier)
            .glass(CardShape, emphasis = hairline)
            .clip(CardShape)
            .then(if (onClick != null) Modifier.clickable(interaction, ripple(color = goldInk()), onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        content = content,
    )
}

/** The title at the top of a tab: the same size, weight and place as the Today screen's weekday. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically),
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = 6.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
}

/** One calm line for an empty list. */
@Composable
fun EmptyLine(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(width = 36.dp, height = 2.dp).background(Color(DaydanPalette.gold), RoundedCornerShape(1.dp)))
        Spacer(Modifier.heightIn(min = 12.dp))
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Segments inside a tab (Month · Tasks · Reminders; Places · Invitations · Statistics). */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val gold = Color(DaydanPalette.gold)
    Row(
        modifier.fillMaxWidth().selectableGroup()
            .glass(RoundedCornerShape(18.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { (value, label) ->
            val isSel = value == selected
            val shape = RoundedCornerShape(15.dp)
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(shape)
                    .background(if (isSel) Brush.verticalGradient(listOf(gold.copy(alpha = 0.30f), gold.copy(alpha = 0.16f))) else SolidColor(Color.Transparent))
                    .selectable(selected = isSel, role = Role.Tab, onClick = { onSelect(value) })
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                    color = if (isSel) goldInk() else colors.onSurfaceVariant, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

/** Small colour set for notes and countdowns; keys are stored, colours follow the theme. */
@Composable
fun swatch(key: String): Color {
    val dark = MaterialTheme.colorScheme.background.red < 0.3f
    return when (key) {
        "gold" -> if (dark) Color(0xFF4A3F26) else Color(0xFFF3E6C4)
        "rose" -> if (dark) Color(0xFF4A2E33) else Color(0xFFF4DEDF)
        "sage" -> if (dark) Color(0xFF2E4036) else Color(0xFFDCE8DF)
        "sky" -> if (dark) Color(0xFF26384A) else Color(0xFFDCE6F2)
        "lavender" -> if (dark) Color(0xFF382F4A) else Color(0xFFE6E0F2)
        else -> MaterialTheme.colorScheme.surface
    }
}

/** The hue behind a colour key, or null for the plain card. */
private fun swatchHue(key: String): Color? = when (key) {
    "gold" -> Color(DaydanPalette.gold)
    "rose" -> Color(0xFFD48A94)
    "sage" -> Color(0xFF86B396)
    "sky" -> Color(0xFF86A8D4)
    "lavender" -> Color(0xFFA996D6)
    else -> null
}

/** A glass card washed with its colour from the leading edge, so colours stay jewel-like instead of flat. */
@Composable
fun Modifier.swatchGlass(key: String, shape: androidx.compose.ui.graphics.Shape = CardShape): Modifier {
    val hue = swatchHue(key)
    val night = isNight()
    val base = glass(shape)
    return if (hue == null) base else base.background(
        Brush.linearGradient(listOf(hue.copy(alpha = if (night) 0.30f else 0.34f), hue.copy(alpha = if (night) 0.06f else 0.08f))), shape)
}

private val swatchNames = mapOf("paper" to ("بلا لون" to "No colour"), "gold" to ("ذهبي" to "Gold"), "rose" to ("وردي" to "Rose"),
    "sage" to ("أخضر" to "Green"), "sky" to ("أزرق" to "Blue"), "lavender" to ("بنفسجي" to "Lavender"))

/** Spoken name of a colour, in the layout direction's language. */
@Composable
private fun swatchName(key: String): String {
    val n = swatchNames[key] ?: return key
    return if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) n.first else n.second
}

@Composable
fun SwatchPicker(keys: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
        keys.forEach { key ->
            val isSel = key == selected
            val name = swatchName(key)
            Surface(
                modifier = Modifier.size(48.dp).selectable(selected = isSel, role = Role.RadioButton) { onSelect(key) }
                    .semantics { contentDescription = name },
                shape = RoundedCornerShape(20.dp), color = swatch(key),
                border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
            ) {}
        }
    }
}

@Composable
fun RowScope.Grow() = Spacer(Modifier.weight(1f))

@Composable
fun HSpace(w: Int) = Spacer(Modifier.width(w.dp))

/**
 * Children in rows that wrap to the next line, [horizontalArrangement] gap between them.
 * Our own small layout: the app compiles against Compose 1.7 but ships 1.9, where FlowRow's 1.7 signature is gone.
 */
@Composable
fun WrapRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: androidx.compose.foundation.layout.Arrangement.Horizontal = androidx.compose.foundation.layout.Arrangement.Start,
    content: @Composable () -> Unit,
) {
    val gap = horizontalArrangement.spacing
    androidx.compose.ui.layout.Layout(content, modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val rows = mutableListOf<MutableList<androidx.compose.ui.layout.Placeable>>(mutableListOf())
        var x = 0
        placeables.forEach { p ->
            if (rows.last().isNotEmpty() && x + gapPx + p.width > constraints.maxWidth) { rows += mutableListOf<androidx.compose.ui.layout.Placeable>(); x = 0 }
            x += (if (rows.last().isEmpty()) 0 else gapPx) + p.width
            rows.last() += p
        }
        val heights = rows.map { r -> r.maxOfOrNull { it.height } ?: 0 }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else rows.maxOf { r -> r.sumOf { it.width } + gapPx * (r.size - 1).coerceAtLeast(0) }
        val height = heights.sum() + gapPx / 2 * (rows.size - 1).coerceAtLeast(0)
        layout(width.coerceAtLeast(constraints.minWidth), height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var y = 0
            rows.forEachIndexed { i, r ->
                var cx = 0
                r.forEach { p -> p.placeRelative(cx, y + (heights[i] - p.height) / 2); cx += p.width + gapPx }
                y += heights[i] + gapPx / 2
            }
        }
    }
}

/** The ground editor sheets sit on: the backdrop's top tone, so a sheet reads as part of the page. */
@Composable
fun sheetGround(): Color = Color(if (isNight()) DaydanPalette.sheetDark else DaydanPalette.sheetLight)

/** A short gold bar at the top of a sheet, in place of the stock grey handle. */
@Composable
fun GoldHandle() {
    Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 40.dp, height = 4.dp)
        .background(Color(DaydanPalette.gold).copy(alpha = 0.75f), RoundedCornerShape(2.dp)))
}
