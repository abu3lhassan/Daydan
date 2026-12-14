package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.astro.CompassMath
import com.abu3lhassan.daydan.prayer.Tasbih
import com.abu3lhassan.daydan.prayer.TasbihMode
import com.abu3lhassan.daydan.prayer.TasbihStep
import com.abu3lhassan.daydan.settings.CITIES
import com.abu3lhassan.daydan.settings.Places
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerToolsTest {
    // ------------------------------------------------------------------ location

    @Test fun nearestCityWithinReach() {
        val (c, km) = Places.nearest(26.57, 50.02)!!
        assertEquals("Qatif", c.en); assertTrue("$km", km < 10)
        assertEquals("Manama", Places.nearest(26.21, 50.58)!!.first.en)
    }

    @Test fun farFromAnyCityHasNoName() {
        assertNull(Places.nearest(0.0, -30.0, maxKm = 40.0))
    }

    @Test fun gpsFixIsNamedAfterTheNearbyCityAndKeepsItsOwnPoint() {
        val saved = Places.fromFix(26.5711, 50.0123, arabic = true)
        assertEquals("القطيف · موقعي", saved.name)
        assertEquals(26.5711, saved.lat, 1e-9); assertEquals(50.0123, saved.lon, 1e-9)
        assertEquals("My location", Places.fromFix(0.0, -30.0, arabic = false).name)
    }

    @Test fun distanceToTheKaabaFromQatif() {
        val km = Places.distanceKm(26.56, 50.01, 21.4225, 39.8262)
        assertTrue("$km", km in 1150.0..1220.0)
        assertTrue(CITIES.isNotEmpty())
    }

    @Test fun coordinatesFromGoogleMapsLinksAndPastedText() {
        fun at(t: String) = Places.coordinatesIn(t)
        assertEquals(26.5711 to 50.0123, at("26.5711, 50.0123"))
        assertEquals(26.5711 to 50.0123, at("https://www.google.com/maps/place/Qatif/@26.5711,50.0123,15z/data=!3m1"))
        assertEquals(26.57 to 50.01, at("https://www.google.com/maps/place/X/data=!4m6!3m5!1s0x0:0x0!8m2!3d26.57!4d50.01"))
        assertEquals(26.56 to 50.01, at("https://maps.google.com/?q=26.56,50.01"))
        assertEquals(26.56 to 50.01, at("geo:26.56,50.01?q=26.56,50.01(Home)"))
        assertEquals(26.56 to -0.13, at("https://maps.google.com/maps?ll=26.56,-0.13&z=12"))
        // short links carry no point until opened online (MapsLink)
        assertNull(at("https://maps.app.goo.gl/AbCdEf123"))
        assertNull(at("حسينية الرسول"))
        assertNull(at("95.0, 50.0"))
    }

    // ------------------------------------------------------------------ compass

    @Test fun shortestTurnCrossesNorthTheShortWay() {
        assertEquals(2f, CompassMath.delta(359f, 1f), 1e-4f)
        assertEquals(-2f, CompassMath.delta(1f, 359f), 1e-4f)
        assertEquals(-90f, CompassMath.delta(90f, 0f), 1e-4f)
    }

    @Test fun smoothingNeverSpinsAroundNorth() {
        var h = 350f
        repeat(20) { h = CompassMath.smooth(h, 10f, 0.3f) }
        assertTrue("$h", h > 9f && h < 11f || CompassMath.delta(h, 10f) in -1f..1f)
        // a step from 359 to 1 moves forward a little, not back around the dial
        val s = CompassMath.smooth(359f, 1f, 0.5f)
        assertTrue("$s", s >= 359.9f || s <= 0.1f)
    }

    @Test fun unwrappedAngleKeepsAnimationContinuous() {
        // displayed rotation goes 358 -> 362 (not back to 2) when the heading crosses north
        assertEquals(362f, CompassMath.unwrap(358f, 2f), 1e-4f)
        assertEquals(-2f, CompassMath.unwrap(1f, 358f), 1e-4f)
    }

    @Test fun turnHintSaysWhichWayAndHowFar() {
        // qibla at 245°, phone facing 230°: turn right 15°
        assertEquals(15f, CompassMath.delta(230f, 245f), 1e-4f)
        assertTrue(CompassMath.aligned(244f, 245f)); assertTrue(!CompassMath.aligned(239f, 245f))
    }

    @Test fun alignmentHoldsThroughSensorJitter() {
        // enters at 3 degrees, lets go only past 6, so a jittery magnetometer does not buzz on and off
        assertTrue(!CompassMath.aligned(240f, 245f, wasAligned = false))
        assertTrue(CompassMath.aligned(240f, 245f, wasAligned = true))
        assertTrue(!CompassMath.aligned(238f, 245f, wasAligned = true))
    }

    // ------------------------------------------------------------------ tasbih

    @Test fun countsToTargetAndMarksEachRound() {
        var t = Tasbih(TasbihMode.Single(33))
        val steps = (1..33).map { t = t.tap(); t.lastStep }
        assertEquals(TasbihStep.Tick, steps[0]); assertEquals(TasbihStep.RoundDone, steps[32])
        assertEquals(33, t.count); assertEquals(1, t.rounds)
        t = t.tap(); assertEquals(1, t.count); assertEquals(1, t.rounds)
    }

    @Test fun zahraSequenceRunsThirtyFourThenThirtyThreeThenThirtyThree() {
        var t = Tasbih(TasbihMode.Zahra)
        repeat(34) { t = t.tap() }
        assertEquals(TasbihStep.PhraseDone, t.lastStep); assertEquals(1, t.phrase); assertEquals(0, t.count)
        repeat(33) { t = t.tap() }
        assertEquals(2, t.phrase)
        repeat(32) { t = t.tap() }
        t = t.tap()
        assertEquals(TasbihStep.AllDone, t.lastStep); assertEquals(100, t.total)
        assertEquals(Tasbih.ZAHRA.map { it.second }, listOf(34, 33, 33))
    }

    @Test fun undoStepsBackAcrossAPhrase() {
        var t = Tasbih(TasbihMode.Zahra)
        repeat(34) { t = t.tap() }
        t = t.undo()
        assertEquals(0, t.phrase); assertEquals(33, t.count)
        assertEquals(Tasbih(TasbihMode.Zahra), Tasbih(TasbihMode.Zahra).undo())
    }

    @Test fun freeModeKeepsCounting() {
        var t = Tasbih(TasbihMode.Free)
        repeat(250) { t = t.tap() }
        assertEquals(250, t.count); assertEquals(TasbihStep.Tick, t.lastStep)
    }

    @Test fun savesAndRestores() {
        var t = Tasbih(TasbihMode.Zahra)
        repeat(40) { t = t.tap() }
        assertEquals(t.copy(lastStep = TasbihStep.None), Tasbih.decode(t.encode()))
        assertEquals(Tasbih(TasbihMode.Single(33)), Tasbih.decode("junk"))
    }
}
