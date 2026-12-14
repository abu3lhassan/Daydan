package com.abu3lhassan.daydan.shell

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abu3lhassan.daydan.backup.ImportSession
import com.abu3lhassan.daydan.calendar.Crescent
import com.abu3lhassan.daydan.calendar.FirstLaunch
import com.abu3lhassan.daydan.calendar.HijriEngine
import com.abu3lhassan.daydan.calendar.MonthStart
import com.abu3lhassan.daydan.calendar.MonthStartRules
import com.abu3lhassan.daydan.calendar.Occasion
import com.abu3lhassan.daydan.calendar.TableError
import com.abu3lhassan.daydan.calendar.effectiveDate
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.data.DaydanData
import com.abu3lhassan.daydan.data.DaydanStore
import com.abu3lhassan.daydan.data.Sections
import com.abu3lhassan.daydan.notes.Note
import com.abu3lhassan.daydan.notes.NoteReminders
import com.abu3lhassan.daydan.reminders.DaydanRuntime
import com.abu3lhassan.daydan.reminders.Reminder
import com.abu3lhassan.daydan.settings.DaydanPrefs
import com.abu3lhassan.daydan.settings.SavedCity
import com.abu3lhassan.daydan.tasks.Task
import com.abu3lhassan.daydan.tasks.Tasks
import com.abu3lhassan.daydan.today.TodayData
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.Executors
import com.abu3lhassan.daydan.calendar.QasCalendar
import com.abu3lhassan.daydan.core.XlsReader

/**
 * State of the new features while the main screen is shown. Writes update memory at once and reach disk on one
 * background thread in order (alarms and widgets follow from there).
 */
class DaydanState(private val context: Context) {
    private val prefs = DaydanPrefs(context)
    private val io = Executors.newSingleThreadExecutor()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var version = 0

    init {
        // a task marked done from its notification while the screen is open
        DaydanStore.externalChange = { main.post { reload() } }
    }

    var data by mutableStateOf(DaydanStore.load(context))
        private set
    /** False when a stored Daydan section could not be read: nothing is written over it. */
    var writable by mutableStateOf(DaydanStore.readable(context))
        private set

    /** Picks up writes made outside the screen (a reminder marked done from its notification). */
    fun reload() {
        // on the same thread as the writes, so a save still waiting there is never undone by an older copy
        val asked = version
        io.execute {
            val fresh = DaydanStore.load(context)
            val ok = DaydanStore.readable(context)
            // an edit made meanwhile is newer than what was read: keep it
            main.post { if (version == asked) { data = fresh; writable = ok } }
        }
    }
    var city by mutableStateOf(prefs.city)
        private set
    var askCrescent by mutableStateOf(prefs.askCrescent)
        private set
    var dismissedCrescent by mutableStateOf(prefs.dismissedCrescent)
        private set
    var stars by mutableStateOf(prefs.stars)
        private set
    var hideDetailsLocked by mutableStateOf(prefs.hideDetailsLocked)
        private set
    var noCityLineDismissed by mutableStateOf(prefs.noCityLineDismissed)
        private set
    var backupCardDismissed by mutableStateOf(prefs.backupCardDismissed)
        private set
    var includeImages by mutableStateOf(prefs.backupIncludeImages)
        private set
    /** refreshed every minute while the app is open, so the Hijri date turns at maghrib and midnight */
    var now by mutableStateOf(LocalDateTime.now())

    val occasions: List<Occasion> by lazy { TodayData.occasions(context) }

    val engine: HijriEngine get() = DaydanRuntime.engine(data)
    val maghribToday: LocalTime? get() = city?.let { DaydanRuntime.maghrib(context, now.toLocalDate()) }
    val today: LocalDate get() = now.toLocalDate()
    val effective: LocalDate get() = effectiveDate(now, maghribToday)

    /** Civil date of the most recent maghrib (the crescent question is open from then until the next one). */
    val eveningDate: LocalDate get() = if (effective.isAfter(today)) today else today.minusDays(1)

