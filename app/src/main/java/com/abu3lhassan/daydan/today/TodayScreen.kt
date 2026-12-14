package com.abu3lhassan.daydan.today

import com.abu3lhassan.daydan.ui.IconLabel
import com.abu3lhassan.daydan.ui.DaydanIcons
import com.abu3lhassan.daydan.ui.goldInk
import com.abu3lhassan.daydan.ui.swatchGlass
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import com.abu3lhassan.daydan.ui.EaseOutExpo
import com.abu3lhassan.daydan.ui.glass
import com.abu3lhassan.daydan.ui.goldGlow
import com.abu3lhassan.daydan.ui.goldSheen
import com.abu3lhassan.daydan.ui.moonDial
import com.abu3lhassan.daydan.ui.isNight
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.calendar.DateSource
import com.abu3lhassan.daydan.calendar.FirstLaunch
import com.abu3lhassan.daydan.calendar.HijriEngine
import com.abu3lhassan.daydan.calendar.Occasions
import com.abu3lhassan.daydan.countdown.CountdownMath
import com.abu3lhassan.daydan.events.ShareEvent
import com.abu3lhassan.daydan.reminders.NextFire
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.shell.DaydanState
import com.abu3lhassan.daydan.ui.DaydanCard
import com.abu3lhassan.daydan.ui.DaydanText
import com.abu3lhassan.daydan.ui.SectionTitle
import com.abu3lhassan.daydan.ui.swatch
import com.abu3lhassan.daydan.ui.motion.ColdStart
import com.abu3lhassan.daydan.ui.motion.Motion
import com.abu3lhassan.daydan.ui.motion.MotionToken
import com.abu3lhassan.daydan.ui.motion.rememberReducedMotion
import com.abu3lhassan.daydan.ui.motion.staggerIn
import com.abu3lhassan.daydan.ui.theme.DaydanPalette
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Reminders that fire on [date] (one entry per reminder, at its time). */
fun remindersOn(reminders: List<Reminder>, date: LocalDate, engine: HijriEngine, zone: ZoneId = ZoneId.systemDefault()): List<Reminder> =
    reminders.filter { r ->
        NextFire.nextFire(r, date.atStartOfDay(zone).minusSeconds(1), zone, engine)?.toLocalDate() == date
    }

/** Invitations dated [date]: "yyyy-MM-dd" date, "HH:mm" time (empty = no time). */
fun invitationsOn(events: List<ShareEvent>, date: LocalDate): List<ShareEvent> = events.filter { it.date == date.toString() }

fun parseTime(s: String): LocalTime? = runCatching { LocalTime.parse(s) }.getOrNull()

/** Google Calendar items for a day, supplied by the calendar reader when it is on. */
data class ExternalItem(val id: Long, val title: String, val time: LocalTime?, val color: Int, val date: LocalDate)

