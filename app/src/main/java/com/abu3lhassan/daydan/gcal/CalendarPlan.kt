package com.abu3lhassan.daydan.gcal

import com.abu3lhassan.daydan.calendar.HijriEngine
import com.abu3lhassan.daydan.calendar.nextMonth
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.countdown.CountdownMath
import com.abu3lhassan.daydan.countdown.CountdownTarget
import com.abu3lhassan.daydan.countdown.Repeat
import com.abu3lhassan.daydan.data.DaydanData
import com.abu3lhassan.daydan.events.ShareEvent
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.ReminderRepeat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Last line of every event Daydan writes: how a restored phone recognises its own events. */
const val MARKER = "— دَيْدَن"

/** Which kinds of items are written to Google Calendar (spec 12.9 defaults). */
data class WriteTypes(
    val reminders: Boolean = true,
    val tasks: Boolean = true,
    val countdowns: Boolean = true,
    val invitations: Boolean = true,
    val occasions: Boolean = false,
)

/**
 * One event Daydan wants in the target calendar. [time] null = all-day. [rrule] set = repeating,
 * starting on [date]. [key] is stable per item; expanded occurrences add "@date".
 */
data class PlannedEvent(val key: String, val title: String, val date: LocalDate, val time: LocalTime?, val rrule: String?) {
    val description: String get() = MARKER

    /** What decides whether the written event must change. A rule's start date moves daily, so it is left out. */
    val hash: String get() = listOf(title, if (rrule == null) date else "", time ?: "", rrule ?: "").joinToString("|")
}

/** Turns Daydan's items into the events it wants in Google. Pure. */
object CalendarPlan {
    private const val MONTHS = 12L

    fun plan(
        data: DaydanData, invitations: List<ShareEvent>, occasions: List<Countdown>, types: WriteTypes,
        engine: HijriEngine, today: LocalDate, effective: LocalDate,
    ): List<PlannedEvent> {
        val until = today.plusMonths(MONTHS)
        val out = ArrayList<PlannedEvent>()
        val reminders = data.reminders.associateBy { it.id }
        val writtenTasks = HashSet<String>()

        if (types.tasks) for (t in data.tasks) {
            if (t.done || t.dueDate == null) continue
            val r = t.reminderId?.let(reminders::get)?.takeIf { it.enabled }
            val date = r?.date ?: t.dueDate
            if (date.isBefore(today)) continue
            out += PlannedEvent("task:${t.id}", t.title, date, r?.time, null)
            writtenTasks += t.id
        }

        if (types.reminders) {
            val tasks = data.tasks.associateBy { it.id }
            for (r in data.reminders) {
                if (!r.enabled || r.linkedTaskId in writtenTasks) continue
                if (r.linkedTaskId != null && tasks[r.linkedTaskId]?.done == true) continue
                out += reminderEvents(r, engine, today, until)
            }
        }

        if (types.countdowns) data.countdowns.forEach { out += countdownEvents("cd", it, engine, today, effective, until) }

        if (types.invitations) for (e in invitations) {
            val date = runCatching { LocalDate.parse(e.date) }.getOrNull() ?: continue
            if (date.isBefore(today)) continue
            val time = runCatching { LocalTime.parse(e.time) }.getOrNull()
            out += PlannedEvent("inv:${e.id}", e.title.ifBlank { MARKER }, date, time, null)
        }

        if (types.occasions) occasions.forEach { out += countdownEvents("occ", it, engine, today, effective, until) }
        return out
    }

    private fun reminderEvents(r: Reminder, engine: HijriEngine, today: LocalDate, until: LocalDate): List<PlannedEvent> {
        fun one(date: LocalDate, rule: String? = null) = PlannedEvent("rem:${r.id}", r.title, date, r.time, rule)
        fun each(dates: List<LocalDate>) = dates.filter { !it.isBefore(today) && it.isBefore(until) }.distinct().sorted()
            .map { PlannedEvent("rem:${r.id}@$it", r.title, it, r.time, null) }

        return when (val rep = r.repeat) {
            ReminderRepeat.None -> listOfNotNull(r.date?.takeIf { !it.isBefore(today) }?.let { one(it) })
            ReminderRepeat.Daily -> listOf(one(today, "FREQ=DAILY"))
            is ReminderRepeat.Weekly -> if (rep.days.isEmpty()) emptyList() else {
                val first = generateSequence(today) { it.plusDays(1) }.first { it.dayOfWeek in rep.days }
                listOf(one(first, "FREQ=WEEKLY;BYDAY=" + rep.days.sorted().joinToString(",") { DAY_CODES.getValue(it) }))
            }
            // the alarm clamps day 29-31 to a short month's last day; a rule would skip those months instead
            is ReminderRepeat.Monthly -> if (rep.dayOfMonth <= 28) {
                val d = today.withDayOfMonth(rep.dayOfMonth).let { if (it.isBefore(today)) it.plusMonths(1) else it }
                listOf(one(d, "FREQ=MONTHLY;BYMONTHDAY=${rep.dayOfMonth}"))
            } else each((0L..MONTHS).map { today.withDayOfMonth(1).plusMonths(it) }.map { it.withDayOfMonth(minOf(rep.dayOfMonth, it.lengthOfMonth())) })
            is ReminderRepeat.HijriMonthly -> each(hijriMonths(engine, today).flatMap { (y, m) -> rep.days.mapNotNull { engine.gregorianFor(y, m, it) } })
            is ReminderRepeat.HijriYearly -> each(hijriYears(engine, today).mapNotNull { engine.gregorianFor(it, rep.month, rep.day) })
        }
    }

