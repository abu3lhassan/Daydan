package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.countdown.CountdownTarget
import com.abu3lhassan.daydan.countdown.Repeat
import com.abu3lhassan.daydan.data.DaydanData
import com.abu3lhassan.daydan.events.ShareEvent
import com.abu3lhassan.daydan.gcal.CalendarGateway
import com.abu3lhassan.daydan.gcal.CalendarPlan
import com.abu3lhassan.daydan.gcal.CalendarSync
import com.abu3lhassan.daydan.gcal.FoundEvent
import com.abu3lhassan.daydan.gcal.Mapped
import com.abu3lhassan.daydan.gcal.MARKER
import com.abu3lhassan.daydan.gcal.PlannedEvent
import com.abu3lhassan.daydan.gcal.WriteTypes
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.ReminderRepeat
import com.abu3lhassan.daydan.tasks.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class GoogleCalendarPlanTest {
    private val today = LocalDate.of(2026, 12, 13)
    private val eng = engine()

    private fun rem(id: String, repeat: ReminderRepeat, date: LocalDate? = null, linked: String? = null, enabled: Boolean = true) =
        Reminder(id, "R $id", LocalTime.of(19, 0), date, repeat, enabled, linked)

    private fun plan(data: DaydanData, invitations: List<ShareEvent> = emptyList(), occasions: List<Countdown> = emptyList(), types: WriteTypes = WriteTypes()) =
        CalendarPlan.plan(data, invitations, occasions, types, eng, today, today)

    @Test
    fun gregorianRepeatsMapToRules() {
        val p = plan(DaydanData(reminders = listOf(
            rem("d", ReminderRepeat.Daily),
            rem("w", ReminderRepeat.Weekly(setOf(DayOfWeek.SATURDAY, DayOfWeek.MONDAY))),
            rem("m", ReminderRepeat.Monthly(15)),
        ))).associateBy { it.key }
        assertEquals("FREQ=DAILY", p.getValue("rem:d").rrule)
        assertEquals("FREQ=WEEKLY;BYDAY=MO,SA", p.getValue("rem:w").rrule)
        assertEquals(LocalDate.of(2026, 12, 14), p.getValue("rem:w").date) // first Monday or Saturday from today
        assertEquals("FREQ=MONTHLY;BYMONTHDAY=15", p.getValue("rem:m").rrule)
        assertEquals(LocalDate.of(2026, 12, 15), p.getValue("rem:m").date)
        assertTrue(p.values.all { it.time == LocalTime.of(19, 0) })
    }

    @Test
    fun monthlyOnLateDaysExpandsInsteadOfARule() {
        val p = plan(DaydanData(reminders = listOf(rem("m", ReminderRepeat.Monthly(31)))))
        assertEquals(12, p.size)
        assertTrue(p.all { it.rrule == null && it.key.startsWith("rem:m@") })
        assertTrue(LocalDate.of(2027, 2, 28) in p.map { it.date }) // clamped like the alarm
    }

    @Test
    fun hijriRepeatsExpandOverTwelveMonths() {
        val monthly = plan(DaydanData(reminders = listOf(rem("h", ReminderRepeat.HijriMonthly(setOf(1))))))
        assertTrue(monthly.size in 12..13)
        assertTrue(monthly.all { it.rrule == null && !it.date.isBefore(today) && it.date.isBefore(today.plusMonths(12)) })
        assertTrue(eng.startOf(1448, 8) in monthly.map { it.date })
        val yearly = plan(DaydanData(reminders = listOf(rem("y", ReminderRepeat.HijriYearly(9, 1)))))
        assertEquals(listOf(eng.startOf(1448, 9)), yearly.map { it.date })
    }

    @Test
    fun aTasksReminderIsOneEvent() {
        val task = Task("t", "Buy bread", false, today.plusDays(1), "r", T0, null)
        val p = plan(DaydanData(tasks = listOf(task), reminders = listOf(rem("r", ReminderRepeat.None, today.plusDays(1), linked = "t"))))
        assertEquals(listOf("task:t"), p.map { it.key })
        assertEquals(LocalTime.of(19, 0), p.single().time)
        assertEquals("Buy bread", p.single().title)
    }

    @Test
    fun doneTasksDisabledRemindersAndPastItemsAreLeftOut() {
        val p = plan(DaydanData(
            tasks = listOf(
                Task("done", "x", true, today.plusDays(2), null, T0, T0),
                Task("old", "x", false, today.minusDays(1), null, T0, null),
                Task("nodate", "x", false, null, null, T0, null),
                Task("open", "x", false, today, null, T0, null),
            ),
            reminders = listOf(rem("off", ReminderRepeat.Daily, enabled = false), rem("past", ReminderRepeat.None, today.minusDays(3))),
        ))
        assertEquals(listOf("task:open"), p.map { it.key })
        assertNull(p.single().time) // a due date alone is an all-day event
    }

    @Test
    fun countdownsInvitationsAndOccasions() {
        val p = plan(
            DaydanData(countdowns = listOf(
                Countdown("g", "Trip", CountdownTarget.Gregorian(today.plusDays(7)), Repeat.NONE, null, "gold", T0),
                Countdown("b", "Birthday", CountdownTarget.Gregorian(LocalDate.of(1990, 3, 5)), Repeat.YEARLY, null, "gold", T0),
                Countdown("h", "Eid", CountdownTarget.Hijri(10, 1, null), Repeat.YEARLY, null, "gold", T0),
            )),
            invitations = listOf(ShareEvent("i", title = "Dinner", date = today.plusDays(3).toString(), time = "20:30"), ShareEvent("n", title = "No date")),
            occasions = listOf(Countdown("ghadir", "Ghadir", CountdownTarget.Hijri(12, 18, null), Repeat.YEARLY, null, "gold", T0)),
            types = WriteTypes(occasions = true),
        ).associateBy { it.key }
        assertEquals(today.plusDays(7), p.getValue("cd:g").date)
        assertEquals("FREQ=YEARLY", p.getValue("cd:b").rrule)
        assertEquals(LocalDate.of(1990, 3, 5), p.getValue("cd:b").date)
        assertTrue(p.keys.any { it.startsWith("cd:h@") })
        assertEquals(LocalTime.of(20, 30), p.getValue("inv:i").time)
        assertTrue(p.keys.none { it.startsWith("inv:n") })
        assertTrue(p.keys.any { it.startsWith("occ:ghadir@") })
    }

    @Test
    fun typeSwitchesLeaveTypesOut() {
        val data = DaydanData(tasks = listOf(Task("open", "x", false, today, null, T0, null)), reminders = listOf(rem("d", ReminderRepeat.Daily)))
        assertEquals(listOf("rem:d"), plan(data, types = WriteTypes(tasks = false)).map { it.key })
        assertTrue(plan(data, occasions = listOf(Countdown("o", "O", CountdownTarget.Hijri(1, 10, null), Repeat.YEARLY, null, "gold", T0))).none { it.key.startsWith("occ:") })
    }
}

