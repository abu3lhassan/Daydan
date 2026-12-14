package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.calendar.MonthStart
import com.abu3lhassan.daydan.calendar.MonthStartStatus
import com.abu3lhassan.daydan.calendar.QasCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class QasCalendarSyncTest {
    private val now = Instant.parse("2026-12-14T00:00:00Z")

    /** One month sheet as the society lays it out: conjunction date in row 7, day "01" with "MM/DD" in row 12. */
    private fun sheet(conjunction: String, firstDay: String) = mapOf(
        (3 to 10) to "شهر محرم",
        (7 to 1) to conjunction,
        (10 to 2) to "تقويم\nالجمعية", (10 to 4) to "التقويم\nالميلادي",
        (12 to 2) to "01", (12 to 4) to firstDay,
        (13 to 2) to "02", (13 to 4) to "x",
    )

    @Test fun readsDayOneOfEachMonthSheet() {
        val starts = QasCalendar.starts(1448, listOf(
            "محرم" to sheet("2026/06/15", "06/17"),
            "صفر" to sheet("2026/07/14", "07/16"),
            "ملحق" to mapOf((0 to 0) to "notes"),
        ))
        assertEquals(listOf(Triple(1448, 1, LocalDate.of(2026, 6, 17)), Triple(1448, 2, LocalDate.of(2026, 7, 16))), starts)
    }

    @Test fun yearRollsOverWhenTheMonthStartsInJanuary() {
        val starts = QasCalendar.starts(1448, listOf("رجب" to sheet("2026/12/31", "01/02")))
        assertEquals(LocalDate.of(2027, 1, 2), starts.single().third)
    }

    @Test fun aSheetThatDoesNotLookRightIsSkipped() {
        assertTrue(QasCalendar.starts(1448, listOf("محرم" to mapOf((12 to 2) to "01", (12 to 4) to "junk"))).isEmpty())
    }

    @Test fun expectedRowsFillAndRefreshButNeverReplaceAConfirmedMonth() {
        val confirmed = MonthStart(1448, 7, LocalDate.of(2026, 12, 11), MonthStartStatus.CONFIRMED, now)
        val oldGuess = MonthStart(1448, 8, LocalDate.of(2027, 1, 11), MonthStartStatus.EXPECTED, now)
        val (merged, _) = QasCalendar.merge(listOf(confirmed, oldGuess), listOf(
            Triple(1448, 7, LocalDate.of(2026, 12, 10)),   // the person's own answer stays
            Triple(1448, 8, LocalDate.of(2027, 1, 9)),     // a fresher expectation replaces the old one
            Triple(1448, 9, LocalDate.of(2027, 2, 8)),     // a new month is added
        ), now)
        assertEquals(LocalDate.of(2026, 12, 11), merged.first { it.hijriMonth == 7 }.startDate)
        assertEquals(MonthStartStatus.CONFIRMED, merged.first { it.hijriMonth == 7 }.status)
        assertEquals(LocalDate.of(2027, 1, 9), merged.first { it.hijriMonth == 8 }.startDate)
        assertEquals(MonthStartStatus.EXPECTED, merged.first { it.hijriMonth == 9 }.status)
    }

    @Test fun anExpectationThatBreaksTheTableIsLeftOut() {
        val confirmed = MonthStart(1448, 7, LocalDate.of(2026, 12, 11), MonthStartStatus.CONFIRMED, now)
        // 26 days after a confirmed start cannot be the next month
        val (merged, _) = QasCalendar.merge(listOf(confirmed), listOf(Triple(1448, 8, LocalDate.of(2027, 1, 6))), now)
        assertNull(merged.firstOrNull { it.hijriMonth == 8 })
    }

    @Test fun monthsThatDoNotFitAConfirmedMonthAreCountedNotHidden() {
        // confirmed one day before the society: its Rajab, Sha'ban and Ramadan cannot be used as published
        val confirmed = MonthStart(1448, 7, LocalDate.of(2026, 12, 10), MonthStartStatus.CONFIRMED, now)
        val (merged, skipped) = QasCalendar.merge(listOf(confirmed), listOf(
            Triple(1448, 7, LocalDate.of(2026, 12, 11)),
            Triple(1448, 8, LocalDate.of(2027, 1, 10)),
            Triple(1448, 9, LocalDate.of(2027, 2, 9)),
            Triple(1448, 10, LocalDate.of(2027, 3, 10)),
        ), now)
        assertEquals(3, skipped)
        assertEquals(listOf(7, 10), merged.map { it.hijriMonth })
    }

    @Test fun fileUrlForEachYear() {
        assertEquals("https://qasweb.org/files/calendars/1449.xls", QasCalendar.url(1449))
    }
}