    fun starredCountdowns(arabic: Boolean): List<Countdown> =
        occasions.filter { it.id in stars }.map { it.asCountdown().copy(title = it.title(arabic)) }

    fun crescentPrompt() = if (!askCrescent || FirstLaunch.needed(engine, effective)) null
        else Crescent.prompt(engine, eveningDate, dismissedCrescent)

    // ------------------------------------------------------------------ writes

    /** False while an import is being applied (nothing may be written then). */
    private fun write(next: DaydanData, vararg sections: String): Boolean {
        if (!writable || !ImportSession.canAutoSave()) return false
        data = next
        version++
        val app = context.applicationContext
        io.execute { DaydanStore.save(app, next, *sections) }
        return true
    }

    fun newId(prefix: String) = "$prefix-" + UUID.randomUUID()

    fun saveTask(task: Task, reminder: Reminder?) {
        val reminders = data.reminders.filterNot { it.id == task.reminderId || it.linkedTaskId == task.id } + listOfNotNull(reminder)
        val tasks = data.tasks.filterNot { it.id == task.id } + task.copy(reminderId = reminder?.id)
        write(data.copy(tasks = tasks, reminders = reminders), Sections.TASKS, Sections.REMINDERS)
    }

    fun setTaskDone(id: String, done: Boolean) = write(data.copy(tasks = Tasks.setDone(data.tasks, id, done, Instant.now())), Sections.TASKS)

    /** Deleting a task also deletes its reminder. Returns what Undo puts back. */
    fun deleteTask(id: String): DaydanData {
        val before = data
        val task = data.tasks.firstOrNull { it.id == id } ?: return before
        write(data.copy(
            tasks = data.tasks.filterNot { it.id == id },
            reminders = data.reminders.filterNot { it.id == task.reminderId || it.linkedTaskId == id },
        ), Sections.TASKS, Sections.REMINDERS)
        return before
    }

    fun clearDone() = write(data.copy(tasks = Tasks.clearDone(data.tasks)), Sections.TASKS)

    fun saveReminder(r: Reminder) = write(data.copy(reminders = data.reminders.filterNot { it.id == r.id } + r), Sections.REMINDERS)

    fun deleteReminder(id: String): DaydanData {
        val before = data
        write(data.copy(
            reminders = data.reminders.filterNot { it.id == id },
            tasks = data.tasks.map { if (it.reminderId == id) it.copy(reminderId = null) else it },
            notes = NoteReminders.unlink(data.notes, id),
        ), Sections.REMINDERS, Sections.TASKS, Sections.NOTES)
        return before
    }

    fun saveNote(n: Note, reminder: Reminder? = null): Boolean {
        val (notes, reminders) = NoteReminders.save(data.notes, data.reminders, n, reminder)
        return write(data.copy(notes = notes, reminders = reminders), Sections.NOTES, Sections.REMINDERS)
    }

    /** Deleting a note also deletes its reminder. Returns what Undo puts back. */
    fun deleteNote(id: String): DaydanData {
        val before = data
        val (notes, reminders) = NoteReminders.delete(data.notes, data.reminders, id)
        write(data.copy(notes = notes, reminders = reminders), Sections.NOTES, Sections.REMINDERS)
        return before
    }

    fun saveCountdown(c: Countdown) = write(data.copy(countdowns = data.countdowns.filterNot { it.id == c.id } + c), Sections.COUNTDOWNS)

    fun deleteCountdown(id: String): DaydanData { val before = data; write(data.copy(countdowns = data.countdowns.filterNot { it.id == id }), Sections.COUNTDOWNS); return before }

    /** Puts back what a delete removed (the Undo of the snackbar). */
    fun undo(before: DaydanData) = write(before, *Sections.all.toTypedArray())

    fun saveMonthStart(row: MonthStart): TableError? {
        val (table, error) = MonthStartRules.upsert(data.monthStarts, row)
        if (error == null) write(data.copy(monthStarts = table), Sections.MONTH_STARTS)
        return error
    }

