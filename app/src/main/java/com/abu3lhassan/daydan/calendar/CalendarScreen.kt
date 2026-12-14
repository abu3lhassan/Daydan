package com.abu3lhassan.daydan.calendar

import androidx.compose.material3.Icon
import com.abu3lhassan.daydan.ui.IconLabel
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.goldInk
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.countdown.CountdownMath
import com.abu3lhassan.daydan.events.ShareEvent
import com.abu3lhassan.daydan.reminders.NextFire
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.ReminderRepeat
import com.abu3lhassan.daydan.shell.DaydanState
import com.abu3lhassan.daydan.tasks.Tasks
import com.abu3lhassan.daydan.today.ExternalItem
import com.abu3lhassan.daydan.today.invitationsOn
import com.abu3lhassan.daydan.today.parseTime
import com.abu3lhassan.daydan.today.remindersOn
import com.abu3lhassan.daydan.ui.DaydanCard
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.EmptyLine
import com.abu3lhassan.daydan.ui.SectionTitle
import com.abu3lhassan.daydan.ui.Segments
import com.abu3lhassan.daydan.ui.theme.DaydanPalette
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle

enum class CalendarSegment { Month, Tasks, Reminders }

private const val CENTER_PAGE = 600

@Composable
fun CalendarScreen(
    arabic: Boolean,
    state: DaydanState,
    segment: CalendarSegment,
    onSegment: (CalendarSegment) -> Unit,
    invitations: List<ShareEvent>,
    externalFor: (LocalDate, LocalDate) -> List<ExternalItem>,
    listState: LazyListState,
    onOpenTask: (String) -> Unit,
    onOpenReminder: (String) -> Unit,
    onOpenInvitation: (String) -> Unit,
    onOpenExternal: (Long) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Segments(
            listOf(CalendarSegment.Month to DaydanText.t(arabic, "الشهر", "Month"), CalendarSegment.Tasks to DaydanText.t(arabic, "المهام", "Tasks"),
                CalendarSegment.Reminders to DaydanText.t(arabic, "التذكيرات", "Reminders")),
            segment, onSegment, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        when (segment) {
            CalendarSegment.Month -> MonthView(arabic, state, invitations, externalFor, listState, onOpenTask, onOpenReminder, onOpenInvitation, onOpenExternal)
            CalendarSegment.Tasks -> TasksView(arabic, state, listState, onOpenTask)
            CalendarSegment.Reminders -> RemindersView(arabic, state, listState, onOpenReminder)
        }
    }
}

// ------------------------------------------------------------------ month

private fun monthAt(base: HijriYmd, offset: Int): Pair<Int, Int> {
    val index = base.year * 12 + (base.month - 1) + offset
    return Math.floorDiv(index, 12) to Math.floorMod(index, 12) + 1
}

@Composable
private fun MonthView(
    arabic: Boolean, state: DaydanState, invitations: List<ShareEvent>, externalFor: (LocalDate, LocalDate) -> List<ExternalItem>,
    listState: LazyListState, onOpenTask: (String) -> Unit, onOpenReminder: (String) -> Unit, onOpenInvitation: (String) -> Unit, onOpenExternal: (Long) -> Unit,
) {
    val engine = state.engine
    val effective = state.effective
    val base = engine.resolve(effective).ymd
    val pager = rememberPagerState(initialPage = CENTER_PAGE) { CENTER_PAGE * 2 }
    var selected by rememberSaveable { mutableStateOf(effective.toString()) }
    val firstDay = if (arabic) DayOfWeek.SATURDAY else DayOfWeek.SUNDAY
    val selectedDate = LocalDate.parse(selected)

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 96.dp)) {
        item(key = "pager") {
            HorizontalPager(pager, Modifier.fillMaxWidth(), beyondViewportPageCount = 0, key = { it }) { page ->
                val (y, m) = monthAt(base, page - CENTER_PAGE)
                val grid = remember(state.data, y, m, firstDay) { MonthGrids.build(engine, y, m, firstDay) }
                val days = grid.days
                val range = days.first().date to days.last().date
                // a lookup that reads state: Google events arriving later redraw the dots
                val external = externalFor(range.first, range.second)
                val dots = remember(state.data, invitations, y, m, external) { dotsFor(state, invitations, external, range.first, range.second) }
                MonthGridView(arabic, grid, firstDay, effective, selectedDate, dots) { selected = it.toString() }
            }
        }
        item(key = "day") { DayDetails(arabic, state, selectedDate, invitations, externalFor(selectedDate, selectedDate), onOpenTask, onOpenReminder, onOpenInvitation, onOpenExternal) }
    }
}

