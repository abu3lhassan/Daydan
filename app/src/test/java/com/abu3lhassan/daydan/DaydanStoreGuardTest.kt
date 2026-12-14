package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.data.Codecs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DaydanStoreGuardTest {
    @Test fun missingOrListSectionIsReadable() {
        assertTrue(Codecs.readable(null))
        assertTrue(Codecs.readable("[]"))
        assertTrue(Codecs.readable("""[{"id":"x"}]"""))
    }

    @Test fun damagedSectionIsNotReadableSoItIsNeverOverwritten() {
        assertFalse(Codecs.readable("{oops"))
        assertFalse(Codecs.readable("""{"id":"x"}"""))
        assertFalse(Codecs.readable(""))
    }
}

class OneTimeReminderInPastTest {
    private val now = java.time.LocalDateTime.of(2026, 12, 13, 18, 0)
    private fun once(date: String, time: String) = com.abu3lhassan.daydan.reminders.Reminder(
        "r", "t", java.time.LocalTime.parse(time), java.time.LocalDate.parse(date),
        com.abu3lhassan.daydan.reminders.ReminderRepeat.None, true, null)

    @Test fun oneTimeReminderAlreadyPastIsFlagged() {
        org.junit.Assert.assertTrue(com.abu3lhassan.daydan.reminders.isPastOnce(once("2026-12-13", "09:00"), now))
        org.junit.Assert.assertTrue(com.abu3lhassan.daydan.reminders.isPastOnce(once("2026-12-13", "18:00"), now))
    }

    @Test fun futureOrRepeatingReminderIsNotFlagged() {
        org.junit.Assert.assertFalse(com.abu3lhassan.daydan.reminders.isPastOnce(once("2026-12-13", "18:01"), now))
        org.junit.Assert.assertFalse(com.abu3lhassan.daydan.reminders.isPastOnce(once("2026-12-12", "09:00").copy(repeat = com.abu3lhassan.daydan.reminders.ReminderRepeat.Daily), now))
    }
}
