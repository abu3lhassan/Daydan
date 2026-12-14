package com.abu3lhassan.daydan

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import com.abu3lhassan.daydan.astro.Solar
import com.abu3lhassan.daydan.calendar.MonthGrids
import com.abu3lhassan.daydan.core.JsonTree
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.countdown.CountdownMath
import com.abu3lhassan.daydan.countdown.CountdownTarget
import com.abu3lhassan.daydan.countdown.Repeat
import com.abu3lhassan.daydan.notes.Note
import com.abu3lhassan.daydan.notes.Notes
import com.abu3lhassan.daydan.reminders.NextFire
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.ReminderRepeat
import com.abu3lhassan.daydan.shell.DaydanTab
import com.abu3lhassan.daydan.shell.TabNavState
import com.abu3lhassan.daydan.tasks.Task
import com.abu3lhassan.daydan.tasks.Tasks
import com.abu3lhassan.daydan.today.TodayAggregate
import com.abu3lhassan.daydan.today.TodayItem
import com.abu3lhassan.daydan.today.TodayKind
import com.abu3lhassan.daydan.ui.motion.Motion
import com.abu3lhassan.daydan.ui.motion.MotionToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class SolarTest {
    /**
     * Reference maghrib times (sun 4 degrees below the horizon) from an independent implementation of the
     * NOAA Solar Calculator algorithm (Meeus series), run once on 2026-12-13 outside the app.
     */
    private val cases = listOf(
        Triple("Khobar", doubleArrayOf(26.28, 50.21), listOf("Asia/Riyadh", "2026-06-21", "18:50:35", "2026-12-21", "17:07:34")),
        Triple("Najaf", doubleArrayOf(32.00, 44.34), listOf("Asia/Baghdad", "2026-06-21", "19:29:02", "2026-12-21", "17:19:00")),
        Triple("Qum", doubleArrayOf(34.64, 50.88), listOf("Asia/Tehran", "2026-06-21", "19:40:38", "2026-12-21", "17:16:47")),
        Triple("London", doubleArrayOf(51.51, -0.13), listOf("Europe/London", "2026-06-21", "21:49:53", "2026-12-21", "16:18:35")),
    )

    @Test fun maghribWithinOneMinuteInFourPlacesAndTwoSeasons() {
        for ((name, ll, v) in cases) {
            val zone = ZoneId.of(v[0])
            for (i in listOf(1, 3)) {
                val got = Solar.maghrib(LocalDate.parse(v[i]), ll[0], ll[1], zone)!!.toLocalTime()
                val diff = Duration.between(LocalTime.parse(v[i + 1]), got).abs()
                assertTrue("$name ${v[i]}: $got vs ${v[i + 1]}", diff.seconds <= 60)
            }
        }
    }

    @Test fun highLatitudeFallsBackToSunsetPlus17Minutes() {
        val date = LocalDate.of(2026, 6, 21)
        val zone = ZoneId.of("Europe/Oslo")
        assertNull(Solar.timeAtAltitude(date, 64.0, 10.0, zone, -4.0, rising = false))
        val sunset = Solar.sunset(date, 64.0, 10.0, zone)!!
        assertEquals(sunset.plusMinutes(17), Solar.maghrib(date, 64.0, 10.0, zone))
    }
}

class NextFireTest {
    private val zone = ZoneId.of("Asia/Riyadh")
    private fun now(s: String) = ZonedDateTime.of(java.time.LocalDateTime.parse(s), zone)
    private fun rem(repeat: ReminderRepeat, time: String = "09:00", date: LocalDate? = null, enabled: Boolean = true) =
        Reminder("r", "t", LocalTime.parse(time), date, repeat, enabled, null)
    private val e = engine(row(1448, 7, LocalDate.parse("2026-12-10")), row(1448, 8, LocalDate.parse("2027-01-08")))

    @Test fun oneOff() {
        val r = rem(ReminderRepeat.None, date = LocalDate.parse("2026-12-14"))
        assertEquals(now("2026-12-14T09:00"), NextFire.nextFire(r, now("2026-12-13T10:00"), zone, e))
        assertNull(NextFire.nextFire(r, now("2026-12-14T09:00"), zone, e))
        assertNull(NextFire.nextFire(r.copy(enabled = false), now("2026-12-13T10:00"), zone, e))
    }

