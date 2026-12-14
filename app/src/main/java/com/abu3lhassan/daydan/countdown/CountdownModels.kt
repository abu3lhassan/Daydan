package com.abu3lhassan.daydan.countdown

import com.abu3lhassan.daydan.calendar.HijriEngine
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

sealed class CountdownTarget {
    data class Gregorian(val date: LocalDate) : CountdownTarget()
    /** [year] null = the next time this Hijri day comes */
    data class Hijri(val month: Int, val day: Int, val year: Int?) : CountdownTarget()
}

enum class Repeat { NONE, YEARLY }

data class Countdown(
    val id: String,
    val title: String,
    val target: CountdownTarget,
    val repeat: Repeat,
    val emoji: String?,
    val colorKey: String,
    val createdAt: Instant,
)

data class UpcomingCountdown(
    val id: String,
    val title: String,
    val date: LocalDate,
    val daysLeft: Long,
    val emoji: String?,
    /** a starred religious occasion, not a user row */
    val fromOccasion: Boolean,
)

object CountdownMath {
    /**
     * The next date the countdown points to, counted from [today] (civil) for Gregorian targets
     * and from [effective] (the Hijri day, which starts at maghrib) for Hijri ones. Null when it has passed.
     */
    fun nextDate(c: Countdown, today: LocalDate, effective: LocalDate, engine: HijriEngine): LocalDate? =
        when (val t = c.target) {
            is CountdownTarget.Gregorian -> when (c.repeat) {
                Repeat.NONE -> t.date.takeIf { !it.isBefore(today) }
                Repeat.YEARLY -> {
                    var d = yearly(t.date, today.year)
                    if (d.isBefore(today)) d = yearly(t.date, today.year + 1)
                    d
                }
            }
            is CountdownTarget.Hijri -> hijriNext(t, c.repeat, effective, engine)
        }

    fun hijriNext(t: CountdownTarget.Hijri, repeat: Repeat, effective: LocalDate, engine: HijriEngine): LocalDate? {
        if (repeat == Repeat.NONE && t.year != null) {
            return engine.gregorianForClamped(t.year, t.month, t.day).takeIf { !it.isBefore(effective) }
        }
        val y = engine.resolve(effective).year
        for (year in y..y + 2) {
            val d = engine.gregorianForClamped(year, t.month, t.day)
            if (!d.isBefore(effective)) return d
        }
        return null
    }

    fun daysLeft(c: Countdown, today: LocalDate, effective: LocalDate, engine: HijriEngine): Long? {
        val d = nextDate(c, today, effective, engine) ?: return null
        val from = if (c.target is CountdownTarget.Hijri) effective else today
        return ChronoUnit.DAYS.between(from, d)
    }

    /** Weeks and leftover days, shown from two weeks out; null when nearer. */
    fun weeks(daysLeft: Long): Pair<Long, Long>? = if (daysLeft < 14) null else (daysLeft / 7) to (daysLeft % 7)

    private fun yearly(date: LocalDate, year: Int): LocalDate =
        if (date.monthValue == 2 && date.dayOfMonth == 29 && !java.time.Year.isLeap(year.toLong())) LocalDate.of(year, 2, 28)
        else date.withYear(year)

    /** Sorted upcoming items from user rows plus starred occasions (which are never copied into the store). */
    fun upcoming(
        rows: List<Countdown>, starred: List<Countdown>, today: LocalDate, effective: LocalDate, engine: HijriEngine
    ): List<UpcomingCountdown> {
        fun map(c: Countdown, occasion: Boolean): UpcomingCountdown? {
            val d = nextDate(c, today, effective, engine) ?: return null
            val left = daysLeft(c, today, effective, engine) ?: return null
            return UpcomingCountdown(c.id, c.title, d, left, c.emoji, occasion)
        }
        return (rows.mapNotNull { map(it, false) } + starred.mapNotNull { map(it, true) })
            .sortedWith(compareBy({ it.daysLeft }, { it.title }))
    }
}
