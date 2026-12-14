package com.abu3lhassan.daydan.notes

import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.isPastOnce
import java.text.Normalizer
import java.time.LocalDateTime
import java.time.Instant
import java.util.Locale

/** One line of a checklist note. */
data class CheckItem(val text: String, val done: Boolean)

/**
 * One pen stroke. [points] are x,y pairs scaled to the drawing's width (0..1, height runs to [Ink.ASPECT]),
 * so a drawing looks the same on any screen. [width] is a fraction of the drawing's width.
 */
class InkStroke(val color: Int, val width: Float, val points: FloatArray) {
    fun encodePoints(): String = buildString {
        points.forEachIndexed { i, v -> if (i > 0) append(if (i % 2 == 0) ' ' else ','); append(String.format(Locale.ROOT, "%.4f", v).trimEnd('0').trimEnd('.')) }
    }

    override fun equals(other: Any?) = other is InkStroke && color == other.color && width == other.width && points.contentEquals(other.points)
    override fun hashCode() = 31 * (31 * color + width.hashCode()) + points.contentHashCode()

    companion object {
        fun decode(s: String): FloatArray =
            s.split(' ', ',').mapNotNull { it.toFloatOrNull() }.let { if (it.size % 2 == 1) it.dropLast(1) else it }.toFloatArray()
    }
}

object Ink {
    /** Drawing height as a multiple of its width. */
    const val ASPECT = 1.1f
}

data class Note(
    val id: String,
    val title: String,
    val body: String,
    val colorKey: String,
    val pinned: Boolean,
    val updatedAt: Instant,
    /** Non-empty: the note is a checklist (the body is then unused). */
    val items: List<CheckItem> = emptyList(),
    /** Pen drawing, shown under the text or the checklist. */
    val ink: List<InkStroke> = emptyList(),
    /** The note's own reminder (kept in the reminders list, like a task's). */
    val reminderId: String? = null,
) {
    val isChecklist get() = items.isNotEmpty()
    /** Short plain text for previews (Today, notification-free places). */
    val preview: String get() = if (isChecklist) NoteFormat.fromItems(items) else body
}

/** A note's reminder: one entry in the shared reminders list, linked by [Note.reminderId]. Pure. */
object NoteReminders {
    /** What the notification says: the title, else the first line of the note. */
    fun title(n: Note): String = n.title.trim().ifEmpty {
        n.preview.lineSequence().map { it.replaceFirst(Regex("^(• |\\d{1,3}[.)] |☐ |☑ )"), "").trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }.take(60)

    fun save(notes: List<Note>, reminders: List<Reminder>, note: Note, reminder: Reminder?): Pair<List<Note>, List<Reminder>> {
        val old = setOfNotNull(note.reminderId, notes.firstOrNull { it.id == note.id }?.reminderId)
        return (notes.filterNot { it.id == note.id } + note.copy(reminderId = reminder?.id)) to
            (reminders.filterNot { it.id in old } + listOfNotNull(reminder))
    }

    fun delete(notes: List<Note>, reminders: List<Reminder>, id: String): Pair<List<Note>, List<Reminder>> {
        val rid = notes.firstOrNull { it.id == id }?.reminderId
        return notes.filterNot { it.id == id } to reminders.filterNot { it.id == rid }
    }

    fun unlink(notes: List<Note>, reminderId: String) = notes.map { if (it.reminderId == reminderId) it.copy(reminderId = null) else it }

    /** True while the reminder is on and still ahead (a passed one-time reminder is shown as gone). */
    fun upcoming(r: Reminder?, now: LocalDateTime) = r != null && r.enabled && !isPastOnce(r, now)
}

object Notes {
    /** Small fixed colour set for note cards; keys are stored, colours come from the theme. */
    val colorKeys = listOf("paper", "gold", "rose", "sage", "sky", "lavender")

    fun sorted(notes: List<Note>) = notes.sortedWith(compareBy<Note>({ !it.pinned }).thenByDescending { it.updatedAt })