    @Test fun daily() {
        val r = rem(ReminderRepeat.Daily)
        assertEquals(now("2026-12-13T09:00"), NextFire.nextFire(r, now("2026-12-13T08:59"), zone, e))
        assertEquals(now("2026-12-14T09:00"), NextFire.nextFire(r, now("2026-12-13T09:00"), zone, e))
    }

    @Test fun weeklyOnChosenDays() {
        val r = rem(ReminderRepeat.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)))
        // 2026-12-13 is a Sunday
        assertEquals(now("2026-12-14T09:00"), NextFire.nextFire(r, now("2026-12-13T12:00"), zone, e))
        assertEquals(now("2026-12-17T09:00"), NextFire.nextFire(r, now("2026-12-14T09:30"), zone, e))
        assertNull(NextFire.nextFire(rem(ReminderRepeat.Weekly(emptySet())), now("2026-12-13T12:00"), zone, e))
    }

    @Test fun monthly31stFallsOnTheLastDayOfShortMonths() {
        val r = rem(ReminderRepeat.Monthly(31))
        assertEquals(now("2027-02-28T09:00"), NextFire.nextFire(r, now("2027-02-01T00:00"), zone, e))
        assertEquals(now("2027-03-31T09:00"), NextFire.nextFire(r, now("2027-02-28T10:00"), zone, e))
        assertEquals(now("2026-11-30T09:00"), NextFire.nextFire(r, now("2026-11-10T00:00"), zone, e))
    }

    @Test fun dstGapMovesForward() {
        val ny = ZoneId.of("America/New_York")
        val r = Reminder("r", "t", LocalTime.of(2, 30), null, ReminderRepeat.Daily, true, null)
        val got = NextFire.nextFire(r, ZonedDateTime.of(2027, 3, 14, 0, 0, 0, 0, ny), ny, e)!!
        assertEquals(LocalDate.of(2027, 3, 14), got.toLocalDate())
        assertEquals(3, got.hour) // 02:30 does not exist that night
    }

    @Test fun hijriMonthlyOnSeveralDays() {
        // 1448/7 starts 2026-12-10: 13th = 2026-12-22, 14th = 2026-12-23, 15th = 2026-12-24
        val r = rem(ReminderRepeat.HijriMonthly(setOf(13, 14, 15)))
        assertEquals(now("2026-12-22T09:00"), NextFire.nextFire(r, now("2026-12-13T10:00"), zone, e))
        assertEquals(now("2026-12-24T09:00"), NextFire.nextFire(r, now("2026-12-23T09:00"), zone, e))
        // after the 15th: 13th of 1448/8 (starts 2027-01-08) = 2027-01-20
        assertEquals(now("2027-01-20T09:00"), NextFire.nextFire(r, now("2026-12-24T10:00"), zone, e))
    }

    @Test fun hijriDay30SkipsA29DayMonth() {
        // 1448/7 has 29 days in this table, so its 30th is skipped; next 30th is in 1448/8 (estimated, 30 days)
        val r = rem(ReminderRepeat.HijriMonthly(setOf(30)))
        val got = NextFire.nextFire(r, now("2026-12-13T10:00"), zone, e)!!
        assertEquals(e.gregorianFor(1448, 8, 30) ?: e.gregorianFor(1448, 9, 30), got.toLocalDate())
        assertTrue(got.toLocalDate().isAfter(LocalDate.parse("2027-01-07")))
    }

    @Test fun hijriYearly() {
        val r = rem(ReminderRepeat.HijriYearly(7, 13))
        assertEquals(now("2026-12-22T09:00"), NextFire.nextFire(r, now("2026-12-13T10:00"), zone, e))
        val next = NextFire.nextFire(r, now("2026-12-22T10:00"), zone, e)!!
        assertTrue(next.toLocalDate().isAfter(LocalDate.parse("2027-11-01")))
    }

    @Test fun aTableEditMovesTheNextFire() {
        val r = rem(ReminderRepeat.HijriYearly(7, 13))
        val moved = engine(row(1448, 7, LocalDate.parse("2026-12-11")))
        assertEquals(now("2026-12-23T09:00"), NextFire.nextFire(r, now("2026-12-13T10:00"), zone, moved))
    }
}

class CountdownMathTest {
    private val e = engine(row(1448, 7, LocalDate.parse("2026-12-10")))
    private fun cd(t: CountdownTarget, repeat: Repeat = Repeat.YEARLY) = Countdown("c", "t", t, repeat, null, "gold", T0)

