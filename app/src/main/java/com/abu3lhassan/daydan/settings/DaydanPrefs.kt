package com.abu3lhassan.daydan.settings

import android.content.Context
import android.content.SharedPreferences

data class SavedCity(val name: String, val lat: Double, val lon: Double)

/**
 * Small settings of the new features.
 * - daydan_calendar: city, crescent question, dismissed crescent card, starred occasions (backed up)
 * - daydan_settings: notification privacy, welcome and card flags, backup options (backed up)
 * - daydan_device: values that must not move to another phone (excluded from Android backup)
 */
class DaydanPrefs(context: Context) {
    private val calendar: SharedPreferences = context.getSharedPreferences("daydan_calendar", Context.MODE_PRIVATE)
    private val settings: SharedPreferences = context.getSharedPreferences("daydan_settings", Context.MODE_PRIVATE)
    val device: SharedPreferences = context.getSharedPreferences(DEVICE_FILE, Context.MODE_PRIVATE)

    var city: SavedCity?
        get() {
            val name = calendar.getString("cityName", null) ?: return null
            val lat = calendar.getString("cityLat", null)?.toDoubleOrNull() ?: return null
            val lon = calendar.getString("cityLon", null)?.toDoubleOrNull() ?: return null
            // Qatif picked in earlier builds used the town centre; it now sits on the observatory the calendar is computed for
            if ((name == "القطيف" || name == "Qatif") && lon == 50.01) return SavedCity(name, lat, 49.94)
            return SavedCity(name, lat, lon)
        }
        set(v) {
            calendar.edit().apply {
                if (v == null) remove("cityName").remove("cityLat").remove("cityLon")
                else putString("cityName", v.name).putString("cityLat", v.lat.toString()).putString("cityLon", v.lon.toString())
            }.apply()
        }

    var askCrescent: Boolean
        get() = calendar.getBoolean("askCrescent", true)
        set(v) = calendar.edit().putBoolean("askCrescent", v).apply()

    var dismissedCrescent: String?
        get() = calendar.getString("dismissedCrescent", null)
        set(v) = calendar.edit().putString("dismissedCrescent", v).apply()

    var stars: Set<String>
        get() = calendar.getString("stars", null)?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: DEFAULT_STARS
        set(v) = calendar.edit().putString("stars", v.sorted().joinToString(",")).apply()

    var hideDetailsLocked: Boolean
        get() = settings.getBoolean("hideDetailsLocked", false)
        set(v) = settings.edit().putBoolean("hideDetailsLocked", v).apply()

    var welcomeDone: Boolean
        get() = settings.getBoolean("welcomeDone", false)
        set(v) = settings.edit().putBoolean("welcomeDone", v).apply()

    var noCityLineDismissed: Boolean
        get() = settings.getBoolean("noCityLineDismissed", false)
        set(v) = settings.edit().putBoolean("noCityLineDismissed", v).apply()

    var backupCardDismissed: Boolean
        get() = settings.getBoolean("backupCardDismissed", false)
        set(v) = settings.edit().putBoolean("backupCardDismissed", v).apply()

    /** Epoch millis of the last month-start update from the Qatif Astronomy Society calendar; 0 = never. */
    var qasSyncedAt: Long
        get() = settings.getLong("qasSyncedAt", 0L)
        set(v) = settings.edit().putLong("qasSyncedAt", v).apply()

    var backupIncludeImages: Boolean
        get() = settings.getBoolean("backupIncludeImages", true)
        set(v) = settings.edit().putBoolean("backupIncludeImages", v).apply()

    /** Prayers with an adhan alert (names of [com.abu3lhassan.daydan.astro.Prayer]); none until the person turns one on. */
    var adhan: Set<String>
        get() = calendar.getString("adhan", "")!!.split(',').filter { it.isNotBlank() }.toSet()
        set(v) = calendar.edit().putString("adhan", v.sorted().joinToString(",")).apply()

    /** The tasbih ([com.abu3lhassan.daydan.prayer.Tasbih.encode]); older versions kept only a count and a target. */
    var tasbih: String
        get() = settings.getString("tasbih", null) ?: run {
            val t = settings.getInt("tasbihTarget", 33)
            "${if (t == 0) "f" else "s$t"}|${settings.getInt("tasbihCount", 0)}|0|0|0"
        }
        set(v) = settings.edit().putString("tasbih", v).remove("tasbihCount").remove("tasbihTarget").apply()

    var notificationsAsked: Boolean
        get() = device.getBoolean("notificationsAsked", false)
        set(v) = device.edit().putBoolean("notificationsAsked", v).apply()

    companion object {
        const val DEVICE_FILE = "daydan_device"
        /** occasion ids starred by default (ids from occasions.json) */
        val DEFAULT_STARS = setOf("ramadan-start", "eid-fitr", "eid-adha", "ghadir", "ashura")
    }
}
