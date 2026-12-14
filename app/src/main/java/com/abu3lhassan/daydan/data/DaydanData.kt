package com.abu3lhassan.daydan.data

import com.abu3lhassan.daydan.calendar.MonthStart
import com.abu3lhassan.daydan.calendar.MonthStartRules
import com.abu3lhassan.daydan.calendar.MonthStartStatus
import com.abu3lhassan.daydan.core.JObj
import com.abu3lhassan.daydan.core.JsonTree
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.countdown.CountdownTarget
import com.abu3lhassan.daydan.countdown.Repeat
import com.abu3lhassan.daydan.notes.CheckItem
import com.abu3lhassan.daydan.notes.InkStroke
import com.abu3lhassan.daydan.notes.Note
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.ReminderRepeat
import com.abu3lhassan.daydan.tasks.Task
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** The five Daydan stores (everything the app adds on top of places and invitations). */
data class DaydanData(
    val monthStarts: List<MonthStart> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val notes: List<Note> = emptyList(),
    val countdowns: List<Countdown> = emptyList(),
)

/** Sections read from a backup; null = the file has no such section (local data is kept). */
data class DaydanSections(
    val monthStarts: List<MonthStart>? = null,
    val tasks: List<Task>? = null,
    val reminders: List<Reminder>? = null,
    val notes: List<Note>? = null,
    val countdowns: List<Countdown>? = null,
)

/** Section names, shared by the backup file and the import journal. */
object Sections {
    const val MONTH_STARTS = "monthStarts"
    const val TASKS = "tasks"
    const val REMINDERS = "reminders"
    const val NOTES = "notes"
    const val COUNTDOWNS = "countdowns"
    val all = listOf(MONTH_STARTS, TASKS, REMINDERS, NOTES, COUNTDOWNS)
}

/** JSON maps for each model. Unknown or broken rows are dropped on read, never thrown. */
object Codecs {
    fun monthStart(m: MonthStart) = mapOf(
        "y" to m.hijriYear, "m" to m.hijriMonth, "start" to m.startDate.toString(),
        "status" to m.status.name, "updatedAt" to m.updatedAt.toEpochMilli(),
    )

    fun monthStart(o: JObj): MonthStart? = runCatching {
        val y = o.int("y"); val m = o.int("m")
        require(y in 1300..1700 && m in 1..12)
        MonthStart(y, m, LocalDate.parse(o.str("start")), MonthStartStatus.valueOf(o.str("status")), Instant.ofEpochMilli(o.long("updatedAt")))
    }.getOrNull()

    fun task(t: Task) = mapOf(
        "id" to t.id, "title" to t.title, "done" to t.done, "due" to t.dueDate?.toString(),
        "reminderId" to t.reminderId, "createdAt" to t.createdAt.toEpochMilli(), "doneAt" to t.doneAt?.toEpochMilli(),
    )

    fun task(o: JObj): Task? = runCatching {
        Task(o.str("id").ifBlank { null }!!, o.str("title"), o.bool("done"), o.strOrNull("due")?.let(LocalDate::parse),
            o.strOrNull("reminderId"), Instant.ofEpochMilli(o.long("createdAt")), o.longOrNull("doneAt")?.let(Instant::ofEpochMilli))
    }.getOrNull()

    fun reminder(r: Reminder): Map<String, Any?> = mapOf(
        "id" to r.id, "title" to r.title, "time" to r.time.toString(), "date" to r.date?.toString(),
        "enabled" to r.enabled, "taskId" to r.linkedTaskId,
    ) + repeat(r.repeat)

    private fun repeat(r: ReminderRepeat): Map<String, Any?> = when (r) {
        ReminderRepeat.None -> mapOf("repeat" to "none")
        ReminderRepeat.Daily -> mapOf("repeat" to "daily")
        is ReminderRepeat.Weekly -> mapOf("repeat" to "weekly", "days" to r.days.map { it.value }.sorted())
        is ReminderRepeat.Monthly -> mapOf("repeat" to "monthly", "day" to r.dayOfMonth)
        is ReminderRepeat.HijriMonthly -> mapOf("repeat" to "hijriMonthly", "days" to r.days.sorted())
        is ReminderRepeat.HijriYearly -> mapOf("repeat" to "hijriYearly", "month" to r.month, "day" to r.day)
    }

