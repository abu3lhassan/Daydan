package com.abu3lhassan.daydan.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires a reminder, or handles its Done / Snooze notification actions. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(DaydanRuntime.EXTRA_ID) ?: return
        val pending = goAsync()
        Thread {
            try {
                when (intent.action) {
                    DaydanRuntime.ACTION_FIRE -> {
                        DaydanRuntime.showReminder(context, id)
                        // arm the following occurrence (snoozed fires leave the schedule as it is)
                        if (!intent.getBooleanExtra("snoozed", false)) DaydanRuntime.rearmAll(context)
                    }
                    DaydanRuntime.ACTION_DONE -> DaydanRuntime.done(context, id)
                    DaydanRuntime.ACTION_SNOOZE -> DaydanRuntime.snooze(context, id)
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
