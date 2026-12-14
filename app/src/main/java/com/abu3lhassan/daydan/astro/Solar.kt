package com.abu3lhassan.daydan.astro

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Sun position and the time the sun reaches a given altitude, from the standard low-precision
 * almanac formulas (Meeus / NOAA, accurate to about a minute between 1950 and 2050).
 * Phase 1 uses maghrib only; Phase 2 prayer times reuse [timeAtAltitude].
 */
object Solar {
    /** Ja'fari maghrib: the sun 4 degrees below the horizon after sunset. */
    const val MAGHRIB_DEPRESSION = 4.0

    /** Standard sunset: upper limb on the horizon with refraction. */
    const val SUNSET_ALTITUDE = -0.833

    /** Where the sun never reaches -4 degrees (summer at high latitudes) maghrib is sunset plus this many minutes. */
    const val HIGH_LATITUDE_MAGHRIB_MINUTES = 17L

    fun maghrib(date: LocalDate, lat: Double, lon: Double, zone: ZoneId): ZonedDateTime? =
        timeAtAltitude(date, lat, lon, zone, -MAGHRIB_DEPRESSION, rising = false)
            ?: sunset(date, lat, lon, zone)?.plusMinutes(HIGH_LATITUDE_MAGHRIB_MINUTES)

    fun sunset(date: LocalDate, lat: Double, lon: Double, zone: ZoneId): ZonedDateTime? =
        timeAtAltitude(date, lat, lon, zone, SUNSET_ALTITUDE, rising = false)

    /**
     * Local time on [date] when the sun's centre is at [altitudeDeg] (negative = below the horizon),
     * in the morning ([rising]) or the evening. Null when the sun never reaches that altitude that day.
     */
    fun timeAtAltitude(
        date: LocalDate, lat: Double, lon: Double, zone: ZoneId, altitudeDeg: Double, rising: Boolean
    ): ZonedDateTime? {
        // Julian day at 0h UT of the date
        val jd0 = julianDay(date)
        var utcHours = if (rising) 6.0 - lon / 15.0 else 18.0 - lon / 15.0
        repeat(3) {
            val (decl, eqt) = sunPosition(jd0 + utcHours / 24.0)
            val noonUtc = 12.0 - eqt - lon / 15.0
            val cosH = (sin(rad(altitudeDeg)) - sin(rad(decl)) * sin(rad(lat))) / (cos(rad(decl)) * cos(rad(lat)))
            if (cosH < -1.0 || cosH > 1.0) return null
            val h = deg(acos(cosH)) / 15.0
            utcHours = if (rising) noonUtc - h else noonUtc + h
        }
        val seconds = Math.round(utcHours * 3600.0)
        return LocalDateTime.of(date, LocalTime.MIDNIGHT).plusSeconds(seconds)
            .atZone(java.time.ZoneOffset.UTC).withZoneSameInstant(zone)
    }

    /**
     * Sun declination (degrees) and equation of time (hours) at Julian day [jd] (UT; the few seconds to TT do not show in minutes).
     * Meeus' low-order series with nutation and aberration, as in NOAA's solar calculator: a few seconds of time.
     */
    fun sunPosition(jd: Double): Pair<Double, Double> {
        val t = (jd - 2451545.0) / 36525.0
        val l0 = fixAngle(280.46646 + t * (36000.76983 + t * 0.0003032))
        val m = rad(357.52911 + t * (35999.05029 - 0.0001537 * t))
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
        val c = sin(m) * (1.914602 - t * (0.004817 + 0.000014 * t)) + sin(2 * m) * (0.019993 - 0.000101 * t) + sin(3 * m) * 0.000289
        val omega = rad(125.04 - 1934.136 * t)
        val lambda = rad(l0 + c - 0.00569 - 0.00478 * sin(omega))
        val eps = 23.0 + (26.0 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0 + 0.00256 * cos(omega)
        val decl = deg(asin(sin(rad(eps)) * sin(lambda)))
        val y = kotlin.math.tan(rad(eps / 2)).let { it * it }
        val l = rad(l0)
        val eqtMinutes = 4 * deg(y * sin(2 * l) - 2 * e * sin(m) + 4 * e * y * sin(m) * cos(2 * l) - 0.5 * y * y * sin(4 * l) - 1.25 * e * e * sin(2 * m))
        return decl to eqtMinutes / 60.0
    }

    fun julianDay(date: LocalDate): Double {
        var y = date.year
        var m = date.monthValue
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + date.dayOfMonth + b - 1524.5
    }

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun fixAngle(a: Double) = a - 360.0 * floor(a / 360.0)
    private fun fixHour(a: Double) = a - 24.0 * floor(a / 24.0)
}
