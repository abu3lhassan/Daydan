package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.calendar.Crescent
import com.abu3lhassan.daydan.calendar.DateSource
import com.abu3lhassan.daydan.calendar.FirstLaunch
import com.abu3lhassan.daydan.calendar.MonthStartRules
import com.abu3lhassan.daydan.calendar.MonthStartStatus
import com.abu3lhassan.daydan.calendar.TableError
import com.abu3lhassan.daydan.calendar.effectiveDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class HijriEngineTest {
    private val d = { s: String -> LocalDate.parse(s) }

    // fake UQ: 1448/6 starts 2026-11-10 (29 days), 1448/7 starts 2026-12-09 (30 days), 1448/8 starts 2027-01-08

    @Test fun duplicateMonthIsRejected() {
        assertEquals(TableError.DUPLICATE, MonthStartRules.validate(listOf(row(1448, 7, d("2026-12-10")), row(1448, 7, d("2026-12-11")))))
    }

    @Test fun laterMonthStartingEarlierIsRejected() {
        assertEquals(TableError.ORDER, MonthStartRules.validate(listOf(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2026-12-01")))))
    }

    @Test fun neighboursMustBe29Or30DaysApart() {
        assertNull(MonthStartRules.validate(listOf(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-08")))))
        assertNull(MonthStartRules.validate(listOf(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-09")))))
        assertEquals(TableError.GAP, MonthStartRules.validate(listOf(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-07")))))
        assertEquals(TableError.GAP, MonthStartRules.validate(listOf(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-10")))))
        // two months apart: 58..60 days
        assertEquals(TableError.GAP, MonthStartRules.validate(listOf(row(1448, 7, d("2026-12-10")), row(1448, 9, d("2027-02-10")))))
    }

    @Test fun rejectedUpsertLeavesTableUnchanged() {
        val table = listOf(row(1448, 7, d("2026-12-10")))
        val (after, error) = MonthStartRules.upsert(table, row(1448, 8, d("2027-01-20")))
        assertEquals(TableError.GAP, error)
        assertEquals(table, after)
    }

    @Test fun resolveInsideARow() {
        val e = engine(row(1448, 7, d("2026-12-10")))
        val h = e.resolve(d("2026-12-20"))
        assertEquals(listOf(1448, 7, 11), listOf(h.year, h.month, h.day))
        assertEquals(DateSource.TABLE, h.source)
        assertEquals(MonthStartStatus.CONFIRMED, h.rowStatus)
    }

    @Test fun lastDay29And30FollowTheNextRow() {
        val e29 = engine(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-08")))
        assertEquals(29, e29.resolve(d("2027-01-07")).day)
        assertEquals(listOf(8, 1), e29.resolve(d("2027-01-08")).let { listOf(it.month, it.day) })
        assertEquals(29, e29.monthLength(1448, 7))
        val e30 = engine(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-09")))
        assertEquals(30, e30.resolve(d("2027-01-08")).day)
        assertEquals(30, e30.monthLength(1448, 7))
    }

    @Test fun pastTheTableEndIsEstimated() {
        val e = engine(row(1448, 7, d("2026-12-10")))
        val h = e.resolve(d("2027-02-20"))
        assertEquals(DateSource.ESTIMATED, h.source)
        assertNull(h.rowStatus)
        // offset +1 (table starts a day after UQ), so UQ(2027-02-19) = 1448/9 day 14
        assertEquals(listOf(1448, 9, 14), listOf(h.year, h.month, h.day))
    }

    @Test fun estimatedMonthNextToARowStaysWithin29To30Days() {
        // UQ+offset would put 1448/8 at 2027-01-09; row 1448/7 starts late so it must clamp
        val e = engine(row(1448, 7, d("2026-12-12")))
        val start8 = e.startOf(1448, 8)
        val gap = start8.toEpochDay() - d("2026-12-12").toEpochDay()
        assert(gap in 29..30)
        assertEquals(listOf(8, 1), e.resolve(start8).let { listOf(it.month, it.day) })
    }

    @Test fun beforeAndAfterMaghrib() {
        val maghrib = LocalTime.of(17, 8)
        assertEquals(d("2026-12-13"), effectiveDate(LocalDateTime.of(2026, 12, 13, 17, 7), maghrib))
        assertEquals(d("2026-12-14"), effectiveDate(LocalDateTime.of(2026, 12, 13, 17, 8), maghrib))
        val e = engine(row(1448, 7, d("2026-12-10")))
        assertEquals(4, e.resolve(effectiveDate(LocalDateTime.of(2026, 12, 13, 12, 0), maghrib)).day)
        assertEquals(5, e.resolve(effectiveDate(LocalDateTime.of(2026, 12, 13, 19, 0), maghrib)).day)
    }

    @Test fun withoutLocationTheDayChangesAtMidnight() {
        assertEquals(d("2026-12-13"), effectiveDate(LocalDateTime.of(2026, 12, 13, 23, 59), null))
        assertEquals(d("2026-12-14"), effectiveDate(LocalDateTime.of(2026, 12, 14, 0, 0), null))
    }

    @Test fun gregorianForWithAndWithoutRows() {
        val e = engine(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-08")))
        assertEquals(d("2026-12-24"), e.gregorianFor(1448, 7, 15))
        assertNull(e.gregorianFor(1448, 7, 30)) // a 29-day month
        // no row for 1448/10: fake UQ start 2027-03-08 + offset 0 (UQ 1448/8 = 2027-01-08)
        assertEquals(d("2027-03-08"), e.gregorianFor(1448, 10, 1))
        assertEquals(d("2026-11-10"), engine().gregorianFor(1448, 6, 1))
    }

    @Test fun offsetComesFromTheLatestConfirmedRow() {
        assertEquals(0L, engine().offsetDays)
        assertEquals(1L, engine(row(1448, 7, d("2026-12-10"))).offsetDays)
        val e = engine(row(1448, 6, d("2026-11-10")), row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-08"), MonthStartStatus.EXPECTED))
        assertEquals(1L, e.offsetDays)
    }

    @Test fun crescentPromptOnlyOnDay29() {
        val e = engine(row(1448, 7, d("2026-12-10")))
        assertNull(Crescent.prompt(e, d("2027-01-06"), null)) // day 28
        val p = Crescent.prompt(e, d("2027-01-07"), null)!!
        assertEquals(listOf(1448, 8), listOf(p.nextYear, p.nextMonth))
        assertNull(Crescent.prompt(e, d("2027-01-07"), Crescent.key(1448, 8)))
    }

    @Test fun crescentAnswersWriteEPlus1OrEPlus2() {
        val table = listOf(row(1448, 7, d("2026-12-10")))
        val p = Crescent.prompt(engine(*table.toTypedArray()), d("2027-01-07"), null)!!
        val (yes, e1) = Crescent.answer(table, p, true, T0)
        assertNull(e1)
        assertEquals(d("2027-01-08"), yes.last().startDate)
        val (no, e2) = Crescent.answer(table, p, false, T0)
        assertNull(e2)
        assertEquals(d("2027-01-09"), no.last().startDate)
        assertEquals(MonthStartStatus.CONFIRMED, no.last().status)
        // after answering, the prompt closes
        assertNull(Crescent.prompt(engine(*no.toTypedArray()), d("2027-01-07"), null))
    }

    @Test fun crescentConfirmsAnExpectedRow() {
        val table = listOf(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-09"), MonthStartStatus.EXPECTED))
        val p = Crescent.prompt(engine(*table.toTypedArray()), d("2027-01-07"), null)!!
        assertEquals(d("2027-01-09"), p.expectedStart)
        val (after, _) = Crescent.answer(table, p, true, T0)
        val r8 = after.single { it.hijriMonth == 8 }
        assertEquals(d("2027-01-08"), r8.startDate)
        assertEquals(MonthStartStatus.CONFIRMED, r8.status)
    }

    @Test fun crescentDropsLaterExpectationsThatNoLongerFit() {
        val table = listOf(
            row(1448, 7, d("2026-12-10")),
            row(1448, 9, d("2027-02-08"), MonthStartStatus.EXPECTED)
        )
        val p = Crescent.prompt(engine(*table.toTypedArray()), d("2027-01-07"), null)!!
        // 1448/8 on 2027-01-08 leaves 31 days to the expected 1448/9: that expectation is dropped
        val (after, error) = Crescent.answer(table, p, true, T0)
        assertNull(error)
        assertEquals(listOf(7, 8), after.map { it.hijriMonth })
    }

    @Test fun firstLaunchMinusZeroPlus() {
        val e = engine()
        val today = d("2026-12-13")
        val shown = e.resolve(today) // fake UQ 1448/7 day 5
        assertEquals(5, shown.day)
        assertEquals(d("2026-12-09"), FirstLaunch.row(e, today, shown, 0, T0).startDate)
        assertEquals(d("2026-12-10"), FirstLaunch.row(e, today, shown, -1, T0).startDate)
        assertEquals(d("2026-12-08"), FirstLaunch.row(e, today, shown, 1, T0).startDate)
        val confirmed = engine(FirstLaunch.row(e, today, shown, -1, T0))
        assertEquals(4, confirmed.resolve(today).day)
        assertEquals(DateSource.TABLE, confirmed.resolve(today).source)
    }

    @Test fun firstLaunchAtMonthEdges() {
        val e = engine()
        val day1 = d("2026-12-09")
        val shown = e.resolve(day1)
        assertEquals(1, shown.day)
        val r = FirstLaunch.row(e, day1, shown, -1, T0)
        assertEquals(listOf(1448, 7), listOf(r.hijriYear, r.hijriMonth))
        assertEquals(d("2026-12-10"), r.startDate)
        assertNotNull(r)
    }

    @Test fun firstLaunchNotAskedAgainAfterAnyConfirmedRow() {
        assertTrue(FirstLaunch.needed(engine(), d("2026-12-13")))
        val e = engine(row(1448, 7, d("2026-12-10")))
        // a month later the date is estimated again, but the first-launch question was answered
        assertEquals(DateSource.ESTIMATED, e.resolve(d("2027-01-20")).source)
        assertFalse(FirstLaunch.needed(e, d("2027-01-20")))
        // expected-only tables still need it
        assertTrue(FirstLaunch.needed(engine(row(1448, 7, d("2026-12-10"), MonthStartStatus.EXPECTED)), d("2026-12-13")))
    }
}