    @Test fun gregorianOnceAndYearly() {
        val today = LocalDate.parse("2026-12-13")
        assertEquals(18L, CountdownMath.daysLeft(cd(CountdownTarget.Gregorian(LocalDate.parse("2026-12-31")), Repeat.NONE), today, today, e))
        assertNull(CountdownMath.daysLeft(cd(CountdownTarget.Gregorian(LocalDate.parse("2026-12-01")), Repeat.NONE), today, today, e))
        assertEquals(LocalDate.parse("2027-12-01"), CountdownMath.nextDate(cd(CountdownTarget.Gregorian(LocalDate.parse("2020-12-01"))), today, today, e))
        assertEquals(0L, CountdownMath.daysLeft(cd(CountdownTarget.Gregorian(LocalDate.parse("2020-12-13"))), today, today, e))
        // 29 February on a non-leap year
        assertEquals(LocalDate.parse("2027-02-28"), CountdownMath.nextDate(cd(CountdownTarget.Gregorian(LocalDate.parse("2024-02-29"))), today, today, e))
    }

    @Test fun hijriYearlyRollsOver() {
        val today = LocalDate.parse("2026-12-25") // 1448/7/16
        val c = cd(CountdownTarget.Hijri(7, 13, null))
        val next = CountdownMath.nextDate(c, today, today, e)!!
        assertTrue(next.isAfter(LocalDate.parse("2027-11-01")))
        assertEquals(LocalDate.parse("2026-12-22"), CountdownMath.nextDate(c, LocalDate.parse("2026-12-20"), LocalDate.parse("2026-12-20"), e))
    }