    fun removeMonthStart(y: Int, m: Int) =
        write(data.copy(monthStarts = MonthStartRules.remove(data.monthStarts, y, m)), Sections.MONTH_STARTS)

    var qasSyncedAt by mutableStateOf(prefs.qasSyncedAt)
        private set

    /** Months added or changed, and the society's months that do not fit the months the person confirmed. */
    data class QasSync(val changed: Int, val skipped: Int)

    /**
     * Downloads this Hijri year's calendar from the Qatif Astronomy Society (and next year's once it is published)
     * and adds its month starts as expected rows. [done] gets the outcome, or null when nothing could be read
     * (offline, site down, file changed shape) or saving is paused by an import.
     * The download runs on its own thread so a slow network never holds back saving the person's edits.
     */
    fun syncQas(done: (QasSync?) -> Unit = {}) {
        val year = engine.resolve(effective).year
        Thread {
            val starts = listOf(year, year + 1).flatMap { y ->
                val bytes = QasCalendar.download(QasCalendar.url(y)) ?: return@flatMap emptyList()
                runCatching { QasCalendar.starts(y, XlsReader.sheets(bytes)) }.getOrDefault(emptyList())
            }
            main.post {
                if (starts.isEmpty()) { done(null); return@post }
                val before = data.monthStarts
                val (after, skipped) = QasCalendar.merge(before, starts, Instant.now())
                val changed = after.count { it !in before }
                if (changed > 0 && !write(data.copy(monthStarts = after), Sections.MONTH_STARTS)) { done(null); return@post }
                qasSyncedAt = System.currentTimeMillis(); prefs.qasSyncedAt = qasSyncedAt
                done(QasSync(changed, skipped))
            }
        }.apply { isDaemon = true; name = "qas-sync" }.start()
    }

    /** At most once a week, quietly; a failed try is retried on the next start. */
    fun syncQasIfDue() {
        if (System.currentTimeMillis() - qasSyncedAt > 7L * 24 * 3600 * 1000) syncQas()
    }

    fun answerCrescent(tomorrowIsFirst: Boolean): Boolean {
        val prompt = crescentPrompt() ?: return false
        val (table, error) = Crescent.answer(data.monthStarts, prompt, tomorrowIsFirst, Instant.now())
        if (error != null) return false
        return write(data.copy(monthStarts = table), Sections.MONTH_STARTS)
    }

    fun dismissCrescent() {
        val p = crescentPrompt() ?: return
        dismissedCrescent = Crescent.key(p.nextYear, p.nextMonth)
        prefs.dismissedCrescent = dismissedCrescent
    }

    fun confirmFirstLaunch(delta: Int): Boolean {
        val shown = engine.resolve(effective)
        return saveMonthStart(FirstLaunch.row(engine, effective, shown, delta, Instant.now())) == null
    }

    // ------------------------------------------------------------------ small settings

    fun updateCity(c: SavedCity?) { city = c; prefs.city = c; io.execute { DaydanRuntime.rearmAll(context.applicationContext) } }
    fun updateAskCrescent(v: Boolean) { askCrescent = v; prefs.askCrescent = v }
    fun toggleStar(id: String) { stars = if (id in stars) stars - id else stars + id; prefs.stars = stars; io.execute { DaydanStore.notifyChanged(context, setOf(Sections.COUNTDOWNS)) } }
    fun updateHideDetails(v: Boolean) { hideDetailsLocked = v; prefs.hideDetailsLocked = v; io.execute { DaydanStore.notifyChanged(context, setOf(Sections.COUNTDOWNS)) } }
    fun dismissNoCityLine() { noCityLineDismissed = true; prefs.noCityLineDismissed = true }
    fun dismissBackupCard() { backupCardDismissed = true; prefs.backupCardDismissed = true }
    fun updateIncludeImages(v: Boolean) { includeImages = v; prefs.backupIncludeImages = v }

    val itemCount: Int get() = data.tasks.size + data.reminders.size + data.notes.size + data.countdowns.size
}
