package com.abu3lhassan.daydan.gcal

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.abu3lhassan.daydan.calendar.HijriEngine
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.data.DaydanData
import com.abu3lhassan.daydan.events.ShareEvent
import com.abu3lhassan.daydan.settings.DaydanPrefs
import com.abu3lhassan.daydan.today.ExternalItem
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.concurrent.Executors

/** A calendar on this phone, as the user sees it in the pickers. */
data class CalendarInfo(val id: Long, val account: String, val name: String, val color: Int, val googleWritable: Boolean)

/**
 * Google Calendar through Android's calendar provider (spec 12.9): read chosen calendars into Today and the
 * month view, and write Daydan's items one way into one calendar the user picks. Everything here is
 * off until the user turns it on; all of it lives in this phone's own prefs file (not backed up), so a
 * restored phone starts with writing off and no mapping.
 */
class GoogleCalendar(context: Context) {
    private val app = context.applicationContext
    private val cr: ContentResolver = app.contentResolver
    private val prefs = DaydanPrefs(app).device
    private val main = Handler(Looper.getMainLooper())
    private val reader = Executors.newSingleThreadExecutor()
    private val writer = Executors.newSingleThreadExecutor()
    private val gateway = AndroidCalendarGateway(cr)

    var readOn by mutableStateOf(prefs.getBoolean(K_READ, false)); private set
    var writeOn by mutableStateOf(prefs.getBoolean(K_WRITE, false)); private set
    var shown by mutableStateOf(prefs.getStringSet(K_SHOWN, emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()); private set
    var target by mutableStateOf(prefs.getLong(K_TARGET, -1L).takeIf { it >= 0 }); private set
    var types by mutableStateOf(loadTypes()); private set

    fun hasPermission(): Boolean = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        .all { ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED }

    // ------------------------------------------------------------------ settings

    fun setRead(on: Boolean) { readOn = on; prefs.edit().putBoolean(K_READ, on).apply(); clearCache() }

    fun chooseShown(ids: Set<Long>) {
        shown = ids
        prefs.edit().putStringSet(K_SHOWN, ids.map { it.toString() }.toSet()).apply()
        clearCache()
    }

    fun chooseTypes(t: WriteTypes) {
        types = t
        prefs.edit().putBoolean("gcalTypeReminders", t.reminders).putBoolean("gcalTypeTasks", t.tasks)
            .putBoolean("gcalTypeCountdowns", t.countdowns).putBoolean("gcalTypeInvitations", t.invitations)
            .putBoolean("gcalTypeOccasions", t.occasions).apply()
    }

    /** Starts writing to [calendarId]. Events written to an earlier calendar are moved: removed there first. */
    fun startWriting(calendarId: Long) {
        val old = target
        if (old != null && old != calendarId) removeWritten()
        target = calendarId
        writeOn = true
        prefs.edit().putLong(K_TARGET, calendarId).putBoolean(K_WRITE, true).apply()
        clearCache()
    }

    /** Stops writing; [removeEvents] also deletes the events Daydan wrote (only those). */
    fun stopWriting(removeEvents: Boolean) {
        writeOn = false
        prefs.edit().putBoolean(K_WRITE, false).apply()
        if (removeEvents) removeWritten() else writer.execute { saveMap(emptyMap()) }
    }

    private fun removeWritten() = writer.execute {
        loadMap().values.forEach { runCatching { gateway.delete(it.eventId) } }
        saveMap(emptyMap())
    }

    fun calendars(): List<CalendarInfo> = runCatching {
        cr.query(
            Calendars.CONTENT_URI,
            arrayOf(Calendars._ID, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE, Calendars.CALENDAR_DISPLAY_NAME, Calendars.CALENDAR_COLOR, Calendars.CALENDAR_ACCESS_LEVEL),
            null, null, null,
        )?.use { c ->
            buildList {
                while (c.moveToNext()) add(CalendarInfo(
                    id = c.getLong(0), account = c.getString(1).orEmpty(), name = c.getString(3).orEmpty(), color = c.getInt(4),
                    googleWritable = c.getString(2) == "com.google" && c.getInt(5) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                ))
            }
        }.orEmpty()
    }.getOrDefault(emptyList()) // permission taken back: nothing to show

    // ------------------------------------------------------------------ read

    private val loaded = mutableStateMapOf<YearMonth, List<ExternalItem>>()
    private val pending = HashSet<YearMonth>()
    private var generation = 0

    /** Events of the chosen calendars between [from] and [to]. A cheap lookup; months not loaded yet load in the background. */
    fun externalFor(from: LocalDate, to: LocalDate): List<ExternalItem> {
        if (!readOn || shown.isEmpty()) return emptyList()
        val out = ArrayList<ExternalItem>()
        var ym = YearMonth.from(from)
        while (!ym.isAfter(YearMonth.from(to))) {
            val items = loaded[ym]
            if (items == null) request(ym) else items.filterTo(out) { !it.date.isBefore(from) && !it.date.isAfter(to) }
            ym = ym.plusMonths(1)
        }
        return out.sortedWith(compareBy({ it.date }, { it.time ?: LocalTime.MIN }))
    }

    private fun request(ym: YearMonth) {
        if (!pending.add(ym)) return
        val gen = generation
        val ids = shown - (if (writeOn) setOfNotNull(target) else emptySet())
        reader.execute {
            val items = runCatching { instances(ids, ym) }.getOrDefault(emptyList())
            main.post { if (gen == generation) { loaded[ym] = items; pending.remove(ym) } }
        }
    }

    /** Calendar changed (or the screen opened): reload what is shown, keeping it on screen until the new copy arrives. */
    fun refresh() { generation++; pending.clear(); loaded.keys.toList().forEach(::request) }

    private fun clearCache() { generation++; pending.clear(); loaded.clear() }

    private fun instances(ids: Set<Long>, ym: YearMonth): List<ExternalItem> {
        if (ids.isEmpty()) return emptyList()
        val zone = ZoneId.systemDefault()
        // a day either side: all-day events are stored at UTC midnight
        val begin = ym.atDay(1).minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = ym.plusMonths(1).atDay(1).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, begin); ContentUris.appendId(it, end) }.build()
        return cr.query(
            uri, arrayOf(Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.ALL_DAY, Instances.DISPLAY_COLOR),
            "${Instances.CALENDAR_ID} IN (${ids.joinToString(",")})", null, null,
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val begun = Instant.ofEpochMilli(c.getLong(2))
                    val allDay = c.getInt(3) == 1
                    val at = begun.atZone(if (allDay) ZoneOffset.UTC else zone)
                    // shortcut: an event over several days shows on its first day only; spread it if anyone misses that
                    if (YearMonth.from(at) == ym) add(ExternalItem(c.getLong(0), c.getString(1).orEmpty(), if (allDay) null else at.toLocalTime(), c.getInt(4), at.toLocalDate()))
                }
            }
        }.orEmpty()
    }

    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    /** While the app is in front, a change to any calendar on the phone reloads what is shown. */
    fun start() {
        runCatching { cr.registerContentObserver(CalendarContract.CONTENT_URI, true, observer) }
        refresh()
    }

    fun stop() = cr.unregisterContentObserver(observer)

    // ------------------------------------------------------------------ write

    /** Brings the target calendar in line with Daydan's items, off the main thread. Never called from the observer (it would loop). */
    fun sync(data: DaydanData, invitations: List<ShareEvent>, occasions: List<Countdown>, engine: HijriEngine, today: LocalDate, effective: LocalDate) {
        val calendarId = target
        if (!writeOn || calendarId == null || !hasPermission()) return
        val t = types
        writer.execute {
            if (!writeOn || target != calendarId) return@execute
            val desired = CalendarPlan.plan(data, invitations, occasions, t, engine, today, effective)
            // a failure halfway (permission taken back) keeps the old mapping; the next run adopts what was written by its marker
            runCatching { CalendarSync.reconcile(gateway, calendarId, desired, loadMap(), today) }.onSuccess(::saveMap)
        }
    }

    private fun loadMap(): Map<String, Mapped> = prefs.getStringSet(K_MAP, emptySet())!!.mapNotNull { line ->
        val i = line.indexOf('\u001E')
        if (i < 0) null else Mapped.parse(line.substring(i + 1))?.let { line.substring(0, i) to it }
    }.toMap()

    private fun saveMap(map: Map<String, Mapped>) {
        prefs.edit().putStringSet(K_MAP, map.map { (k, v) -> k + '\u001E' + v.encode() }.toSet()).commit()
    }

    private fun loadTypes() = WriteTypes(
        reminders = prefs.getBoolean("gcalTypeReminders", true), tasks = prefs.getBoolean("gcalTypeTasks", true),
        countdowns = prefs.getBoolean("gcalTypeCountdowns", true), invitations = prefs.getBoolean("gcalTypeInvitations", true),
        occasions = prefs.getBoolean("gcalTypeOccasions", false),
    )

    private companion object {
        const val K_READ = "gcalRead"
        const val K_WRITE = "gcalWrite"
        const val K_SHOWN = "gcalShown"
        const val K_TARGET = "gcalTarget"
        const val K_MAP = "gcalMap"
    }
}

