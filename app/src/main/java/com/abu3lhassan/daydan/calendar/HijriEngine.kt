package com.abu3lhassan.daydan.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class HijriYmd(val year: Int, val month: Int, val day: Int)

enum class MonthStartStatus { CONFIRMED, EXPECTED }

/** Day 1 of Hijri (year, month) is the daytime of the civil date [startDate]. */
data class MonthStart(
    val hijriYear: Int,
    val hijriMonth: Int,
    val startDate: LocalDate,
    val status: MonthStartStatus,
    val updatedAt: Instant,
)

enum class DateSource { TABLE, ESTIMATED }

data class HijriDate(
    val year: Int,
    val month: Int,
    val day: Int,
    val source: DateSource,
    val rowStatus: MonthStartStatus?,
) {
    val ymd get() = HijriYmd(year, month, day)
}

/** Umm al-Qura conversion; the app uses ICU, tests use a fake. */
interface UmmAlQuraSource {
    fun toHijri(date: LocalDate): HijriYmd
    fun toGregorian(ymd: HijriYmd): LocalDate
}

enum class TableError { DUPLICATE, ORDER, GAP }

fun nextMonth(year: Int, month: Int): Pair<Int, Int> = if (month == 12) (year + 1) to 1 else year to (month + 1)
fun prevMonth(year: Int, month: Int): Pair<Int, Int> = if (month == 1) (year - 1) to 12 else year to (month - 1)
private fun monthIndex(year: Int, month: Int) = year * 12 + (month - 1)

object MonthStartRules {
    /** Null when the table keeps every invariant: unique months, increasing dates, 29 or 30 days between neighbours. */
    fun validate(rows: List<MonthStart>): TableError? {
        if (rows.map { it.hijriYear to it.hijriMonth }.toSet().size != rows.size) return TableError.DUPLICATE
        val sorted = rows.sortedBy { monthIndex(it.hijriYear, it.hijriMonth) }
        for (i in 1 until sorted.size) {
            val a = sorted[i - 1]
            val b = sorted[i]
            if (!b.startDate.isAfter(a.startDate)) return TableError.ORDER
            if (monthIndex(b.hijriYear, b.hijriMonth) - monthIndex(a.hijriYear, a.hijriMonth) == 1) {
                val gap = ChronoUnit.DAYS.between(a.startDate, b.startDate)
                if (gap != 29L && gap != 30L) return TableError.GAP
            } else {
                // months apart: each month in between needs 29..30 days
                val months = monthIndex(b.hijriYear, b.hijriMonth) - monthIndex(a.hijriYear, a.hijriMonth)
                val gap = ChronoUnit.DAYS.between(a.startDate, b.startDate)
                if (gap < 29L * months || gap > 30L * months) return TableError.GAP
            }
        }
        return null
    }

    /** Inserts or replaces the row for its month. Returns the new table, or the error and the table unchanged. */
    fun upsert(rows: List<MonthStart>, row: MonthStart): Pair<List<MonthStart>, TableError?> {
        val next = rows.filterNot { it.hijriYear == row.hijriYear && it.hijriMonth == row.hijriMonth } + row
        val error = validate(next)
        return if (error == null) sort(next) to null else rows to error
    }

    fun remove(rows: List<MonthStart>, year: Int, month: Int): List<MonthStart> =
        rows.filterNot { it.hijriYear == year && it.hijriMonth == month }

    fun sort(rows: List<MonthStart>) = rows.sortedBy { monthIndex(it.hijriYear, it.hijriMonth) }
}

/**
 * Resolves Twelver Hijri dates from the user's month-start table, with Umm al-Qura plus the latest
 * confirmed offset for months the table does not cover. Pure: no Android, no clock.
 */
class HijriEngine(rows: List<MonthStart>, private val uq: UmmAlQuraSource) {
    val rows: List<MonthStart> = MonthStartRules.sort(rows)
    private val byMonth = this.rows.associateBy { it.hijriYear to it.hijriMonth }

    /** Days the Twelver calendar runs behind Umm al-Qura (positive: Twelver months start later), from the latest confirmed row. */
    val offsetDays: Long = this.rows.lastOrNull { it.status == MonthStartStatus.CONFIRMED }?.let {
        ChronoUnit.DAYS.between(uq.toGregorian(HijriYmd(it.hijriYear, it.hijriMonth, 1)), it.startDate)
    } ?: 0L

    fun row(year: Int, month: Int): MonthStart? = byMonth[year to month]

    private fun estimatedStart(year: Int, month: Int): LocalDate =
        uq.toGregorian(HijriYmd(year, month, 1)).plusDays(offsetDays)

    /** Civil date of day 1 of (year, month): the table row, or an estimate kept 29..30 days from neighbouring rows. */
    fun startOf(year: Int, month: Int): LocalDate {
        row(year, month)?.let { return it.startDate }
        var start = estimatedStart(year, month)
        val (py, pm) = prevMonth(year, month)
        row(py, pm)?.let { p ->
            start = clamp(start, p.startDate.plusDays(29), p.startDate.plusDays(30))
        }
        val (ny, nm) = nextMonth(year, month)
        row(ny, nm)?.let { n ->
            start = clamp(start, n.startDate.minusDays(30), n.startDate.minusDays(29))
        }
        return start
    }

    fun monthLength(year: Int, month: Int): Int {
        val (ny, nm) = nextMonth(year, month)
        return ChronoUnit.DAYS.between(startOf(year, month), startOf(ny, nm)).toInt().coerceIn(29, 30)
    }

