package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.core.JObj
import com.abu3lhassan.daydan.core.JsonTree
import com.abu3lhassan.daydan.data.Codecs
import com.abu3lhassan.daydan.notes.CheckItem
import com.abu3lhassan.daydan.notes.Note
import com.abu3lhassan.daydan.notes.NoteReminders
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.ReminderRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class NoteReminderTest {
    private val t0 = Instant.parse("2026-12-14T10:00:00Z")
    private fun note(id: String = "n1", title: String = "Shopping", body: String = "milk", rem: String? = null) =
        Note(id, title, body, "paper", false, t0, reminderId = rem)
    private fun rem(id: String = "r1", day: LocalDate = LocalDate.of(2026, 12, 20), enabled: Boolean = true) =
        Reminder(id, "Shopping", LocalTime.of(9, 0), day, ReminderRepeat.None, enabled, null)

    @Test fun codecKeepsReminderId() {
        val back = Codecs.note(JObj.parse(JsonTree.stringify(Codecs.note(note(rem = "r1"))))!!)!!
        assertEquals("r1", back.reminderId)
    }

    @Test fun oldNotesHaveNoReminder() {
        val back = Codecs.note(JObj(mapOf("id" to "a", "title" to "t", "body" to "b", "updatedAt" to 0L)))!!
        assertNull(back.reminderId)
        assertFalse(Codecs.note(note()).containsKey("reminderId"))
    }

    @Test fun titleFallsBackToFirstLine() {
        assertEquals("Shopping", NoteReminders.title(note()))
        assertEquals("milk", NoteReminders.title(note(title = " ", body = "\n• milk\n• eggs")))
        assertEquals("bread", NoteReminders.title(note(title = "", body = "").copy(items = listOf(CheckItem("bread", false)))))
        assertEquals(60, NoteReminders.title(note(title = "x".repeat(90))).length)
    }

    @Test fun saveLinksAndReplacesOldReminder() {
        val (notes, reminders) = NoteReminders.save(listOf(note(rem = "old")), listOf(rem("old"), rem("other")), note(), rem("new"))
        assertEquals("new", notes.single().reminderId)
        assertEquals(setOf("other", "new"), reminders.map { it.id }.toSet())
    }

    @Test fun saveWithoutReminderDropsIt() {
        val (notes, reminders) = NoteReminders.save(listOf(note(rem = "old")), listOf(rem("old")), note(rem = "old"), null)
        assertNull(notes.single().reminderId)
        assertTrue(reminders.isEmpty())
    }

    @Test fun deleteRemovesItsReminder() {
        val (notes, reminders) = NoteReminders.delete(listOf(note(rem = "r1"), note("n2")), listOf(rem("r1"), rem("r2")), "n1")
        assertEquals(listOf("n2"), notes.map { it.id })
        assertEquals(listOf("r2"), reminders.map { it.id })
    }

    @Test fun unlinkClearsDeletedReminder() {
        assertNull(NoteReminders.unlink(listOf(note(rem = "r1")), "r1").single().reminderId)
    }

    @Test fun upcomingOnlyWhenAheadAndOn() {
        val now = LocalDateTime.of(2026, 12, 14, 12, 0)
        assertTrue(NoteReminders.upcoming(rem(), now))
        assertFalse(NoteReminders.upcoming(rem(day = LocalDate.of(2026, 12, 1)), now))
        assertFalse(NoteReminders.upcoming(rem(enabled = false), now))
        assertFalse(NoteReminders.upcoming(null, now))
    }
}