/** The calendar provider as a [CalendarGateway]. Adds no alarms: Daydan rings its own reminders. */
class AndroidCalendarGateway(private val cr: ContentResolver) : CalendarGateway {
    private fun values(e: PlannedEvent) = ContentValues().apply {
        put(Events.TITLE, e.title)
        put(Events.DESCRIPTION, e.description)
        put(Events.HAS_ALARM, 0)
        val start: Long
        val length: Long
        if (e.time == null) {
            // all-day: UTC midnight, as the provider requires
            put(Events.ALL_DAY, 1); put(Events.EVENT_TIMEZONE, "UTC")
            start = e.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(); length = DAY
        } else {
            val zone = ZoneId.systemDefault()
            put(Events.ALL_DAY, 0); put(Events.EVENT_TIMEZONE, zone.id)
            start = ZonedDateTime.of(e.date, e.time, zone).toInstant().toEpochMilli(); length = HALF_HOUR
        }
        put(Events.DTSTART, start)
        if (e.rrule == null) {
            put(Events.DTEND, start + length); putNull(Events.DURATION); putNull(Events.RRULE)
        } else {
            putNull(Events.DTEND); put(Events.DURATION, if (e.time == null) "P1D" else "PT30M"); put(Events.RRULE, e.rrule)
        }
    }