class GoogleCalendarSyncTest {
    private val today = LocalDate.of(2026, 12, 13)

    private class FakeGateway : CalendarGateway {
        val events = LinkedHashMap<Long, Pair<Long, PlannedEvent?>>() // id -> (calendar, event); null event = not ours
        val foreign = HashMap<Long, FoundEvent>()
        var next = 100L
        var writes = 0
        override fun insert(calendarId: Long, e: PlannedEvent): Long? { writes++; return (next++).also { events[it] = calendarId to e } }
        override fun update(eventId: Long, e: PlannedEvent): Boolean { writes++; val c = events[eventId] ?: return false; events[eventId] = c.first to e; return true }
        override fun delete(eventId: Long): Boolean { writes++; return events.remove(eventId) != null }
        override fun marked(calendarId: Long): List<FoundEvent> =
            events.filter { it.value.first == calendarId && it.value.second != null }.map { (id, v) -> FoundEvent(id, v.second!!.title, v.second!!.date, v.second!!.time) }
    }

    private fun ev(key: String, title: String = key, date: LocalDate = today.plusDays(1), rrule: String? = null) =
        PlannedEvent(key, title, date, LocalTime.of(9, 0), rrule)

    @Test
    fun createsUpdatesAndDeletesOnlyThroughTheMapping() {
        val gw = FakeGateway()
        gw.events[1] = 7L to null // someone else's event in the target calendar
        var map = CalendarSync.reconcile(gw, 7, listOf(ev("a"), ev("b")), emptyMap(), today)
        assertEquals(setOf("a", "b"), map.keys)
        val writes = gw.writes
        map = CalendarSync.reconcile(gw, 7, listOf(ev("a"), ev("b")), map, today)
        assertEquals("unchanged items are not rewritten", writes, gw.writes)
        map = CalendarSync.reconcile(gw, 7, listOf(ev("a", title = "A2")), map, today)
        assertEquals(setOf("a"), map.keys)
        assertEquals("A2", gw.events.getValue(map.getValue("a").eventId).second!!.title)
        assertTrue("an event Daydan did not create survives", 1L in gw.events)
        assertEquals(2, gw.events.size)
    }

    @Test
    fun anEventDeletedInGoogleIsWrittenAgain() {
        val gw = FakeGateway()
        var map = CalendarSync.reconcile(gw, 7, listOf(ev("a")), emptyMap(), today)
        gw.events.clear()
        map = CalendarSync.reconcile(gw, 7, listOf(ev("a", title = "changed")), map, today)
        assertEquals("changed", gw.events.getValue(map.getValue("a").eventId).second!!.title)
    }

    @Test
    fun pastItemsAreForgottenNotDeleted() {
        val gw = FakeGateway()
        val map = CalendarSync.reconcile(gw, 7, listOf(ev("old", date = today.minusDays(2)), ev("soon"), ev("rule", date = today.minusYears(3), rrule = "FREQ=YEARLY")), emptyMap(), today)
        val after = CalendarSync.reconcile(gw, 7, emptyList(), map, today)
        assertTrue(after.isEmpty())
        assertTrue("a past one-time event stays in Google", map.getValue("old").eventId in gw.events)
        assertTrue(map.getValue("soon").eventId !in gw.events)
        assertTrue("a repeating event is removed", map.getValue("rule").eventId !in gw.events)
    }

    @Test
    fun afterRestoreMatchingEventsAreAdoptedAndDuplicatesRemoved() {
        val gw = FakeGateway()
        gw.insert(7, ev("a")); gw.insert(7, ev("a")) // the old phone's copy, twice
        gw.writes = 0
        val map = CalendarSync.reconcile(gw, 7, listOf(ev("a")), emptyMap(), today)
        assertEquals(1, gw.events.size)
        assertEquals(gw.events.keys.single(), map.getValue("a").eventId)
    }

    @Test
    fun descriptionCarriesTheMarker() {
        assertTrue(ev("a").description.endsWith(MARKER))
        assertEquals(Mapped(5, "h", null), Mapped.parse(Mapped(5, "h", null).encode()))
        assertEquals(Mapped(5, "h", today), Mapped.parse(Mapped(5, "h", today).encode()))
    }
}
