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
import com.abu3lhassan.daydan.countdown.widget.CountdownWidget
import com.abu3lhassan.daydan.settings.DaydanPrefs
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** On the morning a countdown reaches its day, one notification lists what arrives today. One alarm, re-armed with the others. */
object CountdownAlarm {
    const val CHANNEL = "countdowns"
    val MORNING: LocalTime = LocalTime.of(9, 0)
    private const val CODE = 7201

    private fun pending(context: Context, flags: Int) = PendingIntent.getBroadcast(
        context, CODE, Intent(context, CountdownReceiver::class.java), flags or PendingIntent.FLAG_IMMUTABLE)

    fun arm(context: Context) {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val next = CountdownWidget.upcoming(context).map { it.date.atTime(MORNING) }.filter { it.isAfter(now) }.minOrNull()
        if (next == null) {
            pending(context, PendingIntent.FLAG_NO_CREATE)?.let { context.getSystemService(AlarmManager::class.java).cancel(it); it.cancel() }
            return
        }
        DaydanRuntime.setAlarm(context, next.atZone(zone).toInstant().toEpochMilli(), pending(context, PendingIntent.FLAG_UPDATE_CURRENT))
    }

    fun show(context: Context) {
        val due = CountdownWidget.upcoming(context).filter { it.daysLeft == 0L }
        if (due.isEmpty()) return
        val arabic = DaydanRuntime.arabic(context)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, if (arabic) "العدّ التنازلي" else "Countdowns", NotificationManager.IMPORTANCE_DEFAULT))
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 7202, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val hide = DaydanPrefs(context).hideDetailsLocked
        val generic = if (arabic) "وصل يوم تنتظره" else "A day you were waiting for is here"
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_daydan_monochrome)
            .setContentTitle(if (arabic) "اليوم" else "Today")
            .setContentText(due.joinToString(" · ") { it.title })
            .setAutoCancel(true)
            .setContentIntent(open)
        if (hide) b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_daydan_monochrome).setContentTitle(generic).build())
        NotificationManagerCompat.from(context).notify(CODE, b.build())
    }
}

class CountdownReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try { CountdownAlarm.show(context); CountdownAlarm.arm(context) } finally { pending.finish() }
        }.start()
    }
}