    /** Case-, diacritic- and hamza-insensitive search over title, body and checklist lines. */
    fun search(notes: List<Note>, query: String): List<Note> {
        val q = fold(query.trim())
        if (q.isEmpty()) return sorted(notes)
        return sorted(notes.filter { n -> fold(n.title).contains(q) || fold(n.body).contains(q) || n.items.any { fold(it.text).contains(q) } })
    }

    fun fold(text: String): String {
        val noMarks = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .filterNot { Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
        return noMarks.map {
            when (it) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى' -> 'ي'
                'ة' -> 'ه'
                'ـ' -> ' '
                else -> it
            }
        }.joinToString("").replace(" ", "")
    }
}

/** Plain-text list formatting for the note editor: bullets and numbers that continue on Enter, applied to every selected line. */
object NoteFormat {
    const val BULLET = "• "
    private val number = Regex("^(\\d{1,3})[.)] ")
    private val anyMarker = Regex("^(• |- |\\* |\\d{1,3}[.)] |☐ |☑ )")

    data class Edit(val text: String, val cursor: Int, val selEnd: Int = cursor)

    /** Called after every change: when a newline was just typed after a list line, continue (or end) the list. */
    fun afterEdit(old: String, new: String, cursor: Int): Edit {
        if (new.length != old.length + 1 || cursor < 1 || cursor > new.length || new[cursor - 1] != '\n') return Edit(new, cursor)
        val lineStart = new.lastIndexOf('\n', cursor - 2) + 1
        val line = new.substring(lineStart, cursor - 1)
        val marker = when {
            line.startsWith(BULLET) -> BULLET
            number.find(line) != null -> number.find(line)!!.let { m -> "${m.groupValues[1].toInt() + 1}. " }
            else -> return Edit(new, cursor)
        }
        val current = anyMarker.find(line)!!.value
        if (line == current) {
            // Enter on an empty item: drop the marker and leave the list
            val text = new.substring(0, lineStart) + new.substring(cursor)
            return Edit(text, lineStart)
        }
        val text = new.substring(0, cursor) + marker + new.substring(cursor)
        return Edit(text, cursor + marker.length)
    }

    private fun lineRange(text: String, start: Int, end: Int): IntRange {
        val first = text.substring(0, start.coerceIn(0, text.length)).count { it == '\n' }
        val endIdx = (if (end > start && end > 0 && text.getOrNull(end - 1) == '\n') end - 1 else end).coerceIn(0, text.length)
        val last = text.substring(0, endIdx).count { it == '\n' }
        return first..maxOf(first, last)
    }

    private fun apply(text: String, start: Int, end: Int, change: (List<String>) -> List<String>): Edit {
        val lines = text.split('\n')
        val range = lineRange(text, start, end)
        val changed = change(lines.slice(range))
        val out = lines.take(range.first) + changed + lines.drop(range.last + 1)
        val joined = out.joinToString("\n")
        val selStart = out.take(range.first).sumOf { it.length + 1 }
        val selEnd = selStart + changed.joinToString("\n").length
        // a plain cursor stays a cursor, at the end of its line, so typing goes on after the marker
        return if (start == end) Edit(joined, selEnd, selEnd) else Edit(joined, selStart, selEnd)
    }

    fun toggleBullets(text: String, start: Int, end: Int): Edit = apply(text, start, end) { ls ->
        val all = ls.filter { it.isNotBlank() }.all { it.startsWith(BULLET) }
        val single = ls.size == 1
        ls.map { l -> val bare = l.replaceFirst(anyMarker, ""); if (all && !(single && l.isBlank())) bare else if (l.isBlank() && !single) l else BULLET + bare }
    }

    fun toggleNumbers(text: String, start: Int, end: Int): Edit = apply(text, start, end) { ls ->
        val all = ls.filter { it.isNotBlank() }.all { number.containsMatchIn(it) }
        var n = 0
        val single = ls.size == 1
        ls.map { l -> val bare = l.replaceFirst(anyMarker, ""); if (all && !(single && l.isBlank())) bare else if (l.isBlank() && !single) l else "${++n}. $bare" }
    }

    fun toItems(text: String): List<CheckItem> = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        .map { l -> CheckItem(l.replaceFirst(anyMarker, "").trim(), l.startsWith("☑")) }

    fun fromItems(items: List<CheckItem>): String = items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.text }
}
