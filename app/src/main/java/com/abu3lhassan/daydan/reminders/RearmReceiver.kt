package com.abu3lhassan.daydan.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.abu3lhassan.daydan.countdown.widget.CountdownWidget

/** Boot, clock or time-zone change, app update, and the midnight/maghrib refresh: re-arm and redraw widgets. */
class RearmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                DaydanRuntime.rearmAll(context)
                CountdownWidget.refreshAll(context)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
