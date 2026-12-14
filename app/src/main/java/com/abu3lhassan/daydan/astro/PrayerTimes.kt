package com.abu3lhassan.daydan.astro

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

enum class Prayer { AstronomicalDawn, Fajr, Sunrise, Dhuhr, Asr, Sunset, Maghrib, Midnight }

/**
 * Ja'fari prayer times as the Qatif Astronomy Society prints them (qasweb.org, 1447 calendar; see QatifCalendarTest):
 * fajr at 15.5 degrees below the horizon, maghrib at 4 degrees after sunset, dhuhr at true solar noon,
 * asr when a shadow equals its object plus the noon shadow, and the legal midnight halfway from sunset to the next fajr.
 * Astronomical dawn (18 degrees) is shown for reference: the first light, before the true dawn.
 */
object PrayerTimes {
    /** Fitted to the society's calendar over all 355 days of 1447; see QatifCalendarTest for how close each time comes. */
    const val FAJR_DEPRESSION = 15.5
    const val ASTRONOMICAL_DAWN_DEPRESSION = 18.0

    /** Prayers that carry an adhan alert. */
    val ADHAN = listOf(Prayer.Fajr, Prayer.Dhuhr, Prayer.Maghrib)

    /**
     * Sunrise and sunset: the sun's upper edge on the horizon, with refraction and a little dip.
     * Fitted to the society's calendar (the textbook -0.833 runs about half a minute short at both ends of the day).
     */
    const val HORIZON_ALTITUDE = -0.96

    /** One day's sun, taken at the moment of each time, as the society's calendar does. */
    private class SunDay(date: LocalDate, private val lat: Double, private val lon: Double, private val zone: ZoneId) {
        private val midnightUtc = LocalDateTime.of(date, LocalTime.MIDNIGHT).atZone(ZoneOffset.UTC)
        private val jd0 = Solar.julianDay(date)
        private fun at(utcHours: Double): ZonedDateTime = midnightUtc.plusSeconds(Math.round(utcHours * 3600.0)).withZoneSameInstant(zone)
        private fun sun(utcHours: Double) = Solar.sunPosition(jd0 + utcHours / 24.0)
        private val noonUtcHours: Double = run {
            var t = 12.0 - lon / 15.0
            repeat(2) { t = 12.0 - sun(t).second - lon / 15.0 }
            t
        }
        val noon: ZonedDateTime get() = at(noonUtcHours)

        /** Hours from noon until the sun's centre is at [altitude] degrees; null if it never gets there. */
        private fun hours(altitude: Double, declination: Double): Double? {
            val la = Math.toRadians(lat); val de = Math.toRadians(declination)
            val cosH = (sin(Math.toRadians(altitude)) - sin(la) * sin(de)) / (cos(la) * cos(de))
            if (cosH < -1.0 || cosH > 1.0) return null
            return Math.toDegrees(kotlin.math.acos(cosH)) / 15.0
        }

        /** When the sun is at [altitude] (which may depend on the declination, for asr), before noon or after. */
        fun at(morning: Boolean, altitude: (Double) -> Double): ZonedDateTime? {
            var t = noonUtcHours
            repeat(3) {
                val (d, eqt) = sun(t)
                val h = hours(altitude(d), d) ?: return null
                t = 12.0 - eqt - lon / 15.0 + if (morning) -h else h
            }
            return at(t)
        }
        fun morning(altitude: Double) = at(true) { altitude }
        fun evening(altitude: Double) = at(false) { altitude }
    }

    /** Times are shown, compared and alarmed to the minute, so they are kept to the nearest minute. */
    private fun ZonedDateTime.toMinute(): ZonedDateTime = plusSeconds(30).truncatedTo(java.time.temporal.ChronoUnit.MINUTES)