/** Days in [from]..[to] that carry anything: occasion, invitation, reminder, countdown target, task due, Google item. */
private fun dotsFor(state: DaydanState, invitations: List<ShareEvent>, external: List<ExternalItem>, from: LocalDate, to: LocalDate): Set<LocalDate> {
    val engine = state.engine
    val zone = ZoneId.systemDefault()
    val inRange = { d: LocalDate -> !d.isBefore(from) && !d.isAfter(to) }
    val out = HashSet<LocalDate>()
    state.occasions.forEach { o ->
        val y = engine.resolve(from).year
        for (year in y..y + 1) engine.gregorianFor(year, o.month, o.day)?.takeIf(inRange)?.let(out::add)
    }
    invitations.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.filter(inRange).forEach(out::add)
    state.data.tasks.filter { !it.done }.mapNotNull { it.dueDate }.filter(inRange).forEach(out::add)
    (state.data.countdowns + state.starredCountdowns(false)).forEach { c ->
        CountdownMath.nextDate(c, from, from, engine)?.takeIf(inRange)?.let(out::add)
    }
    state.data.reminders.forEach { r ->
        var t = from.atStartOfDay(zone).minusSeconds(1)
        repeat(31) {
            val next = NextFire.nextFire(r, t, zone, engine) ?: return@forEach
            if (!inRange(next.toLocalDate())) return@forEach
            out += next.toLocalDate()
            t = next.toLocalDate().plusDays(1).atStartOfDay(zone).minusSeconds(1)
        }
    }
    external.forEach { out += it.date }
    return out
}