    fun isEstimated(year: Int, month: Int) = row(year, month) == null

    /** The Twelver Hijri date whose daytime is the civil date [effective]. */
    fun resolve(effective: LocalDate): HijriDate {
        val guess = uq.toHijri(effective.minusDays(offsetDays))
        var y = guess.year
        var m = guess.month
        repeat(3) {
            if (effective.isBefore(startOf(y, m))) {
                val p = prevMonth(y, m); y = p.first; m = p.second
            } else {
                val n = nextMonth(y, m)
                if (!effective.isBefore(startOf(n.first, n.second))) { y = n.first; m = n.second }
            }
        }
        val day = ChronoUnit.DAYS.between(startOf(y, m), effective).toInt() + 1
        val r = row(y, m)
        return HijriDate(y, m, day, if (r != null) DateSource.TABLE else DateSource.ESTIMATED, r?.status)
    }

    /** Civil date for a Hijri day, or null when that month has fewer days. */
    fun gregorianFor(year: Int, month: Int, day: Int): LocalDate? {
        if (day < 1 || day > monthLength(year, month)) return null
        return startOf(year, month).plusDays((day - 1).toLong())
    }

    /** Same as [gregorianFor] but day 30 of a 29-day month falls on its last day (for yearly countdowns). */
    fun gregorianForClamped(year: Int, month: Int, day: Int): LocalDate =
        startOf(year, month).plusDays((day.coerceIn(1, monthLength(year, month)) - 1).toLong())

    fun ummAlQura(date: LocalDate): HijriYmd = uq.toHijri(date)

    private fun clamp(d: LocalDate, lo: LocalDate, hi: LocalDate) = if (d.isBefore(lo)) lo else if (d.isAfter(hi)) hi else d
}

/** The civil date whose daytime holds the current Hijri day: after maghrib it is already tomorrow. */
fun effectiveDate(now: LocalDateTime, maghribToday: LocalTime?): LocalDate =
    if (maghribToday != null && !now.toLocalTime().isBefore(maghribToday)) now.toLocalDate().plusDays(1) else now.toLocalDate()

data class CrescentPrompt(
    /** civil date of the evening of day 29 */
    val evening: LocalDate,
    val nextYear: Int,
    val nextMonth: Int,
    /** an expected start already in the table for the next month */
    val expectedStart: LocalDate?,
)

object Crescent {
    /**
     * The crescent question is open from the maghrib that ends day 29 until the next maghrib.
     * [eveningDate] is the civil date of the most recent maghrib (today after maghrib, yesterday before it).
     */
    fun prompt(engine: HijriEngine, eveningDate: LocalDate, dismissedKey: String?): CrescentPrompt? {
        val h = engine.resolve(eveningDate)
        if (h.day != 29) return null
        val (ny, nm) = nextMonth(h.year, h.month)
        val existing = engine.row(ny, nm)
        if (existing?.status == MonthStartStatus.CONFIRMED) return null
        if (dismissedKey == key(ny, nm)) return null
        return CrescentPrompt(eveningDate, ny, nm, existing?.startDate)
    }

    fun key(year: Int, month: Int) = "$year-$month"

    /**
     * The user's answer: the next month starts the day after the evening ("tomorrow is the 1st") or a day later
     * (30 days completed). Later expected rows that no longer fit are dropped; confirmed rows are never touched.
     */
    fun answer(
        rows: List<MonthStart>, prompt: CrescentPrompt, tomorrowIsFirst: Boolean, now: Instant
    ): Pair<List<MonthStart>, TableError?> {
        val start = prompt.evening.plusDays(if (tomorrowIsFirst) 1 else 2)
        val row = MonthStart(prompt.nextYear, prompt.nextMonth, start, MonthStartStatus.CONFIRMED, now)
        var table = rows
        val first = MonthStartRules.upsert(table, row)
        if (first.second == null) return first
        // drop conflicting later expectations, then retry once
        val idx = monthIndexOf(prompt.nextYear, prompt.nextMonth)
        table = table.filterNot { monthIndexOf(it.hijriYear, it.hijriMonth) > idx && it.status == MonthStartStatus.EXPECTED }
        return MonthStartRules.upsert(table, row)
    }

    private fun monthIndexOf(y: Int, m: Int) = y * 12 + (m - 1)
}

object FirstLaunch {
    /**
     * The user saw [shown] for [effective] and moved it by [delta] (-1, 0, +1).
     * Returns the confirmed row that makes the table agree with the user.
     */
    fun row(engine: HijriEngine, effective: LocalDate, shown: HijriDate, delta: Int, now: Instant): MonthStart {
        val day = shown.day + delta
        return when {
            day < 1 -> MonthStart(shown.year, shown.month, effective.plusDays(1), MonthStartStatus.CONFIRMED, now)
            day > 30 -> {
                val (ny, nm) = nextMonth(shown.year, shown.month)
                MonthStart(ny, nm, effective, MonthStartStatus.CONFIRMED, now)
            }
            else -> MonthStart(shown.year, shown.month, effective.minusDays((day - 1).toLong()), MonthStartStatus.CONFIRMED, now)
        }
    }

    /** The first-launch question stays open until the table holds one confirmed row. */
    @Suppress("UNUSED_PARAMETER")
    fun needed(engine: HijriEngine, effective: LocalDate): Boolean =
        engine.rows.none { it.status == MonthStartStatus.CONFIRMED }
}