    fun forDay(date: LocalDate, lat: Double, lon: Double, zone: ZoneId): Map<Prayer, ZonedDateTime> {
        val day = SunDay(date, lat, lon, zone)
        val dhuhr = day.noon
        val sunrise = day.morning(HORIZON_ALTITUDE) ?: dhuhr.minusHours(6)
        val sunset = day.evening(HORIZON_ALTITUDE) ?: dhuhr.plusHours(6)
        val fajr = fajr(day, date, lat, lon, zone, sunrise)
        val tomorrow = SunDay(date.plusDays(1), lat, lon, zone)
        val nextFajr = fajr(tomorrow, date.plusDays(1), lat, lon, zone, tomorrow.morning(HORIZON_ALTITUDE) ?: sunrise.plusDays(1))
        val midnight = sunset.plus(Duration.between(sunset, nextFajr).dividedBy(2))
        // asr: a shadow as long as its object plus the noon shadow
        val asr = day.at(false) { d -> Math.toDegrees(kotlin.math.atan(1.0 / (1.0 + tan(Math.toRadians(kotlin.math.abs(lat - d)))))) }
            ?: dhuhr.plus(Duration.between(dhuhr, sunset).dividedBy(2))
        val times = linkedMapOf(
            Prayer.AstronomicalDawn to (day.morning(-ASTRONOMICAL_DAWN_DEPRESSION) ?: fajr), Prayer.Fajr to fajr,
            Prayer.Sunrise to sunrise, Prayer.Dhuhr to dhuhr, Prayer.Asr to asr, Prayer.Sunset to sunset,
            Prayer.Maghrib to (day.evening(-Solar.MAGHRIB_DEPRESSION) ?: sunset.plusMinutes(Solar.HIGH_LATITUDE_MAGHRIB_MINUTES)),
            Prayer.Midnight to midnight,
        )
        times.replaceAll { _, t -> t.toMinute() }
        return times
    }

    // shortcut: where the sun never reaches the fajr depression (high-latitude summer) fajr is sunrise minus a seventh of the night; a marja-specific rule would replace it
    private fun fajr(day: SunDay, date: LocalDate, lat: Double, lon: Double, zone: ZoneId, sunrise: ZonedDateTime): ZonedDateTime =
        day.morning(-FAJR_DEPRESSION) ?: run {
            val prevSunset = SunDay(date.minusDays(1), lat, lon, zone).evening(HORIZON_ALTITUDE) ?: sunrise.minusHours(12)
            sunrise.minus(Duration.between(prevSunset, sunrise).dividedBy(7))
        }

    /** True solar noon: the sun on the local meridian. */
    fun noon(date: LocalDate, lon: Double, zone: ZoneId): ZonedDateTime {
        val jd0 = Solar.julianDay(date)
        var utc = 12.0 - lon / 15.0
        repeat(2) { utc = 12.0 - Solar.sunPosition(jd0 + utc / 24.0).second - lon / 15.0 }
        return LocalDateTime.of(date, LocalTime.MIDNIGHT).plusSeconds(Math.round(utc * 3600.0)).atZone(ZoneOffset.UTC).withZoneSameInstant(zone)
    }

    /** The next of [which] strictly after [now] (today or tomorrow). */
    fun next(now: ZonedDateTime, lat: Double, lon: Double, which: Set<Prayer>): Pair<Prayer, ZonedDateTime> {
        for (day in 0L..1L) {
            forDay(now.toLocalDate().plusDays(day), lat, lon, now.zone).entries
                .filter { it.key in which && it.value.isAfter(now) }
                .minByOrNull { it.value }?.let { return it.key to it.value }
        }
        error("no prayer within two days")
    }
}

object Qibla {
    private const val KAABA_LAT = 21.4225
    private const val KAABA_LON = 39.8262

    /** Great-circle bearing from the place to the Kaaba, degrees clockwise from true north. */
    fun bearing(lat: Double, lon: Double): Double {
        val p1 = Math.toRadians(lat); val p2 = Math.toRadians(KAABA_LAT)
        val dl = Math.toRadians(KAABA_LON - lon)
        val b = Math.toDegrees(atan2(sin(dl), cos(p1) * tan(p2) - sin(p1) * cos(dl)))
        return (b + 360.0) % 360.0
    }
}

data class MoonState(val ageDays: Double, val illumination: Double, val waxing: Boolean)

object MoonPhase {
    const val SYNODIC = 29.530588853
    private val REFERENCE_NEW_MOON = Instant.parse("2000-01-06T18:14:00Z")

    // shortcut: mean synodic month from one reference new moon, off by up to ~half a day; fine for a phase picture, not for sighting
    fun at(t: Instant): MoonState {
        val days = (t.epochSecond - REFERENCE_NEW_MOON.epochSecond) / 86400.0
        val age = days - SYNODIC * floor(days / SYNODIC)
        val illum = (1 - cos(2 * PI * age / SYNODIC)) / 2
        return MoonState(age, illum, age < SYNODIC / 2)
    }

    /** Next new and full moon after [t] (mean values). */
    fun nextNew(t: Instant): Instant = t.plusSeconds(((SYNODIC - at(t).ageDays) * 86400).toLong())
    fun nextFull(t: Instant): Instant {
        val age = at(t).ageDays
        val wait = if (age < SYNODIC / 2) SYNODIC / 2 - age else SYNODIC * 1.5 - age
        return t.plusSeconds((wait * 86400).toLong())
    }
}