    private fun countdownEvents(prefix: String, c: Countdown, engine: HijriEngine, today: LocalDate, effective: LocalDate, until: LocalDate): List<PlannedEvent> {
        val t = c.target
        val feb29 = t is CountdownTarget.Gregorian && t.date.monthValue == 2 && t.date.dayOfMonth == 29
        return when {
            t is CountdownTarget.Gregorian && c.repeat == Repeat.YEARLY && !feb29 ->
                listOf(PlannedEvent("$prefix:${c.id}", c.title, t.date, null, "FREQ=YEARLY"))
            t is CountdownTarget.Hijri && c.repeat == Repeat.YEARLY ->
                hijriYears(engine, effective).map { engine.gregorianForClamped(it, t.month, t.day) }
                    .filter { !it.isBefore(effective) && it.isBefore(until) }.distinct()
                    .map { PlannedEvent("$prefix:${c.id}@$it", c.title, it, null, null) }
            // one date: a one-time countdown, or a yearly 29 February (the countdown moves it to the 28th in other years)
            else -> listOfNotNull(CountdownMath.nextDate(c, today, effective, engine)?.let {
                PlannedEvent(if (feb29) "$prefix:${c.id}@$it" else "$prefix:${c.id}", c.title, it, null, null)
            })
        }
    }

    /** Hijri (year, month) pairs from the one holding [from] (one back: the civil day may still be last month's) for 14 months. */
    private fun hijriMonths(engine: HijriEngine, from: LocalDate): List<Pair<Int, Int>> {
        val h = engine.resolve(from)
        var ym = com.abu3lhassan.daydan.calendar.prevMonth(h.year, h.month)
        return (0 until 15).map { ym.also { ym = nextMonth(it.first, it.second) } }
    }

    private fun hijriYears(engine: HijriEngine, from: LocalDate): List<Int> = engine.resolve(from).year.let { listOf(it - 1, it, it + 1, it + 2) }

    private val DAY_CODES = mapOf(
        DayOfWeek.MONDAY to "MO", DayOfWeek.TUESDAY to "TU", DayOfWeek.WEDNESDAY to "WE", DayOfWeek.THURSDAY to "TH",
        DayOfWeek.FRIDAY to "FR", DayOfWeek.SATURDAY to "SA", DayOfWeek.SUNDAY to "SU",
    )
}

/** One written event: its id in the calendar, the [PlannedEvent.hash] it was written with, and its date (null = repeating). */
data class Mapped(val eventId: Long, val hash: String, val start: LocalDate?) {
    fun encode(): String = "$eventId\u001F${start ?: ""}\u001F$hash"

    companion object {
        fun parse(s: String): Mapped? = runCatching {
            val (id, start, hash) = s.split('\u001F', limit = 3)
            Mapped(id.toLong(), hash, start.takeIf { it.isNotEmpty() }?.let(LocalDate::parse))
        }.getOrNull()
    }
}

/** An event in the target calendar that carries [MARKER]. */
data class FoundEvent(val eventId: Long, val title: String, val date: LocalDate, val time: LocalTime?)

/** The calendar as the reconciler sees it; Android's calendar provider in the app, a fake in tests. */
interface CalendarGateway {
    fun insert(calendarId: Long, e: PlannedEvent): Long?
    /** False when the event no longer exists. */
    fun update(eventId: Long, e: PlannedEvent): Boolean
    fun delete(eventId: Long): Boolean
    fun marked(calendarId: Long): List<FoundEvent>
}

object CalendarSync {
    /**
     * Makes the target calendar hold [desired], touching only events in [mapping] (or, with no mapping yet,
     * Daydan-marked events that match an item: a restored phone adopts them instead of writing twice).
     * Returns the new mapping. An item whose date has passed is dropped from the mapping but left in Google.
     */
    fun reconcile(gw: CalendarGateway, calendarId: Long, desired: List<PlannedEvent>, mapping: Map<String, Mapped>, today: LocalDate): Map<String, Mapped> {
        val out = LinkedHashMap<String, Mapped>()
        val wanted = desired.associateBy { it.key }

        for ((key, m) in mapping) if (key !in wanted) {
            if (m.start == null || !m.start.isBefore(today)) gw.delete(m.eventId)
        }

        val unmapped = wanted.values.filter { it.key !in mapping }
        val pool = if (unmapped.isEmpty()) mutableListOf() else {
            val ours = mapping.values.map { it.eventId }.toSet()
            gw.marked(calendarId).filter { it.eventId !in ours }.toMutableList()
        }

        for (e in desired) {
            fun record(id: Long) { out[e.key] = Mapped(id, e.hash, if (e.rrule == null) e.date else null) }
            val m = mapping[e.key]
            if (m != null) {
                if (m.hash == e.hash) { out[e.key] = m; continue }
                if (gw.update(m.eventId, e)) { record(m.eventId); continue }
                gw.insert(calendarId, e)?.let(::record)
                continue
            }
            val matches = pool.filter { it.title == e.title && it.time == e.time && (e.rrule != null || it.date == e.date) }
            pool.removeAll(matches)
            val adopted = matches.firstOrNull()
            matches.drop(1).forEach { gw.delete(it.eventId) }
            val id = if (adopted != null && gw.update(adopted.eventId, e)) adopted.eventId else gw.insert(calendarId, e)
            id?.let(::record)
        }
        return out
    }
}
