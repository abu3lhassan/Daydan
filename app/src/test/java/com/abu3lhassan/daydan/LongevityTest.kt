package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.astro.MoonPhase
import com.abu3lhassan.daydan.astro.Prayer
import com.abu3lhassan.daydan.astro.PrayerTimes
import com.abu3lhassan.daydan.calendar.HijriEngine
import com.abu3lhassan.daydan.calendar.HijriYmd
import com.abu3lhassan.daydan.calendar.UmmAlQuraSource
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.countdown.CountdownMath
import com.abu3lhassan.daydan.countdown.CountdownTarget
import com.abu3lhassan.daydan.countdown.Repeat
import com.abu3lhassan.daydan.reminders.NextFire
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.ReminderRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** Nothing in the date, prayer or reminder logic may stop working after a year or two: every check runs decades ahead. */
class LongevityTest {
    /** Tabular (arithmetic) Islamic calendar: defined for any year, so it stands in for Umm al-Qura far ahead. */
    private object Tabular : UmmAlQuraSource {
        private val epoch = LocalDate.of(622, 7, 16).toEpochDay() // 1 Muharram 1 AH (civil, arithmetic)
        private fun daysBefore(y: Int, m: Int) = (y - 1) * 354L + Math.floorDiv(3L + 11L * y, 30L) + ((m - 1) * 29.5).let { Math.ceil(it).toLong() }
        override fun toGregorian(ymd: HijriYmd): LocalDate = LocalDate.ofEpochDay(epoch + daysBefore(ymd.year, ymd.month) + ymd.day - 1)
        override fun toHijri(date: LocalDate): HijriYmd {
            val n = date.toEpochDay() - epoch
            var y = ((30 * n + 10646) / 10631).toInt()
            while (daysBefore(y + 1, 1) <= n) y++
            while (daysBefore(y, 1) > n) y--
            var m = 12
            while (m > 1 && daysBefore(y, m) > n) m--
            return HijriYmd(y, m, (n - daysBefore(y, m) + 1).toInt())
        }
    }

    private val engine = HijriEngine(emptyList(), Tabular)
    private val riyadh = ZoneId.of("Asia/Riyadh")
    private val bahrain = ZoneId.of("Asia/Bahrain")

    @Test fun hijriDatesWorkFor75Years() {
        var d = LocalDate.of(2026, 1, 1)
        while (d.year < 2101) {
            val h = engine.resolve(d)
            assertTrue("$d -> $h", h.month in 1..12 && h.day in 1..30 && h.year in 1447..1530)
            assertEquals(d, engine.gregorianFor(h.year, h.month, h.day))
            d = d.plusDays(17)
        }
    }

    @Test fun prayerTimesStayOrderedThroughTheCentury() {
        for (year in listOf(2026, 2030, 2045, 2060, 2075, 2099)) for (month in 1..12) {
            for ((lat, lon, zone) in listOf(Triple(26.5622, 49.9406, riyadh), Triple(26.2235, 50.5876, bahrain))) {
                val t = PrayerTimes.forDay(LocalDate.of(year, month, 15), lat, lon, zone)
                val order = listOf(Prayer.Fajr, Prayer.Sunrise, Prayer.Dhuhr, Prayer.Sunset, Prayer.Maghrib, Prayer.Midnight).map { t.getValue(it) }
                assertTrue("$year-$month $order", order.zipWithNext().all { (a, b) -> a.isBefore(b) })
            }
        }
    }

    @Test fun hijriCountdownsKeepFindingTheNextYear() {
        val c = Countdown("c", "Eid", CountdownTarget.Hijri(10, 1, null), Repeat.YEARLY, null, "gold", Instant.EPOCH)
        for (year in 2026..2095 step 3) {
            val today = LocalDate.of(year, 7, 1)
            val next = CountdownMath.nextDate(c, today, today, engine)
            assertNotNull("$year", next)
            assertTrue("$year -> $next", !next!!.isBefore(today) && next.isBefore(today.plusDays(356)))
        }
    }

    @Test fun repeatingRemindersFireAcrossYearsAndDecades() {
        val reps = listOf(ReminderRepeat.Daily, ReminderRepeat.Weekly(setOf(DayOfWeek.FRIDAY)), ReminderRepeat.Monthly(31),
            ReminderRepeat.HijriMonthly(setOf(30)), ReminderRepeat.HijriYearly(1, 10))
        for (rep in reps) for (year in listOf(2027, 2049, 2070, 2099)) {
            val now = ZonedDateTime.of(year, 12, 31, 23, 30, 0, 0, riyadh)
            val r = Reminder("r", "x", LocalTime.of(6, 0), null, rep, true, null)
            val next = NextFire.nextFire(r, now, riyadh, engine)
            assertNotNull("$rep $year", next)
            assertTrue("$rep $year $next", next!!.isAfter(now) && next.isBefore(now.plusDays(400)))
        }
    }

    @Test fun moonPhaseStaysWithinItsCycleDecadesAhead() {
        for (year in listOf(2030, 2060, 2099)) {
            val t = ZonedDateTime.of(year, 3, 1, 0, 0, 0, 0, riyadh).toInstant()
            val m = MoonPhase.at(t)
            assertTrue(m.ageDays in 0.0..MoonPhase.SYNODIC && m.illumination in 0.0..1.0)
            assertTrue(MoonPhase.nextNew(t).isAfter(t) && MoonPhase.nextFull(t).isAfter(t))
        }
    }
}
