package com.abu3lhassan.daydan.reminders

import com.abu3lhassan.daydan.calendar.HijriEngine
import com.abu3lhassan.daydan.calendar.nextMonth
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

sealed class ReminderRepeat {
    object None : ReminderRepeat()
    object Daily : ReminderRepeat()
    data class Weekly(val days: Set<DayOfWeek>) : ReminderRepeat()
    data class Monthly(val dayOfMonth: Int) : ReminderRepeat()
    data class HijriMonthly(val days: Set<Int>) : ReminderRepeat()
    data class HijriYearly(val month: Int, val day: Int) : ReminderRepeat()
}

data class Reminder(
    val id: String,
    val title: String,
    val time: LocalTime,
    val date: LocalDate?,
    val repeat: ReminderRepeat,
    val enabled: Boolean,
    val linkedTaskId: String?,
)

/** A one-time reminder whose moment has already passed would never fire: the editor refuses to save it. */
fun isPastOnce(r: Reminder, now: java.time.LocalDateTime): Boolean =
    r.repeat == ReminderRepeat.None && r.date != null && !r.date.atTime(r.time).isAfter(now)

object NextFire {
    /** The next time [r] fires strictly after [now], or null when it never fires again. Pure. */
    fun nextFire(r: Reminder, now: ZonedDateTime, zone: ZoneId, engine: HijriEngine): ZonedDateTime? {
        if (!r.enabled) return null
        val nowZ = now.withZoneSameInstant(zone)
        val today = nowZ.toLocalDate()
        fun at(d: LocalDate): ZonedDateTime = ZonedDateTime.of(d, r.time, zone)
        fun firstAfter(dates: Sequence<LocalDate>): ZonedDateTime? = dates.map(::at).firstOrNull { it.isAfter(nowZ) }

        return when (val rep = r.repeat) {
            ReminderRepeat.None -> (r.date ?: today).let(::at).takeIf { it.isAfter(nowZ) }
            ReminderRepeat.Daily -> firstAfter(generateSequence(today) { it.plusDays(1) }.take(3))
            is ReminderRepeat.Weekly -> if (rep.days.isEmpty()) null
                else firstAfter(generateSequence(today) { it.plusDays(1) }.take(8).filter { it.dayOfWeek in rep.days })
            is ReminderRepeat.Monthly -> firstAfter(
                (0L..13L).asSequence().map { today.withDayOfMonth(1).plusMonths(it) }
                    .map { it.withDayOfMonth(rep.dayOfMonth.coerceIn(1, it.lengthOfMonth())) }
            )
            is ReminderRepeat.HijriMonthly -> {
                if (rep.days.isEmpty()) return null
                val h = engine.resolve(today)
                var y = h.year
                var m = h.month
                // start one month back: today's civil date may still be the previous Hijri month's last day
                val p = com.abu3lhassan.daydan.calendar.prevMonth(y, m); y = p.first; m = p.second
                val dates = ArrayList<LocalDate>()
                repeat(15) {
                    // a day the month does not have (30 in a 29-day month) is skipped
                    rep.days.sorted().forEach { d -> engine.gregorianFor(y, m, d)?.let(dates::add) }
                    val n = nextMonth(y, m); y = n.first; m = n.second
                }
                firstAfter(dates.sorted().asSequence())
            }
            is ReminderRepeat.HijriYearly -> {
                val y = engine.resolve(today).year
                firstAfter((y - 1..y + 2).asSequence().mapNotNull { engine.gregorianFor(it, rep.month, rep.day) })
            }
        }
    }
}