    override fun insert(calendarId: Long, e: PlannedEvent): Long? =
        cr.insert(Events.CONTENT_URI, values(e).apply { put(Events.CALENDAR_ID, calendarId) })?.lastPathSegment?.toLongOrNull()

    // a row deleted on the phone but not yet synced still exists with DELETED = 1: that counts as gone
    override fun update(eventId: Long, e: PlannedEvent): Boolean =
        cr.update(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), values(e), "${Events.DELETED} = 0", null) > 0

    override fun delete(eventId: Long): Boolean = cr.delete(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), null, null) > 0

    override fun marked(calendarId: Long): List<FoundEvent> = cr.query(
        Events.CONTENT_URI, arrayOf(Events._ID, Events.TITLE, Events.DTSTART, Events.ALL_DAY),
        "${Events.CALENDAR_ID} = ? AND ${Events.DELETED} = 0 AND ${Events.DESCRIPTION} LIKE ?", arrayOf(calendarId.toString(), "%$MARKER"), null,
    )?.use { c ->
        buildList {
            while (c.moveToNext()) {
                val allDay = c.getInt(3) == 1
                val at = Instant.ofEpochMilli(c.getLong(2)).atZone(if (allDay) ZoneOffset.UTC else ZoneId.systemDefault())
                add(FoundEvent(c.getLong(0), c.getString(1).orEmpty(), at.toLocalDate(), if (allDay) null else at.toLocalTime()))
            }
        }
    }.orEmpty()

    private companion object {
        const val DAY = 86_400_000L
        const val HALF_HOUR = 1_800_000L
    }
}
