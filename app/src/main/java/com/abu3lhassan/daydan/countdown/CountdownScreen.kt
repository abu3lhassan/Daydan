package com.abu3lhassan.daydan.countdown

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import com.abu3lhassan.daydan.ui.IconLabel
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.goldInk
import com.abu3lhassan.daydan.ui.swatchGlass
import androidx.compose.ui.draw.clip
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.countdown.widget.CountdownWidget
import com.abu3lhassan.daydan.shell.DaydanState
import com.abu3lhassan.daydan.ui.CardShape
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.EmptyLine
import com.abu3lhassan.daydan.ui.SectionTitle
import com.abu3lhassan.daydan.ui.motion.Motion
import com.abu3lhassan.daydan.ui.motion.MotionToken
import com.abu3lhassan.daydan.ui.motion.rememberReducedMotion
import com.abu3lhassan.daydan.ui.swatch

/** Days left, one digit at a time rolling up as the number falls. */
@Composable
fun RollingNumber(value: Long, arabic: Boolean, reduced: Boolean) {
    if (value == 0L) { Text(DaydanText.t(arabic, "اليوم", "Today"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); return }
    Row {
        value.toString().forEachIndexed { i, ch ->
            AnimatedContent(ch, transitionSpec = {
                (slideInVertically(Motion.spec(MotionToken.Short, reduced)) { -it } + fadeIn(Motion.spec(MotionToken.Short, reduced)))
                    .togetherWith(slideOutVertically(Motion.spec(MotionToken.Exit, reduced)) { it } + fadeOut(Motion.spec(MotionToken.Exit, reduced)))
            }, label = "digit$i") { c ->
                Text("$c", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun pinWidget(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    if (manager.isRequestPinAppWidgetSupported) manager.requestPinAppWidget(ComponentName(context, CountdownWidget::class.java), null, null)
}

@Composable
fun CountdownScreen(arabic: Boolean, state: DaydanState, listState: LazyListState, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val reduced = rememberReducedMotion()
    val engine = state.engine
    val list = CountdownMath.upcoming(state.data.countdowns, state.starredCountdowns(arabic), state.today, state.effective, engine)
    val passed = state.data.countdowns.filter { c -> list.none { it.id == c.id } }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (list.isEmpty() && passed.isEmpty()) item { EmptyLine(DaydanText.t(arabic, "لا عدّ تنازلي بعد. اضغط + لإضافة يوم تنتظره.", "No countdowns yet. Tap + to add a day you are waiting for.")) }
        items(list, key = { it.id }) { c ->
            val row = state.data.countdowns.firstOrNull { it.id == c.id }
            Row(
                Modifier.fillMaxWidth().animateItem().swatchGlass(row?.colorKey ?: "gold").clip(CardShape)
                    .clickable { if (row != null) onOpen(row.id) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text((c.emoji?.let { "$it " } ?: "") + c.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val h = engine.resolve(c.date)
                    Text("${DaydanText.weekday(c.date, arabic)} ${DaydanText.gregorian(c.date, arabic)} · ${DaydanText.hijriDayMonth(h.day, h.month, arabic)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    CountdownMath.weeks(c.daysLeft)?.let { (w, d) ->
                        Text(DaydanText.t(arabic, "$w ${if (w in 3..10) "أسابيع" else "أسبوعًا"}" + (if (d > 0) " و$d ${if (d in 3..10) "أيام" else if (d == 2L) "يومان" else "يوم"}" else ""),
                            "$w week${if (w == 1L) "" else "s"}" + (if (d > 0) " $d day${if (d == 1L) "" else "s"}" else "")),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    RollingNumber(c.daysLeft, arabic, reduced)
                    if (c.daysLeft > 0) Text(DaydanText.t(arabic, if (c.daysLeft in 3..10) "أيام" else "يوم", if (c.daysLeft == 1L) "day" else "days"),
                        style = MaterialTheme.typography.labelMedium)
                }
                if (c.fromOccasion) IconButton(onClick = { state.toggleStar(c.id.removePrefix("occ:")) },
                    modifier = Modifier.semantics { contentDescription = DaydanText.t(arabic, "إلغاء التمييز", "Unstar") }) { Icon(DaydanIcons.StarFilled, null, Modifier.size(20.dp), tint = goldInk()) }
            }
        }
        if (passed.isNotEmpty()) {
            item { SectionTitle(DaydanText.t(arabic, "انتهت", "Passed")) }
            items(passed, key = { "p" + it.id }) { c ->
                Text(c.title, Modifier.fillMaxWidth().heightIn(min = 48.dp).animateItem().clickable { onOpen(c.id) }.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (state.occasions.isNotEmpty()) {
            item { SectionTitle(DaydanText.t(arabic, "المناسبات الدينية", "Religious occasions")) }
            items(state.occasions, key = { "o" + it.id }) { o ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { state.toggleStar(o.id) }, verticalAlignment = Alignment.CenterVertically) {
                    Text(o.title(arabic), Modifier.weight(1f))
                    Text(DaydanText.hijriDayMonth(o.day, o.month, arabic), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(if (o.id in state.stars) DaydanIcons.StarFilled else DaydanIcons.Star, null, Modifier.padding(start = 8.dp).size(20.dp), tint = goldInk())
                }
            }
        }
        item {
            TextButton(onClick = { pinWidget(context) }, Modifier.heightIn(min = 48.dp)) {
                Text(DaydanText.t(arabic, "أضف عدًّا تنازليًّا إلى الشاشة الرئيسية", "Add a countdown to the home screen"))
            }
        }
    }
}