    fun reminder(o: JObj): Reminder? = runCatching {
        val rep = when (o.str("repeat")) {
            "daily" -> ReminderRepeat.Daily
            "weekly" -> ReminderRepeat.Weekly(o.ints("days").filter { it in 1..7 }.map(DayOfWeek::of).toSet())
            "monthly" -> ReminderRepeat.Monthly(o.int("day").coerceIn(1, 31))
            "hijriMonthly" -> ReminderRepeat.HijriMonthly(o.ints("days").filter { it in 1..30 }.toSet())
            "hijriYearly" -> ReminderRepeat.HijriYearly(o.int("month").coerceIn(1, 12), o.int("day").coerceIn(1, 30))
            else -> ReminderRepeat.None
        }
        Reminder(o.str("id").ifBlank { null }!!, o.str("title"), LocalTime.parse(o.str("time")),
            o.strOrNull("date")?.let(LocalDate::parse), rep, o.bool("enabled", true), o.strOrNull("taskId"))
    }.getOrNull()

    fun note(n: Note) = mapOf(
        "id" to n.id, "title" to n.title, "body" to n.body, "color" to n.colorKey,
        "pinned" to n.pinned, "updatedAt" to n.updatedAt.toEpochMilli(),
    ) + (if (n.items.isEmpty()) emptyMap() else mapOf("items" to n.items.map { mapOf("t" to it.text, "d" to it.done) })) +
        (if (n.ink.isEmpty()) emptyMap() else mapOf("ink" to n.ink.map { mapOf("c" to it.color.toLong(), "w" to Math.round(it.width * 10000.0), "p" to it.encodePoints()) })) +
        (n.reminderId?.let { mapOf("reminderId" to it) } ?: emptyMap())

    fun note(o: JObj): Note? = runCatching {
        Note(o.str("id").ifBlank { null }!!, o.str("title"), o.str("body"), o.str("color", "paper"),
            o.bool("pinned"), Instant.ofEpochMilli(o.long("updatedAt")),
            items = o.objs("items").map { CheckItem(it.str("t"), it.bool("d")) },
            ink = o.objs("ink").map { InkStroke(it.long("c").toInt(), it.long("w", 100L) / 10000f, InkStroke.decode(it.str("p"))) }
                .filter { it.points.size >= 2 },
            reminderId = o.strOrNull("reminderId"))
    }.getOrNull()

    fun countdown(c: Countdown): Map<String, Any?> = mapOf(
        "id" to c.id, "title" to c.title, "repeat" to c.repeat.name, "emoji" to c.emoji,
        "color" to c.colorKey, "createdAt" to c.createdAt.toEpochMilli(),
    ) + when (val t = c.target) {
        is CountdownTarget.Gregorian -> mapOf("calendar" to "gregorian", "date" to t.date.toString())
        is CountdownTarget.Hijri -> mapOf("calendar" to "hijri", "hMonth" to t.month, "hDay" to t.day, "hYear" to t.year)
    }

    fun countdown(o: JObj): Countdown? = runCatching {
        val target = if (o.str("calendar") == "hijri")
            CountdownTarget.Hijri(o.int("hMonth").coerceIn(1, 12), o.int("hDay").coerceIn(1, 30), o.longOrNull("hYear")?.toInt())
        else CountdownTarget.Gregorian(LocalDate.parse(o.str("date")))
        Countdown(o.str("id").ifBlank { null }!!, o.str("title"), target,
            runCatching { Repeat.valueOf(o.str("repeat")) }.getOrDefault(Repeat.NONE),
            o.strOrNull("emoji"), o.str("color", "gold"), Instant.ofEpochMilli(o.long("createdAt")))
    }.getOrNull()

    fun encode(section: String, data: DaydanData): List<Map<String, Any?>> = when (section) {
        Sections.MONTH_STARTS -> data.monthStarts.map(::monthStart)
        Sections.TASKS -> data.tasks.map(::task)
        Sections.REMINDERS -> data.reminders.map(::reminder)
        Sections.NOTES -> data.notes.map(::note)
        Sections.COUNTDOWNS -> data.countdowns.map(::countdown)
        else -> emptyList()
    }

    @Suppress("UNCHECKED_CAST")
    private fun objs(list: List<Any?>) = list.mapNotNull { (it as? Map<String, Any?>)?.let(::JObj) }

    /** Decodes a section list; ids are de-duplicated (first wins) so stores never hold two rows with one id. */
    fun decodeInto(sections: DaydanSections, section: String, list: List<Any?>): DaydanSections = when (section) {
        Sections.MONTH_STARTS -> sections.copy(monthStarts = validTable(objs(list).mapNotNull(::monthStart)))
        Sections.TASKS -> sections.copy(tasks = objs(list).mapNotNull(::task).distinctBy { it.id })
        Sections.REMINDERS -> sections.copy(reminders = objs(list).mapNotNull(::reminder).distinctBy { it.id })
        Sections.NOTES -> sections.copy(notes = objs(list).mapNotNull(::note).distinctBy { it.id })
        Sections.COUNTDOWNS -> sections.copy(countdowns = objs(list).mapNotNull(::countdown).distinctBy { it.id })
        else -> sections
    }

