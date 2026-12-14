package com.abu3lhassan.daydan.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.abu3lhassan.daydan.R
import com.abu3lhassan.daydan.astro.Prayer
import com.abu3lhassan.daydan.astro.PrayerTimes
import com.abu3lhassan.daydan.settings.DaydanPrefs
import java.time.ZonedDateTime

/** One alarm at a time: the next prayer with its adhan alert turned on. Re-armed after each fire and with every reminder re-arm. */
object PrayerAlarm {
    const val CHANNEL = "adhan"
    private const val ACTION = "com.abu3lhassan.daydan.ADHAN"
    private const val CODE = 7101

    fun label(p: Prayer, arabic: Boolean): String = when (p) {
        Prayer.AstronomicalDawn -> if (arabic) "الفجر الفلكي" else "Astronomical dawn"
        Prayer.Fajr -> if (arabic) "الفجر" else "Fajr"
        Prayer.Sunrise -> if (arabic) "الشروق" else "Sunrise"
        Prayer.Dhuhr -> if (arabic) "الظهر" else "Dhuhr"
        Prayer.Asr -> if (arabic) "العصر" else "Asr"
        Prayer.Sunset -> if (arabic) "الغروب" else "Sunset"
        Prayer.Maghrib -> if (arabic) "المغرب" else "Maghrib"
        Prayer.Midnight -> if (arabic) "منتصف الليل الشرعي" else "Legal midnight"
    }

    private fun pending(context: Context, prayer: String?, flags: Int) = PendingIntent.getBroadcast(
        context, CODE, Intent(context, PrayerReceiver::class.java).setAction(ACTION).apply { prayer?.let { putExtra("prayer", it) } },
        flags or PendingIntent.FLAG_IMMUTABLE
    )

    fun arm(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val prefs = DaydanPrefs(context)
        val which = prefs.adhan.mapNotNull { n -> Prayer.entries.firstOrNull { it.name == n } }.toSet()
        val city = prefs.city
        if (which.isEmpty() || city == null) {
            pending(context, null, PendingIntent.FLAG_NO_CREATE)?.let { context.getSystemService(AlarmManager::class.java).cancel(it); it.cancel() }
            return
        }
        val (p, at) = PrayerTimes.next(now, city.lat, city.lon, which)
        DaydanRuntime.setAlarm(context, at.toInstant().toEpochMilli(), pending(context, p.name, PendingIntent.FLAG_UPDATE_CURRENT))
    }

    fun show(context: Context, prayer: Prayer) {
        val arabic = DaydanRuntime.arabic(context)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, if (arabic) "الأذان" else "Adhan", NotificationManager.IMPORTANCE_HIGH)
        )
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 7102, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val city = DaydanPrefs(context).city?.name.orEmpty()
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_daydan_monochrome)
            .setContentTitle(if (arabic) "حان وقت ${label(prayer, true)}" else "It is time for ${label(prayer, false)}")
            .setContentText(city)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(CODE, n)
    }
}

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                intent.getStringExtra("prayer")?.let { n -> Prayer.entries.firstOrNull { it.name == n } }?.let { PrayerAlarm.show(context, it) }
                // the alarm fires at the prayer time; arm the one after it
                PrayerAlarm.arm(context, ZonedDateTime.now().plusMinutes(1))
            } finally {
                pending.finish()
            }
        }.start()
    }
}
