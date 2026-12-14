package com.abu3lhassan.daydan.calendar

import android.icu.util.Calendar
import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import java.time.LocalDate

/** Umm al-Qura through the platform's ICU (API 24+), no library. */
object IcuUmmAlQura : UmmAlQuraSource {
    private val utc = TimeZone.getTimeZone("UTC")

    private fun islamic() = IslamicCalendar(utc).apply {
        calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
    }

    override fun toHijri(date: LocalDate): HijriYmd {
        val cal = islamic()
        cal.timeInMillis = date.toEpochDay() * DAY_MS
        return HijriYmd(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    override fun toGregorian(ymd: HijriYmd): LocalDate {
        val cal = islamic()
        cal.clear()
        cal.set(ymd.year, ymd.month - 1, 1)
        // day may exceed the Umm al-Qura month length (30 in a 29-day month): add days from the 1st
        return LocalDate.ofEpochDay(Math.floorDiv(cal.timeInMillis, DAY_MS)).plusDays((ymd.day - 1).toLong())
    }

    private const val DAY_MS = 86_400_000L
}
