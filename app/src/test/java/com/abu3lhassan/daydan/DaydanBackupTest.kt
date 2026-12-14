package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.backup.BackupSettings
import com.abu3lhassan.daydan.backup.BackupSnapshot
import com.abu3lhassan.daydan.backup.CurrentData
import com.abu3lhassan.daydan.backup.ImportMode
import com.abu3lhassan.daydan.backup.LEGACY_BACKUP_FORMAT
import com.abu3lhassan.daydan.backup.StagedBackup
import com.abu3lhassan.daydan.backup.planImport
import com.abu3lhassan.daydan.backup.stageBackup
import com.abu3lhassan.daydan.backup.writeBackupV2
import com.abu3lhassan.daydan.calendar.MonthStartStatus
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.countdown.CountdownTarget
import com.abu3lhassan.daydan.countdown.Repeat
import com.abu3lhassan.daydan.data.Codecs
import com.abu3lhassan.daydan.data.DaydanData
import com.abu3lhassan.daydan.data.Sections
import com.abu3lhassan.daydan.notes.Note
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.reminders.ReminderRepeat
import com.abu3lhassan.daydan.tasks.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class DaydanBackupTest {
    @get:Rule val tmp = TemporaryFolder()

    private val d = { s: String -> LocalDate.parse(s) }
    private val t1 = Instant.ofEpochMilli(1_000)
    private val t2 = Instant.ofEpochMilli(2_000)

    private val sample = DaydanData(
        monthStarts = listOf(row(1448, 7, d("2026-12-10")), row(1448, 8, d("2027-01-09"), MonthStartStatus.EXPECTED)),
        tasks = listOf(Task("t1", "شراء خبز", false, d("2026-12-14"), "r1", t1, null), Task("t2", "Done", true, null, null, t1, t2)),
        reminders = listOf(
            Reminder("r1", "خبز", LocalTime.of(9, 30), d("2026-12-14"), ReminderRepeat.None, true, "t1"),
            Reminder("r2", "Weekly", LocalTime.of(7, 0), null, ReminderRepeat.Weekly(setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY)), true, null),
            Reminder("r3", "Ayyam al-Bid", LocalTime.of(5, 0), null, ReminderRepeat.HijriMonthly(setOf(13, 14, 15)), false, null),
            Reminder("r4", "Yearly", LocalTime.of(20, 0), null, ReminderRepeat.HijriYearly(9, 1), true, null),
            Reminder("r5", "Monthly", LocalTime.of(8, 0), null, ReminderRepeat.Monthly(31), true, null),
            Reminder("r6", "Daily", LocalTime.of(6, 15), null, ReminderRepeat.Daily, true, null),
        ),
        notes = listOf(Note("n1", "قائمة", "حليب\n\"بيض\"", "sage", true, t1)),
        countdowns = listOf(
            Countdown("c1", "Trip", CountdownTarget.Gregorian(d("2027-03-01")), Repeat.NONE, "✈️", "sky", t1),
            Countdown("c2", "Birthday", CountdownTarget.Hijri(3, 17, null), Repeat.YEARLY, null, "gold", t1),
        ),
    )

    private fun export(data: DaydanData): ByteArray {
        val out = ByteArrayOutputStream()
        writeBackupV2(out, BackupSnapshot(emptyList(), emptyList(), BackupSettings(true, false), emptyList(), emptyList(), 1L, "1.0.0", 1, data), { null })
        return out.toByteArray()
    }

    private fun stage(bytes: ByteArray): StagedBackup =
        stageBackup(ByteArrayInputStream(bytes), tmp.newFolder(), { null }, { false })

    private fun plan(local: DaydanData, bytes: ByteArray, mode: ImportMode) =
        planImport(CurrentData(emptyList(), emptyList(), emptyList(), emptyList(), local), stage(bytes), mode, tmp.newFolder())

    @Test fun everyStoreRoundTripsThroughTheBackupFile() {
        val staged = stage(export(sample)).daydan
        assertEquals(sample, Codecs.toData(staged))
    }

    @Test fun storeStringsRoundTrip() {
        for (section in Sections.all) {
            val back = Codecs.toData(Codecs.parseSection(section, Codecs.stringify(section, sample)))
            assertEquals(Codecs.encode(section, sample), Codecs.encode(section, back))
        }
    }

    @Test fun legacyBackupLeavesDaydanDataUntouchedEvenOnReplaceAll() {
        val text = String(export(DaydanData()), Charsets.UTF_8)
        var legacy = text.replaceFirst("\"format\":\"daydan-backup\"", "\"format\":\"$LEGACY_BACKUP_FORMAT\"")
            .replaceFirst("\"formatVersion\":3", "\"formatVersion\":2")
        Sections.all.forEach { legacy = legacy.replace(",\"$it\":[]", "") }
        Sections.all.forEach { assertTrue(it, !legacy.contains("\"$it\"")) }
        val p = plan(sample, legacy.toByteArray(), ImportMode.REPLACE_ALL)
        assertEquals(sample, Codecs.toData(p.daydan.sections, sample))
        assertNull(p.daydan.sections.tasks)
        assertNull(p.daydan.sections.monthStarts)
    }

    @Test fun replaceAllUsesTheFileSections() {
        val p = plan(sample, export(DaydanData(tasks = listOf(Task("x", "x", false, null, null, t1, null)))), ImportMode.REPLACE_ALL)
        assertEquals(listOf("x"), p.daydan.sections.tasks!!.map { it.id })
        assertEquals(emptyList<Any>(), p.daydan.sections.notes)
    }

    @Test fun mergeKeepsLocalRowsOnTheSameIdExceptNewerNotes() {
        val file = DaydanData(
            tasks = listOf(Task("t1", "changed", true, null, null, t1, t2), Task("t9", "new", false, null, null, t1, null)),
            notes = listOf(Note("n1", "newer", "", "paper", false, t2)),
        )
        val p = plan(sample, export(file), ImportMode.MERGE_ALL)
        val tasks = p.daydan.sections.tasks!!
        assertEquals(listOf("t1", "t2", "t9"), tasks.map { it.id })
        assertEquals("شراء خبز", tasks.first().title)
        assertEquals("newer", p.daydan.sections.notes!!.single().title)
        assertEquals(1, p.daydan.stats.getValue(Sections.TASKS).skipped)
    }

    @Test fun monthStartsConfirmedBeatsExpectedAndLocalConfirmedStays() {
        val file = DaydanData(monthStarts = listOf(
            row(1448, 7, d("2026-12-09")),        // confirmed on both sides, other date: local stays
            row(1448, 8, d("2027-01-08")),        // confirmed beats local expected (2027-01-09)
        ))
        val months = plan(sample, export(file), ImportMode.SKIP_DUPLICATES).daydan.sections.monthStarts!!
        assertEquals(d("2026-12-10"), months.single { it.hijriMonth == 7 }.startDate)
        val m8 = months.single { it.hijriMonth == 8 }
        assertEquals(d("2027-01-08"), m8.startDate)
        assertEquals(MonthStartStatus.CONFIRMED, m8.status)
    }

    @Test fun mergedTableNeverBreaksTheGapRule() {
        // the file's 1448/8 is valid in the file but 31 days after the local 1448/7
        val file = DaydanData(monthStarts = listOf(row(1448, 6, d("2026-11-11")), row(1448, 8, d("2027-01-10"))))
        val p = plan(DaydanData(monthStarts = listOf(row(1448, 7, d("2026-12-10")))), export(file), ImportMode.MERGE_ALL)
        val months = p.daydan.sections.monthStarts!!
        assertNull(com.abu3lhassan.daydan.calendar.MonthStartRules.validate(months))
        assertEquals(listOf(6, 7), months.map { it.hijriMonth })
        assertEquals(1, p.daydan.stats.getValue(Sections.MONTH_STARTS).skipped)
    }

    @Test fun damagedRowsAreDroppedNotFatal() {
        val json = "[{\"id\":\"ok\",\"title\":\"a\",\"createdAt\":1},{\"title\":\"no id\"},{\"id\":\"bad\",\"due\":\"not a date\",\"createdAt\":1}]"
        assertEquals(listOf("ok"), Codecs.parseSection(Sections.TASKS, json).tasks!!.map { it.id })
        assertEquals(emptyList<Any>(), Codecs.parseSection(Sections.NOTES, "{broken").notes)
    }
}
