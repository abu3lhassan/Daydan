package com.abu3lhassan.daydan.today

import android.content.Context
import com.abu3lhassan.daydan.R
import com.abu3lhassan.daydan.calendar.Occasion
import com.abu3lhassan.daydan.calendar.Occasions
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.reminders.DaydanRuntime
import com.abu3lhassan.daydan.settings.DaydanPrefs

/** Bundled religious occasions and the starred ones as countdowns (never copied into the countdown store). */
object TodayData {
    @Volatile private var cached: List<Occasion>? = null

    fun occasions(context: Context): List<Occasion> = cached ?: runCatching {
        Occasions.parse(context.resources.openRawResource(R.raw.occasions).bufferedReader(Charsets.UTF_8).use { it.readText() })
    }.getOrDefault(emptyList()).also { cached = it }

    fun starredCountdowns(context: Context): List<Countdown> {
        val arabic = DaydanRuntime.arabic(context)
        val stars = DaydanPrefs(context).stars
        return occasions(context).filter { it.id in stars }.map { it.asCountdown().copy(title = it.title(arabic)) }
    }
}