    /** Keeps only rows that build a valid table, in month order (a damaged file cannot break the calendar). */
    fun validTable(rows: List<MonthStart>): List<MonthStart> =
        MonthStartRules.sort(rows.distinctBy { it.hijriYear to it.hijriMonth })
            .fold(emptyList()) { acc, r -> MonthStartRules.upsert(acc, r).first }

    fun stringify(section: String, data: DaydanData): String = JsonTree.stringify(encode(section, data))

    /** A stored section that exists but is not a JSON list is damaged: it must never be written over. */
    fun readable(text: String?): Boolean = text == null || runCatching { JsonTree.parse(text) is List<*> }.getOrDefault(false)

    fun parseSection(section: String, text: String?): DaydanSections {
        val list = runCatching { JsonTree.parse(text ?: "[]") as? List<Any?> }.getOrNull() ?: emptyList()
        return decodeInto(DaydanSections(), section, list)
    }

    fun toData(s: DaydanSections, fallback: DaydanData = DaydanData()) = DaydanData(
        s.monthStarts ?: fallback.monthStarts, s.tasks ?: fallback.tasks, s.reminders ?: fallback.reminders,
        s.notes ?: fallback.notes, s.countdowns ?: fallback.countdowns,
    )
}

data class DaydanMergeStats(val added: Int, val skipped: Int)

data class DaydanMerge(
    /** final lists; null = section absent from the file, local data unchanged */
    val sections: DaydanSections,
    val stats: Map<String, DaydanMergeStats>,
)

/**
 * Merge rules for the five stores.
 *  - REPLACE_ALL: a section in the file replaces the local one.
 *  - otherwise: union by id; on the same id the local row stays, except a note edited later in the file.
 *  - month starts: per month a CONFIRMED row beats an EXPECTED one; two CONFIRMED rows with different
 *    dates keep the local one. A file row that would break the table (29/30-day gaps) is skipped.
 */
object DaydanMerger {
    fun merge(local: DaydanData, file: DaydanSections, replaceAll: Boolean): DaydanMerge {
        val stats = LinkedHashMap<String, DaydanMergeStats>()
        fun <T> byId(name: String, mine: List<T>, theirs: List<T>?, id: (T) -> String, fileWins: (T, T) -> Boolean = { _, _ -> false }): List<T>? {
            theirs ?: return null
            if (replaceAll) { stats[name] = DaydanMergeStats(theirs.size, 0); return theirs }
            val out = LinkedHashMap<String, T>()
            mine.forEach { out[id(it)] = it }
            var added = 0; var skipped = 0
            theirs.forEach { t ->
                val existing = out[id(t)]
                when {
                    existing == null -> { out[id(t)] = t; added++ }
                    fileWins(existing, t) -> { out[id(t)] = t; added++ }
                    else -> skipped++
                }
            }
            stats[name] = DaydanMergeStats(added, skipped)
            return out.values.toList()
        }

        val months = file.monthStarts?.let { theirs ->
            if (replaceAll) { stats[Sections.MONTH_STARTS] = DaydanMergeStats(theirs.size, 0); theirs } else {
                var table = local.monthStarts
                var added = 0; var skipped = 0
                for (row in MonthStartRules.sort(theirs)) {
                    val mine = table.firstOrNull { it.hijriYear == row.hijriYear && it.hijriMonth == row.hijriMonth }
                    val wins = mine == null || (mine.status == MonthStartStatus.EXPECTED && row.status == MonthStartStatus.CONFIRMED)
                    if (!wins || mine?.startDate == row.startDate && mine.status == row.status) { skipped++; continue }
                    val (next, error) = MonthStartRules.upsert(table, row)
                    if (error == null) { table = next; added++ } else skipped++
                }
                stats[Sections.MONTH_STARTS] = DaydanMergeStats(added, skipped)
                table
            }
        }

        return DaydanMerge(
            DaydanSections(
                monthStarts = months,
                tasks = byId(Sections.TASKS, local.tasks, file.tasks, { it.id }),
                reminders = byId(Sections.REMINDERS, local.reminders, file.reminders, { it.id }),
                notes = byId(Sections.NOTES, local.notes, file.notes, { it.id }) { mine, theirs -> theirs.updatedAt.isAfter(mine.updatedAt) },
                countdowns = byId(Sections.COUNTDOWNS, local.countdowns, file.countdowns, { it.id }),
            ),
            stats,
        )
    }
}
