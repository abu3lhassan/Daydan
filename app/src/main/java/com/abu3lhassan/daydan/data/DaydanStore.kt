package com.abu3lhassan.daydan.data

import android.content.Context

/**
 * SharedPreferences storage of the five Daydan stores, one file per store: daydan_calendar (month starts),
 * daydan_tasks, daydan_reminders, daydan_notes, daydan_countdowns.
 * Every write goes through [save] / [saveAll], which re-arms alarms and redraws widgets.
 */
object DaydanStore {
    /** Set by the open screen; called after a write made outside it (notification actions). */
    @Volatile var externalChange: (() -> Unit)? = null

    fun fileFor(section: String) = if (section == Sections.MONTH_STARTS) "daydan_calendar" else "daydan_$section"

    private fun prefs(context: Context, section: String) =
        context.getSharedPreferences(fileFor(section), Context.MODE_PRIVATE)

    fun readRaw(context: Context, section: String): String? = prefs(context, section).getString(section, null)

    fun load(context: Context): DaydanData {
        var s = DaydanSections()
        for (section in Sections.all) {
            val parsed = Codecs.parseSection(section, readRaw(context, section))
            s = when (section) {
                Sections.MONTH_STARTS -> s.copy(monthStarts = parsed.monthStarts)
                Sections.TASKS -> s.copy(tasks = parsed.tasks)
                Sections.REMINDERS -> s.copy(reminders = parsed.reminders)
                Sections.NOTES -> s.copy(notes = parsed.notes)
                else -> s.copy(countdowns = parsed.countdowns)
            }
        }
        return Codecs.toData(s)
    }

    /** False when a stored section is damaged; saving then stays off so the original text is kept (as for places). */
    fun readable(context: Context): Boolean = Sections.all.all { Codecs.readable(readRaw(context, it)) }

    /** Writes the given raw section JSON strings synchronously; true when every write reached disk. */
    fun commitRaw(context: Context, sections: Map<String, String>): Boolean =
        sections.all { (section, json) -> prefs(context, section).edit().putString(section, json).commit() }

    fun save(context: Context, data: DaydanData, vararg sections: String): Boolean {
        val ok = commitRaw(context, sections.associateWith { Codecs.stringify(it, data) })
        notifyChanged(context, sections.toSet())
        return ok
    }

    fun saveAll(context: Context, data: DaydanData) = save(context, data, *Sections.all.toTypedArray())

    /** After every store write: re-arm reminders when dates may have moved, redraw widgets. */
    fun notifyChanged(context: Context, sections: Set<String>) =
        com.abu3lhassan.daydan.reminders.DaydanRuntime.onDataChanged(context.applicationContext, sections)
}
