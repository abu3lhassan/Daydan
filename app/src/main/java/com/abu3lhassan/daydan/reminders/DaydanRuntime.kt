package com.abu3lhassan.daydan.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.abu3lhassan.daydan.R
import com.abu3lhassan.daydan.astro.Solar
import com.abu3lhassan.daydan.calendar.HijriEngine
import com.abu3lhassan.daydan.calendar.IcuUmmAlQura
import com.abu3lhassan.daydan.calendar.effectiveDate
import com.abu3lhassan.daydan.countdown.widget.CountdownWidget
import com.abu3lhassan.daydan.data.DaydanData
import com.abu3lhassan.daydan.data.DaydanStore
import com.abu3lhassan.daydan.data.Sections
import com.abu3lhassan.daydan.settings.DaydanPrefs
import com.abu3lhassan.daydan.tasks.Tasks
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The Android side of the calendar: today's engine and effective date, alarms for reminders,
 * the midnight/maghrib refresh, and the reminder notification. Everything is re-armed from the stores,
 * so calling [rearmAll] twice is harmless.
 */
object DaydanRuntime {
    const val CHANNEL = "reminders"
    const val ACTION_FIRE = "com.abu3lhassan.daydan.REMINDER_FIRE"
    const val ACTION_DONE = "com.abu3lhassan.daydan.REMINDER_DONE"
    const val ACTION_SNOOZE = "com.abu3lhassan.daydan.REMINDER_SNOOZE"
    const val ACTION_REFRESH = "com.abu3lhassan.daydan.DAY_REFRESH"
    const val EXTRA_ID = "reminderId"
    private const val SNOOZE_MINUTES = 10L

    fun engine(data: DaydanData) = HijriEngine(data.monthStarts, IcuUmmAlQura)

    fun maghrib(context: Context, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): LocalTime? =
        DaydanPrefs(context).city?.let { Solar.maghrib(date, it.lat, it.lon, zone)?.toLocalTime() }

    fun effective(context: Context, now: LocalDateTime = LocalDateTime.now()): LocalDate =
        effectiveDate(now, maghrib(context, now.toLocalDate()))

    /** Called after every store write (and after an import or restore). */
    fun onDataChanged(context: Context, sections: Set<String>) {
        if (sections.any { it == Sections.MONTH_STARTS || it == Sections.REMINDERS || it == Sections.TASKS }) rearmAll(context)
        else if (Sections.COUNTDOWNS in sections) CountdownAlarm.arm(context)
        CountdownWidget.refreshAll(context)
        com.abu3lhassan.daydan.settings.AutoBackup.onChanged(context)
    }

    // ------------------------------------------------------------------ alarms

    fun canExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    private fun firePending(context: Context, id: String, flags: Int = PendingIntent.FLAG_UPDATE_CURRENT): PendingIntent? =
        PendingIntent.getBroadcast(
            context, id.hashCode(),
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id),
            flags or PendingIntent.FLAG_IMMUTABLE
        )

    internal fun setAlarm(context: Context, at: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java)
        // exact alarms need the person's "Alarms & reminders" grant (SCHEDULE_EXACT_ALARM); without it a 10-minute window is used
        if (canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, pi)
    }

    /** Arms the next fire of every enabled reminder and cancels alarms of removed or disabled ones. */
    fun rearmAll(context: Context) {
        val data = DaydanStore.load(context)
        val engine = engine(data)
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val device = DaydanPrefs(context).device
        val armed = device.getStringSet("armedIds", emptySet()).orEmpty()
        val next = HashSet<String>()
        for (r in data.reminders) {
            val at = NextFire.nextFire(r, now, zone, engine) ?: continue
            firePending(context, r.id)?.let { setAlarm(context, at.toInstant().toEpochMilli(), it) }
            next += r.id
        }
        (armed - next).forEach { id ->
            firePending(context, id, PendingIntent.FLAG_NO_CREATE)?.let {
                context.getSystemService(AlarmManager::class.java).cancel(it); it.cancel()
            }
        }
        device.edit().putStringSet("armedIds", next).putLong("armedAt", System.currentTimeMillis()).apply()
        PrayerAlarm.arm(context)
        CountdownAlarm.arm(context)
        scheduleDayRefresh(context)
    }

    /** One inexact alarm for the next midnight or maghrib, whichever comes first (widgets, Today). */
    fun scheduleDayRefresh(context: Context) {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
        val maghrib = maghrib(context, now.toLocalDate(), zone)?.let { now.toLocalDate().atTime(it) }?.takeIf { it.isAfter(now) }
        val at = listOfNotNull(midnight, maghrib).min().atZone(zone).toInstant().toEpochMilli() + 5_000
        val pi = PendingIntent.getBroadcast(
            context, 7001, Intent(context, RearmReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, pi)
    }

    /** After a restore the alarms on this phone are gone: re-arm once per install (marker is device-only). */
    fun rearmIfNewInstall(context: Context) {
        val device = DaydanPrefs(context).device
        if (!device.contains("armedAt")) {
            rearmAll(context)
            CountdownWidget.refreshAll(context)
        }
    }

    // ------------------------------------------------------------------ notification

    fun ensureChannel(context: Context, arabic: Boolean) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, if (arabic) "التذكيرات" else "Reminders", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    fun arabic(context: Context) = context.getSharedPreferences("daydan_settings", Context.MODE_PRIVATE).getBoolean("arabic", true)

    fun showReminder(context: Context, id: String) {
        val data = DaydanStore.load(context)
        val r = data.reminders.firstOrNull { it.id == id } ?: return
        val arabic = arabic(context)
        ensureChannel(context, arabic)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        fun action(a: String, code: Int) = PendingIntent.getBroadcast(
            context, id.hashCode() xor code, Intent(context, ReminderReceiver::class.java).setAction(a).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 7002, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val generic = if (arabic) "لديك تذكير" else "You have a reminder"
        val hide = DaydanPrefs(context).hideDetailsLocked
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_daydan_monochrome)
            .setContentTitle(r.title.ifBlank { generic })
            .setContentText(r.time.toString())
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, if (arabic) "تم" else "Done", action(ACTION_DONE, 0x51))
            .addAction(0, if (arabic) "أجّل ١٠ دقائق" else "Snooze 10 min", action(ACTION_SNOOZE, 0x52))
        if (hide) {
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(
                    NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_daydan_monochrome)
                        .setContentTitle(generic).build()
                )
        }
        NotificationManagerCompat.from(context).notify(id.hashCode(), builder.build())
    }

    fun done(context: Context, id: String) {
        NotificationManagerCompat.from(context).cancel(id.hashCode())
        val data = DaydanStore.load(context)
        val r = data.reminders.firstOrNull { it.id == id } ?: return
        val taskId = r.linkedTaskId ?: data.tasks.firstOrNull { it.reminderId == id }?.id
        if (taskId != null) {
            DaydanStore.save(context, data.copy(tasks = Tasks.setDone(data.tasks, taskId, true, Instant.now())), Sections.TASKS)
            DaydanStore.externalChange?.invoke()
        }
    }

    fun snooze(context: Context, id: String) {
        NotificationManagerCompat.from(context).cancel(id.hashCode())
        val pi = PendingIntent.getBroadcast(
            context, id.hashCode() xor 0x53,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ID, id).putExtra("snoozed", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAlarm(context, System.currentTimeMillis() + SNOOZE_MINUTES * 60_000, pi)
    }
}