@Composable
private fun MonthGridView(arabic: Boolean, grid: MonthGrid, firstDay: DayOfWeek, today: LocalDate, selected: LocalDate, dots: Set<LocalDate>, onPick: (LocalDate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val days = grid.days
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text("${DaydanText.hijriMonth(grid.month, arabic)} ${grid.year}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        val first = days.first().date
        val last = days.last().date
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (first.month == last.month) "${DaydanText.gregorianMonth(first, arabic)} ${first.year}"
                else "${DaydanText.gregorianMonth(first, arabic)} – ${DaydanText.gregorianMonth(last, arabic)} ${last.year}",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f)
            )
            if (grid.estimated) Text(DaydanText.t(arabic, "تقديري", "Estimated"), style = MaterialTheme.typography.labelMedium, color = colors.secondary)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i ->
                val dow = firstDay.plus(i.toLong())
                Text(dow.getDisplayName(TextStyle.SHORT, DaydanText.locale(arabic)), Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
        grid.cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { cell ->
                    Box(Modifier.weight(1f).aspectRatio(0.82f).padding(2.dp)) {
                        if (cell != null) {
                            val isToday = cell.date == today
                            val isSel = cell.date == selected
                            val bg by animateColorAsState(
                                when { isToday -> Color(DaydanPalette.gold).copy(alpha = 0.28f); isSel -> colors.primary.copy(alpha = 0.10f); else -> Color.Transparent },
                                label = "cell"
                            )
                            Column(
                                Modifier.fillMaxSize().background(bg, RoundedCornerShape(12.dp)).clickable { onPick(cell.date) }
                                    .semantics { contentDescription = "${cell.hijriDay} ${DaydanText.hijriMonth(grid.month, arabic)}, ${DaydanText.gregorian(cell.date, arabic)}" },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                            ) {
                                Text("${cell.hijriDay}", style = MaterialTheme.typography.titleMedium, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                                Text("${cell.date.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                                Box(Modifier.size(5.dp).background(if (cell.date in dots) Color(DaydanPalette.gold) else Color.Transparent, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayDetails(
    arabic: Boolean, state: DaydanState, date: LocalDate, invitations: List<ShareEvent>, external: List<ExternalItem>,
    onOpenTask: (String) -> Unit, onOpenReminder: (String) -> Unit, onOpenInvitation: (String) -> Unit, onOpenExternal: (Long) -> Unit,
) {
    val engine = state.engine
    val h = engine.resolve(date)
    val uq = engine.ummAlQura(date)
    val occ = Occasions.on(state.occasions, h.month, h.day)
    val inv = invitationsOn(invitations, date)
    val rems = remindersOn(state.data.reminders, date, engine)
    val tasks = state.data.tasks.filter { !it.done && it.dueDate == date }
    DaydanCard(Modifier.padding(top = 12.dp)) {
        Text(DaydanText.hijriFull(h.ymd, arabic), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text("${DaydanText.weekday(date, arabic)} ${DaydanText.gregorian(date, arabic)}")
        Text(DaydanText.t(arabic, "أم القرى: ", "Umm al-Qura: ") + DaydanText.hijriDayMonth(uq.day, uq.month, arabic),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        occ.forEach { o ->
            Text(o.title(arabic), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
            o.otherDates.forEach { s ->
                Text(DaydanText.t(arabic, "وقيل: ${DaydanText.hijriDayMonth(s.day, s.month, true)} (${if (s.book == "mufid") "المفيد" else "البهائي"})",
                    "Also reported: ${DaydanText.hijriDayMonth(s.day, s.month, false)} (${if (s.book == "mufid") "al-Mufid" else "al-Baha'i"})"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val rows = rems.map { Triple(it.time, it.title) { onOpenReminder(it.id) } } +
            inv.map { Triple(parseTime(it.time), it.title.ifBlank { it.host }) { onOpenInvitation(it.id) } } +
            external.map { Triple(it.time, it.title) { onOpenExternal(it.id) } } +
            tasks.map { Triple(null, it.title) { onOpenTask(it.id) } }
        if (rows.isEmpty() && occ.isEmpty()) {
            Text(DaydanText.t(arabic, "لا شيء في هذا اليوم.", "Nothing on this day."), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
        rows.sortedBy { it.first ?: java.time.LocalTime.MAX }.forEach { (time, title, open) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = open), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                time?.let { Text(DaydanText.time(it, arabic), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

// ------------------------------------------------------------------ tasks

@Composable
private fun TasksView(arabic: Boolean, state: DaydanState, listState: LazyListState, onOpenTask: (String) -> Unit) {
    val open = Tasks.open(state.data.tasks)
    val done = Tasks.done(state.data.tasks)
    var showDone by rememberSaveable { mutableStateOf(false) }
    val today = state.today
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
        if (open.isEmpty() && done.isEmpty()) item { EmptyLine(DaydanText.t(arabic, "لا مهام. اضغط + لإضافة مهمة.", "No tasks. Tap + to add one.")) }
        items(open, key = { it.id }) { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).animateItem().clickable { onOpenTask(t.id) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(false, { state.setTaskDone(t.id, true) })
                Column(Modifier.weight(1f)) {
                    Text(t.title)
                    t.dueDate?.let {
                        Text(DaydanText.gregorianShort(it, arabic), style = MaterialTheme.typography.bodySmall,
                            color = if (it.isBefore(today)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (t.reminderId != null) Icon(DaydanIcons.Clock, DaydanText.t(arabic, "له تذكير", "Has a reminder"), Modifier.padding(horizontal = 8.dp).size(18.dp), tint = goldInk())
            }
        }
        if (done.isNotEmpty()) item(key = "doneHeader") {
            Row(Modifier.fillMaxWidth().animateItem(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showDone = !showDone }, Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(DaydanText.t(arabic, "المنجزة (${done.size})", "Done (${done.size})"), Modifier.fillMaxWidth())
                }
                TextButton(onClick = { state.clearDone() }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "مسح المنجزة", "Clear done")) }
            }
        }
        if (showDone) items(done, key = { "d" + it.id }) { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).animateItem(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(true, { state.setTaskDone(t.id, false) })
                Text(t.title, color = MaterialTheme.colorScheme.onSurfaceVariant, textDecoration = TextDecoration.LineThrough)
            }
        }
    }
}

// ------------------------------------------------------------------ reminders

fun repeatLabel(r: Reminder, arabic: Boolean): String = when (val rep = r.repeat) {
    ReminderRepeat.None -> r.date?.let { DaydanText.gregorian(it, arabic) } ?: ""
    ReminderRepeat.Daily -> DaydanText.t(arabic, "يوميًا", "Daily")
    is ReminderRepeat.Weekly -> rep.days.sortedBy { (it.value + 1) % 7 }.joinToString("، ") { it.getDisplayName(TextStyle.SHORT, DaydanText.locale(arabic)) }
    is ReminderRepeat.Monthly -> DaydanText.t(arabic, "شهريًا يوم ${rep.dayOfMonth}", "Monthly on day ${rep.dayOfMonth}")
    is ReminderRepeat.HijriMonthly -> DaydanText.t(arabic, "كل شهر هجري: ", "Every Hijri month: ") + rep.days.sorted().joinToString("، ")
    is ReminderRepeat.HijriYearly -> DaydanText.t(arabic, "كل سنة: ", "Every year: ") + DaydanText.hijriDayMonth(rep.day, rep.month, arabic)
}

@Composable
private fun RemindersView(arabic: Boolean, state: DaydanState, listState: LazyListState, onOpenReminder: (String) -> Unit) {
    val engine = state.engine
    val zone = ZoneId.systemDefault()
    val now = state.now.atZone(zone)
    val today = state.today
    val all = state.data.reminders
    val off = all.filter { !it.enabled }
    val on = all.filter { it.enabled }
    val todayList = remindersOn(on, today, engine).sortedBy { it.time }
    val repeating = on.filter { it.repeat != ReminderRepeat.None && it !in todayList }
    val upcoming = on.filter { it.repeat == ReminderRepeat.None && it !in todayList && NextFire.nextFire(it, now, zone, engine) != null }
        .sortedBy { NextFire.nextFire(it, now, zone, engine) }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
        if (all.isEmpty()) item { EmptyLine(DaydanText.t(arabic, "لا تذكيرات. اضغط + لإضافة تذكير.", "No reminders. Tap + to add one.")) }
        listOf(
            DaydanText.t(arabic, "اليوم", "Today") to todayList,
            DaydanText.t(arabic, "القادمة", "Upcoming") to upcoming,
            DaydanText.t(arabic, "المتكررة", "Repeating") to repeating,
            DaydanText.t(arabic, "متوقفة", "Off") to off,
        ).forEach { (title, list) ->
            if (list.isNotEmpty()) {
                item(key = "h$title") { SectionTitle(title, Modifier.animateItem()) }
                items(list, key = { title + it.id }) { r ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).animateItem().clickable { onOpenReminder(r.id) }, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.title)
                            Text("${DaydanText.time(r.time, arabic)} · ${repeatLabel(r, arabic)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(r.enabled, { state.saveReminder(r.copy(enabled = it)) })
                    }
                }
            }
        }
    }
}
