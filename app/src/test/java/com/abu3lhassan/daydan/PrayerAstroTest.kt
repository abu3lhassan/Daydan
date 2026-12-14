package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.astro.MoonPhase
import com.abu3lhassan.daydan.astro.Prayer
import com.abu3lhassan.daydan.astro.PrayerTimes
import com.abu3lhassan.daydan.astro.Qibla
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class PrayerAstroTest {
    private val riyadh = ZoneId.of("Asia/Riyadh")
    private val qatif = 26.56 to 50.01

    @Test fun jafariDayIsInOrder() {
        val d = PrayerTimes.forDay(LocalDate.of(2026, 12, 13), qatif.first, qatif.second, riyadh)
        val order = listOf(Prayer.Fajr, Prayer.Sunrise, Prayer.Dhuhr, Prayer.Sunset, Prayer.Maghrib, Prayer.Midnight)
        val times = order.map { d.getValue(it) }
        times.zipWithNext().forEach { (a, b) -> assertTrue("$a before $b", a.isBefore(b)) }
    }

    @Test fun qatifDecemberTimesArePlausible() {
        val d = PrayerTimes.forDay(LocalDate.of(2026, 12, 13), qatif.first, qatif.second, riyadh)
        fun t(p: Prayer) = d.getValue(p).toLocalTime()
        // solar noon at 50.01 E in mid December is about 11:34 local
        assertTrue(t(Prayer.Dhuhr) in LocalTime.of(11, 30)..LocalTime.of(11, 40))
        assertTrue(t(Prayer.Fajr) in LocalTime.of(4, 55)..LocalTime.of(5, 15))
        assertTrue(t(Prayer.Sunrise) in LocalTime.of(6, 5)..LocalTime.of(6, 25))
        // maghrib is the 4 degree point after sunset: roughly a quarter hour later
        val gap = java.time.Duration.between(d.getValue(Prayer.Sunset), d.getValue(Prayer.Maghrib)).toMinutes()
        assertTrue("gap $gap", gap in 12..22)
    }

    @Test fun midnightIsHalfwayFromSunsetToNextFajr() {
        val day = LocalDate.of(2026, 6, 1)
        val d = PrayerTimes.forDay(day, qatif.first, qatif.second, riyadh)
        val nextFajr = PrayerTimes.forDay(day.plusDays(1), qatif.first, qatif.second, riyadh).getValue(Prayer.Fajr)
        val half = java.time.Duration.between(d.getValue(Prayer.Sunset), nextFajr).dividedBy(2)
        // times are kept to the minute, so midnight may sit up to a minute from the exact halfway point
        assertEquals(d.getValue(Prayer.Sunset).plus(half).toEpochSecond().toDouble(), d.getValue(Prayer.Midnight).toEpochSecond().toDouble(), 60.0)
    }

    @Test fun highLatitudeSummerStillHasFajr() {
        // London in June: the sun never reaches -16 degrees, a fallback time is used
        val d = PrayerTimes.forDay(LocalDate.of(2026, 6, 21), 51.51, -0.13, ZoneId.of("Europe/London"))
        assertTrue(d.getValue(Prayer.Fajr).isBefore(d.getValue(Prayer.Sunrise)))
    }

    @Test fun nextPrayerSkipsPastTimes() {
        val now = ZonedDateTime.of(2026, 12, 13, 12, 0, 0, 0, riyadh)
        val (p, at) = PrayerTimes.next(now, qatif.first, qatif.second, setOf(Prayer.Fajr, Prayer.Dhuhr, Prayer.Maghrib))
        assertEquals(Prayer.Maghrib, p)
        assertTrue(at.isAfter(now))
        val late = ZonedDateTime.of(2026, 12, 13, 23, 0, 0, 0, riyadh)
        assertEquals(Prayer.Fajr, PrayerTimes.next(late, qatif.first, qatif.second, setOf(Prayer.Fajr, Prayer.Dhuhr, Prayer.Maghrib)).first)
    }

    @Test fun qiblaBearings() {
        assertEquals(119.0, Qibla.bearing(51.51, -0.13), 1.0)      // London
        assertTrue(Qibla.bearing(qatif.first, qatif.second) in 235.0..255.0)
        assertTrue(Qibla.bearing(32.00, 44.34) in 190.0..205.0)     // Najaf: south, a little west
    }

    @Test fun moonPhaseAroundKnownNewMoon() {
        val newMoon = Instant.parse("2000-01-06T18:14:00Z")
        assertTrue(MoonPhase.at(newMoon).illumination < 0.01)
        val full = MoonPhase.at(newMoon.plusSeconds((14.77 * 86400).toLong()))
        assertTrue(full.illumination > 0.99)
        assertTrue(MoonPhase.at(newMoon.plusSeconds(7 * 86400)).waxing)
    }
}

class CountdownWeeksTest {
    @Test fun weeksFromTwoWeeksOut() {
        assertEquals(null, com.abu3lhassan.daydan.countdown.CountdownMath.weeks(13))
        assertEquals(2L to 0L, com.abu3lhassan.daydan.countdown.CountdownMath.weeks(14))
        assertEquals(6L to 4L, com.abu3lhassan.daydan.countdown.CountdownMath.weeks(46))
    }
}
