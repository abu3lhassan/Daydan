package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.astro.Prayer
import com.abu3lhassan.daydan.astro.PrayerTimes
import com.abu3lhassan.daydan.settings.CITIES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

/**
 * Every minute the app shows, against the Qatif Astronomy Society calendar for 1447 (qasweb.org/files/calendars/1447.pdf),
 * for the bundled Qatif entry, which sits on the society's observatory (26°33'44"N 49°56'26"E, UTC+3).
 * Fitted over all 355 days (the calendar starts on 27 June 2025): fajr 15.5°, astronomical dawn 18°, maghrib 4°,
 * horizon -0.96°, the sun taken at the moment of each time, rounded to the nearest minute.
 * Over the whole year every time is within a minute of the print, and 342 to 349 days of 355 match it exactly
 * (dhuhr 323). Seven days spread over the year are pinned here.
 */
class QatifCalendarTest {
    private val qatif = CITIES.first { it.en == "Qatif" }
    private val lat = qatif.lat
    private val lon = qatif.lon
    private val zone = ZoneId.of("Asia/Riyadh")

    // date, astronomical dawn, fajr, sunrise, dhuhr, asr, sunset, maghrib, midnight (as printed, 12-hour)
    private val rows = listOf(
        "2025-06-27 3:18 3:32 4:49 11:43 3:10 6:38 6:53 11:05",
        "2025-08-26 3:57 4:09 5:17 11:42 3:13 6:07 6:21 11:08",
        "2025-10-25 4:27 4:39 5:45 11:24 2:38 5:04 5:18 10:51",
        "2025-12-15 4:58 5:10 6:20 11:35 2:31 4:51 5:06 11:01",
        "2026-02-22 4:53 5:04 6:10 11:54 3:10 5:38 5:52 11:21",
        "2026-04-23 3:48 4:00 5:09 11:39 3:10 6:09 6:23 11:04",
        "2026-06-16 3:16 3:30 4:46 11:41 3:07 6:36 6:51 11:03",
    )
    private val columns = listOf(Prayer.AstronomicalDawn, Prayer.Fajr, Prayer.Sunrise, Prayer.Dhuhr, Prayer.Asr,
        Prayer.Sunset, Prayer.Maghrib, Prayer.Midnight)

    @Test fun shownMinutesMatchThePrintedCalendar() {
        val misses = ArrayList<String>()
        var exact = 0; var cells = 0
        for (row in rows) {
            val parts = row.split(' ')
            val date = LocalDate.parse(parts[0])
            val t = PrayerTimes.forDay(date, lat, lon, zone)
            columns.forEachIndexed { i, p ->
                var want = LocalTime.parse(parts[i + 1].padStart(5, '0'))
                // 12-hour print: asr, sunset, maghrib and midnight are afternoon or night
                if (p in setOf(Prayer.Asr, Prayer.Sunset, Prayer.Maghrib, Prayer.Midnight) && want.hour < 12) want = want.plusHours(12)
                val got = t.getValue(p).toLocalTime()
                assertEquals("$date $p is on the minute", 0, got.second)
                val diff = abs(Duration.between(want, got).toMinutes())
                cells++
                if (diff == 0L) exact++
                if (diff > 1) misses += "$date $p got $got want $want"
            }
        }
        assertTrue(misses.joinToString("\n"), misses.isEmpty())
        assertTrue("exact $exact of $cells", exact * 10 >= cells * 9)
    }
}