@Composable
fun TodayScreen(
    arabic: Boolean,
    state: DaydanState,
    invitations: List<ShareEvent>,
    external: List<ExternalItem>,
    listState: LazyListState,
    showBackupCard: Boolean,
    onSettings: () -> Unit,
    onOpenCountdowns: () -> Unit,
    onOpenPrayer: () -> Unit = {},
    onOpenTask: (String) -> Unit,
    onOpenReminder: (String) -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenInvitation: (String) -> Unit,
    onOpenExternal: (Long) -> Unit,
    onPickBackupFile: () -> Unit,
    onSetCity: () -> Unit,
) {
    val reduced = rememberReducedMotion()
    val stagger = remember { !ColdStart.staggered }.also { ColdStart.staggered = true }
    val engine = state.engine
    val effective = state.effective
    val today = state.today
    val hijri = engine.resolve(effective)
    val uq = engine.ummAlQura(effective)
    val occasionsToday = Occasions.on(state.occasions, hijri.month, hijri.day)
    val nearest = CountdownMath.upcoming(state.data.countdowns, state.starredCountdowns(arabic), today, effective, engine).firstOrNull()
    val reminders = remindersOn(state.data.reminders, today, engine)
    val timed = reminders.map { TodayItem(TodayKind.REMINDER, it.id, it.title, it.time) } +
        invitationsOn(invitations, today).map { TodayItem(TodayKind.INVITATION, it.id, it.title.ifBlank { it.host }, parseTime(it.time)) } +
        external.filter { it.time != null }.map { TodayItem(TodayKind.CALENDAR_EVENT, it.id.toString(), it.title, it.time, color = it.color) }
    val allDay = external.filter { it.time == null }.map { TodayItem(TodayKind.ALL_DAY, it.id.toString(), it.title, null, color = it.color) }
    val items = TodayAggregate.build(today, state.data.tasks, timed, allDay)
    val pinned = TodayAggregate.pinned(state.data.notes)
    val firstLaunch = FirstLaunch.needed(engine, effective)
    val crescent = state.crescentPrompt()
    var section by remember { mutableIntStateOf(0) }
    fun next() = section++

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "header") {
            Column(Modifier.staggerIn(0, stagger, reduced)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(DaydanText.weekday(today, arabic), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                    IconButton(onClick = onSettings, modifier = Modifier.semantics { contentDescription = DaydanText.t(arabic, "الإعدادات", "Settings") }) {
                        Icon(DaydanIcons.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                HijriHero(arabic, hijri.ymd.day, hijri.ymd.month, hijri.year, today, uq.day, uq.month,
                    estimated = hijri.source == DateSource.ESTIMATED && !firstLaunch,
                    occasions = occasionsToday.map { it.title(arabic) }, reveal = stagger, reduced = reduced)
                state.city?.let { c ->
                    val now = java.time.ZonedDateTime.now()
                    val (p, at) = com.abu3lhassan.daydan.astro.PrayerTimes.next(now, c.lat, c.lon, com.abu3lhassan.daydan.astro.PrayerTimes.ADHAN.toSet())
                    Spacer(Modifier.height(10.dp))
                    DaydanCard(onClick = onOpenPrayer) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(DaydanIcons.Prayer, null, tint = com.abu3lhassan.daydan.ui.goldInk())
                            Text(com.abu3lhassan.daydan.reminders.PrayerAlarm.label(p, arabic) + "  " + DaydanText.time(at.toLocalTime(), arabic),
                                Modifier.padding(start = 12.dp).weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(DaydanText.t(arabic, "بعد ", "in ") + com.abu3lhassan.daydan.prayer.leftText(java.time.Duration.between(now, at), arabic),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(c.name, Modifier.padding(start = 36.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // at most one quiet card at a time
        when {
            crescent != null -> item(key = "crescent") {
                DaydanCard(Modifier.staggerIn(1, stagger, reduced), hairline = true) {
                    Text(DaydanText.t(arabic, "هل ثبت هلال ${DaydanText.hijriMonth(crescent.nextMonth, true)}؟",
                        "Was the crescent of ${DaydanText.hijriMonth(crescent.nextMonth, false)} confirmed?"),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    crescent.expectedStart?.let {
                        Text(DaydanText.t(arabic, "المتوقع في تقويمك: ", "Expected in your calendar: ") + DaydanText.gregorian(it, arabic),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.heightIn(min = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { state.answerCrescent(true) }, Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(DaydanText.t(arabic, "غدًا أول الشهر", "Tomorrow is the 1st"))
                        }
                        OutlinedButton(onClick = { state.answerCrescent(false) }, Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(DaydanText.t(arabic, "إكمال ثلاثين", "Complete 30 days"))
                        }
                    }
                    TextButton(onClick = { state.dismissCrescent() }) { Text(DaydanText.t(arabic, "لاحقًا", "Not now")) }
                }
            }
            state.city == null && !state.noCityLineDismissed -> item(key = "city") {
                Row(Modifier.fillMaxWidth().clickable(onClick = onSetCity).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(DaydanText.t(arabic, "حدّد مدينتك ليبدأ اليوم الهجري من المغرب", "Set your city so the Hijri day starts at maghrib"),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                    TextButton(onClick = { state.dismissNoCityLine() }) { Text(DaydanText.t(arabic, "إخفاء", "Hide")) }
                }
            }
            showBackupCard -> item(key = "backup") {
                DaydanCard(hairline = true) {
                    Text(DaydanText.t(arabic, "احفظ نسخة تلقائية في قوقل درايف؟", "Keep an automatic backup on Google Drive?"), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onPickBackupFile, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "اختر الملف", "Choose the file")) }
                        TextButton(onClick = { state.dismissBackupCard() }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "لا، شكرًا", "No thanks")) }
                    }
                }
            }
        }

        if (nearest != null) item(key = "nearest") {
            DaydanCard(Modifier.staggerIn(2, stagger, reduced), hairline = true, onClick = onOpenCountdowns) {
                Text(DaydanText.t(arabic, "أقرب عدّ تنازلي", "Nearest countdown"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (nearest.daysLeft == 0L) "${nearest.emoji?.let { "$it " } ?: ""}${nearest.title} · ${DaydanText.days(0, arabic)}"
                    else DaydanText.t(arabic, "${DaydanText.days(nearest.daysLeft, true)} حتى ${nearest.title}", "${DaydanText.days(nearest.daysLeft, false)} until ${nearest.title}"),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (items.isNotEmpty()) item(key = "today") {
            DaydanCard(Modifier.staggerIn(3, stagger, reduced)) {
                Text(DaydanText.t(arabic, "اليوم", "Today"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                items.forEach { item -> TodayRow(arabic, item, state, onOpenTask, onOpenReminder, onOpenInvitation, onOpenExternal) }
            }
        }

        if (pinned.isNotEmpty()) item(key = "pinned") {
            LazyRow(Modifier.staggerIn(4, stagger, reduced), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pinned, key = { it.id }) { n ->
                    Column(
                        Modifier.width(180.dp).heightIn(min = 72.dp).swatchGlass(n.colorKey).clip(com.abu3lhassan.daydan.ui.CardShape)
                            .clickable { onOpenNote(n.id) }.padding(12.dp)
                    ) {
                        IconLabel(DaydanIcons.Pin, n.title.ifBlank { n.preview.lineSequence().firstOrNull() ?: (if (n.ink.isNotEmpty()) DaydanText.t(arabic, "رسم", "Drawing") else "") }, maxLines = 1, fontWeight = FontWeight.SemiBold, iconSize = 14.dp)
                        if (n.title.isNotBlank() && n.preview.isNotBlank()) Text(n.preview, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (nearest == null && items.isEmpty() && pinned.isEmpty()) item(key = "empty") {
            Text(DaydanText.t(arabic, "يومك هادئ. اضغط + لإضافة تذكير أو مهمة أو ملاحظة.", "A calm day. Tap + to add a reminder, task or note."),
                Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TodayRow(arabic: Boolean, item: TodayItem, state: DaydanState, onOpenTask: (String) -> Unit, onOpenReminder: (String) -> Unit,
                     onOpenInvitation: (String) -> Unit, onOpenExternal: (Long) -> Unit) {
    val open = {
        when (item.kind) {
            TodayKind.OVERDUE_TASK, TodayKind.TASK_DUE -> onOpenTask(item.id)
            TodayKind.REMINDER -> onOpenReminder(item.id)
            TodayKind.INVITATION -> onOpenInvitation(item.id)
            TodayKind.CALENDAR_EVENT, TodayKind.ALL_DAY -> item.id.toLongOrNull()?.let(onOpenExternal)
        }
        Unit
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = open), verticalAlignment = Alignment.CenterVertically) {
        when (item.kind) {
            TodayKind.OVERDUE_TASK, TodayKind.TASK_DUE -> Checkbox(false, { state.setTaskDone(item.id, true) })
            TodayKind.CALENDAR_EVENT, TodayKind.ALL_DAY -> Dot(Color(item.color ?: 0xFF888888.toInt()))
            else -> Dot(Color(DaydanPalette.gold))
        }
        Column(Modifier.weight(1f)) {
            Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.kind == TodayKind.OVERDUE_TASK) item.date?.let {
                Text(DaydanText.t(arabic, "متأخرة · ", "Overdue · ") + DaydanText.gregorianShort(it, arabic), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        item.time?.let { Text(DaydanText.time(it, arabic), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(10.dp).background(color, CircleShape)) }
}

/**
 * The screen's one authored moment: the Twelver day as a large gold numeral in a glass card. On a cold start
 * the numeral rises out of a blur while a single sheen crosses the card; with animations off it is simply there.
 */
@Composable
private fun HijriHero(
    arabic: Boolean, day: Int, month: Int, year: Int, today: java.time.LocalDate, uqDay: Int, uqMonth: Int,
    estimated: Boolean, occasions: List<String>, reveal: Boolean, reduced: Boolean,
) {
    val gold = goldInk()
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
    val rise = remember { androidx.compose.animation.core.Animatable(if (reveal && !reduced) 0f else 1f) }
    LaunchedEffect(Unit) { if (rise.value < 1f) rise.animateTo(1f, androidx.compose.animation.core.tween(900, easing = EaseOutExpo)) }
    Column(
        Modifier.fillMaxWidth().glass(shape, emphasis = true).background(androidx.compose.ui.graphics.Brush.linearGradient(com.abu3lhassan.daydan.ui.Jewel.wash(isNight())), shape).clip(shape).goldSheen(reveal, reduced)
            .padding(horizontal = 22.dp, vertical = 22.dp)
            .semantics(mergeDescendants = true) { heading() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(DaydanText.hijriMonth(month, arabic) + "  ·  $year ${DaydanText.t(arabic, "هـ", "AH")}",
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Box(Modifier.fillMaxWidth().height(170.dp).moonDial(day), contentAlignment = Alignment.BottomCenter) {
        AnimatedContent(
            targetState = day,
            transitionSpec = {
                (slideInVertically(Motion.spec(MotionToken.Medium, reduced)) { it / 2 } + fadeIn(Motion.spec(MotionToken.Medium, reduced)))
                    .togetherWith(slideOutVertically(Motion.spec(MotionToken.Exit, reduced)) { -it / 2 } + fadeOut(Motion.spec(MotionToken.Exit, reduced)))
                    .using(SizeTransform(clip = false))
            }, label = "hijriDay",
            modifier = Modifier.goldGlow(if (isNight()) 0.24f else 0.32f).graphicsLayer {
                alpha = rise.value
                translationY = (1f - rise.value) * 28.dp.toPx()
                // a blur that clears as the numeral settles (Android 12+; older phones just fade)
                renderEffect = if (android.os.Build.VERSION.SDK_INT >= 31 && rise.value < 0.98f) {
                    val r = (1f - rise.value) * 18.dp.toPx()
                    androidx.compose.ui.graphics.BlurEffect(r, r)
                } else null
            },
        ) { d ->
            Text("$d", style = MaterialTheme.typography.displayLarge.copy(fontSize = 112.sp, lineHeight = 116.sp),
                fontWeight = FontWeight.Light, color = gold)
        }
        }
        Box(Modifier.fillMaxWidth(0.7f).height(1.dp).background(androidx.compose.ui.graphics.Brush.horizontalGradient(
            listOf(gold.copy(alpha = 0f), gold.copy(alpha = 0.6f), gold.copy(alpha = 0f)))))
        Spacer(Modifier.height(12.dp))
        Text(DaydanText.gregorian(today, arabic), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(DaydanText.t(arabic, "أم القرى: ", "Umm al-Qura: ") + DaydanText.hijriDayMonth(uqDay, uqMonth, arabic),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (estimated) Text(DaydanText.t(arabic, "تاريخ تقديري", "Estimated"), style = MaterialTheme.typography.labelLarge, color = gold,
            modifier = Modifier.padding(top = 6.dp))
        occasions.forEach { o ->
            Text(o, style = MaterialTheme.typography.titleMedium, color = gold, fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
