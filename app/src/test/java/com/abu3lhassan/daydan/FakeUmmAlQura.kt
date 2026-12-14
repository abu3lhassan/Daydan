package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.calendar.HijriEngine
import com.abu3lhassan.daydan.calendar.HijriYmd
import com.abu3lhassan.daydan.calendar.MonthStart
import com.abu3lhassan.daydan.calendar.MonthStartStatus
import com.abu3lhassan.daydan.calendar.UmmAlQuraSource
import java.time.Instant
import java.time.LocalDate

/**
 * Hand-written stand-in for ICU Umm al-Qura (android.icu is not on the JVM test classpath):
 * months alternate 30/29 days from 1 Muharram 1447 = 2025-06-26. Only the shape matters to the engine.
 */
class FakeUmmAlQura : UmmAlQuraSource {
    private val starts = LinkedHashMap<Pair<Int, Int>, LocalDate>()

    init {
        var d = LocalDate.of(2025, 6, 26)
        var i = 0
        for (y in 1446..1452) for (m in 1..12) {
            if (y < 1447) continue
            starts[y to m] = d
            d = d.plusDays(if (i % 2 == 0) 30 else 29)
            i++
        }
    }

    fun start(y: Int, m: Int): LocalDate = starts.getValue(y to m)

    override fun toHijri(date: LocalDate): HijriYmd {
        val e = starts.entries.last { !it.value.isAfter(date) }
        return HijriYmd(e.key.first, e.key.second, (date.toEpochDay() - e.value.toEpochDay()).toInt() + 1)
    }

    override fun toGregorian(ymd: HijriYmd): LocalDate = start(ymd.year, ymd.month).plusDays((ymd.day - 1).toLong())
}

val T0: Instant = Instant.parse("2026-12-01T00:00:00Z")

fun row(y: Int, m: Int, start: LocalDate, status: MonthStartStatus = MonthStartStatus.CONFIRMED) =
    MonthStart(y, m, start, status, T0)

fun engine(vararg rows: MonthStart) = HijriEngine(rows.toList(), FakeUmmAlQura())