    @Test fun hijriCountsFromTheMaghribBoundary() {
        val c = cd(CountdownTarget.Hijri(7, 13, null)) // 2026-12-22
        // the evening of 2026-12-21, after maghrib: the Hijri day of the target has begun
        assertEquals(0L, CountdownMath.daysLeft(c, LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-22"), e))
        assertEquals(1L, CountdownMath.daysLeft(c, LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-21"), e))
    }

    @Test fun nearestMergesUserRowsAndStarredOccasions() {
        val today = LocalDate.parse("2026-12-13")
        val rows = listOf(cd(CountdownTarget.Gregorian(LocalDate.parse("2027-03-01")), Repeat.NONE).copy(id = "u", title = "Trip"))
        val starred = listOf(cd(CountdownTarget.Hijri(7, 13, null)).copy(id = "occ", title = "Occasion"))
        val list = CountdownMath.upcoming(rows, starred, today, today, e)
        assertEquals(listOf("occ", "u"), list.map { it.id })
        assertTrue(list.first().fromOccasion)
    }
}

class GridAndTodayTest {
    @Test fun gridHasTheMonthLengthAndAlignsWeekdays() {
        val e = engine(row(1448, 7, LocalDate.parse("2026-12-10")), row(1448, 8, LocalDate.parse("2027-01-08")))
        val g29 = MonthGrids.build(e, 1448, 7, DayOfWeek.SATURDAY)
        assertEquals(29, g29.days.size)
        assertEquals(0, g29.cells.size % 7)
        // 2026-12-10 is a Thursday: Sat, Sun, Mon, Tue, Wed empty
        assertEquals(5, g29.cells.indexOfFirst { it != null })
        val e30 = engine(row(1448, 7, LocalDate.parse("2026-12-10")), row(1448, 8, LocalDate.parse("2027-01-09")))
        assertEquals(30, MonthGrids.build(e30, 1448, 7, DayOfWeek.SUNDAY).days.size)
        assertEquals(4, MonthGrids.build(e30, 1448, 7, DayOfWeek.SUNDAY).cells.indexOfFirst { it != null })
    }

    @Test fun dotsAggregateFromAllSources() {
        val e = engine(row(1448, 7, LocalDate.parse("2026-12-10")))
        val g = MonthGrids.build(e, 1448, 7, DayOfWeek.SATURDAY)
        val dots = MonthGrids.dots(g, setOf(LocalDate.parse("2026-12-11")), setOf(LocalDate.parse("2026-12-20"), LocalDate.parse("2030-01-01")))
        assertEquals(setOf(LocalDate.parse("2026-12-11"), LocalDate.parse("2026-12-20")), dots)
    }

    @Test fun todayOrdersOverdueThenTimeThenDueTasks() {
        val today = LocalDate.parse("2026-12-13")
        fun task(id: String, due: String?, done: Boolean = false) = Task(id, id, done, due?.let(LocalDate::parse), null, T0, null)
        val list = TodayAggregate.build(
            today,
            listOf(task("due", "2026-12-13"), task("old", "2026-12-10"), task("older", "2026-12-01"), task("doneOld", "2026-12-01", true), task("later", "2026-12-20")),
            listOf(
                TodayItem(TodayKind.INVITATION, "inv", "Majlis", LocalTime.of(20, 0)),
                TodayItem(TodayKind.REMINDER, "rem", "Dentist", LocalTime.of(16, 30)),
            ),
            listOf(TodayItem(TodayKind.ALL_DAY, "g", "Holiday", null)),
        )
        assertEquals(listOf("older", "old", "g", "rem", "inv", "due"), list.map { it.id })
    }

    @Test fun pinnedNotesOnly() {
        val notes = listOf(Note("a", "a", "", "paper", true, T0), Note("b", "b", "", "paper", false, T0))
        assertEquals(listOf("a"), TodayAggregate.pinned(notes).map { it.id })
    }
}

class SmallModelsTest {
    @Test fun tabsKeepTheirOwnStacks() {
        var s = TabNavState().push("settings")
        s = s.select(DaydanTab.Notes).push("note:1")
        s = s.select(DaydanTab.Today)
        assertEquals(listOf("settings"), s.stack())
        s = s.select(DaydanTab.Notes)
        assertEquals("note:1", s.top)
        // re-tapping the active tab pops to its root
        s = s.select(DaydanTab.Notes)
        assertTrue(s.stack().isEmpty())
        assertEquals(listOf("settings"), s.stack(DaydanTab.Today))
        assertEquals(s, TabNavState.decode(s.encode()))
    }

    @Test fun backPopsThenGoesToTodayThenExits() {
        var s: TabNavState? = TabNavState().select(DaydanTab.Calendar).push("day:2026-12-13")
        s = s!!.back(); assertEquals(DaydanTab.Calendar, s!!.current)
        s = s.back(); assertEquals(DaydanTab.Today, s!!.current)
        assertNull(s.back())
    }

    @Test fun motionTokensAndReducedMotion() {
        assertEquals(listOf(100, 200, 150, 300, 450), MotionToken.entries.map { it.durationMs })
        val spec = Motion.spec<Float>(MotionToken.Short, reduced = false) as TweenSpec<Float>
        assertEquals(200, spec.durationMillis)
        assertEquals(Motion.EmphasizedDecelerate, spec.easing)
        assertTrue(Motion.spec<Float>(MotionToken.Long, reduced = true) is SnapSpec<Float>)
        assertTrue(Motion.springSpec<Float>(reduced = true) is SnapSpec<Float>)
        assertTrue(MotionToken.entries.all { it.durationMs <= Motion.MAX_MS })
    }

    @Test fun notesSearchIgnoresCaseMarksAndHamza() {
        val notes = listOf(
            Note("1", "قائمة أغراض", "حليب", "paper", false, T0),
            Note("2", "Recipe", "Add SALT", "paper", true, T0),
        )
        assertEquals(listOf("1"), Notes.search(notes, "اغراض").map { it.id })
        assertEquals(listOf("2"), Notes.search(notes, "salt").map { it.id })
        assertEquals(listOf("2", "1"), Notes.search(notes, "").map { it.id })
    }

    @Test fun tasksDoneAndClear() {
        val list = listOf(Task("a", "a", false, null, null, T0, null), Task("b", "b", false, null, null, T0, null))
        val done = Tasks.setDone(list, "a", true, T0)
        assertEquals(listOf("b"), Tasks.open(done).map { it.id })
        assertEquals(listOf("a"), Tasks.done(done).map { it.id })
        assertEquals(listOf("b"), Tasks.clearDone(done).map { it.id })
    }

    @Test fun jsonTreeRoundTrip() {
        val value = mapOf("a" to 1L, "b" to listOf("x", true, null), "c" to mapOf("d" to "دَيْدَن \"q\""))
        assertEquals(value, JsonTree.parse(JsonTree.stringify(value)))
    }
}
