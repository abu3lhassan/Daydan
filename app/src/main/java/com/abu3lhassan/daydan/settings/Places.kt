package com.abu3lhassan.daydan.settings

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Naming a GPS fix offline: the nearest bundled city, without sending the position anywhere. Pure. */
object Places {
    private const val EARTH_KM = 6371.0088

    /** Great-circle distance in kilometres. */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dp = p2 - p1; val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * EARTH_KM * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** The closest bundled city and its distance, or null when none is within [maxKm]. */
    fun nearest(lat: Double, lon: Double, maxKm: Double = 25.0): Pair<City, Double>? =
        CITIES.map { it to distanceKm(lat, lon, it.lat, it.lon) }.minByOrNull { it.second }?.takeIf { it.second <= maxKm }

    private const val NUM = """(-?\d{1,3}(?:\.\d+)?)"""
    // most specific first: a pin's own point (!3d…!4d…) beats the map view (@…)
    private val PATTERNS = listOf(
        Regex("""!3d$NUM!4d$NUM"""),
        Regex("""[?&](?:q|ll|query|destination|center)=$NUM,\s*$NUM"""),
        Regex("""geo:$NUM,$NUM"""),
        Regex("""@$NUM,$NUM"""),
        Regex("""^\s*$NUM\s*[,،]\s*$NUM\s*$"""),
    )

    /**
     * Coordinates in a Google Maps link, a geo: link or pasted "lat, lon" text, or null.
     * Short links (maps.app.goo.gl) carry no coordinates until opened online, so they give null.
     */
    fun coordinatesIn(text: String): Pair<Double, Double>? {
        for (p in PATTERNS) {
            val m = p.find(text) ?: continue
            val lat = m.groupValues[1].toDoubleOrNull() ?: continue
            val lon = m.groupValues[2].toDoubleOrNull() ?: continue
            if (lat in -90.0..90.0 && lon in -180.0..180.0) return lat to lon
        }
        return null
    }

    /** A saved place from a fix: the exact point, named after the nearby city when there is one. */
    fun fromFix(lat: Double, lon: Double, arabic: Boolean, mine: String = if (arabic) "موقعي" else "My location"): SavedCity {
        val near = nearest(lat, lon)?.first?.name(arabic)
        return SavedCity(if (near != null) "$near · $mine" else mine, lat, lon)
    }
}
