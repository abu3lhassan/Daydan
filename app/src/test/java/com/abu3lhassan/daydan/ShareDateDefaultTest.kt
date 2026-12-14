package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.events.ShareTimes
import com.abu3lhassan.daydan.events.dateFor
import com.abu3lhassan.daydan.events.defaultShareDate
import com.abu3lhassan.daydan.events.formatEventDate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class ShareDateDefaultTest {
    // 2026-12-10 22:30 UTC is already Friday 11 December in Riyadh
    private val clock = Clock.fixed(Instant.parse("2026-12-10T22:30:00Z"), ZoneId.of("Asia/Riyadh"))

    @Test fun defaultIsTodayInTheDeviceZone() {
        assertEquals("2026-12-11", defaultShareDate(clock))
        assertEquals("2026-12-10", defaultShareDate(Clock.fixed(Instant.parse("2026-12-10T22:30:00Z"), ZoneId.of("Europe/London"))))
    }

    @Test fun defaultShowsTheWeekdayInBothLanguages() {
        assertEquals("الجمعة 11 ديسمبر 2026", formatEventDate(defaultShareDate(clock), "ar"))
        assertEquals("Friday, December 11, 2026", formatEventDate(defaultShareDate(clock), "en"))
    }

    @Test fun aChangedDateIsForThatShareOnly() {
        val event = sampleEvent().copy(date = "2026-12-20")
        val share = ShareTimes(event.time, event.openingTime, date = "2026-12-25")
        assertEquals("2026-12-25", share.dateFor(event))
        // the saved event keeps its date, and the next share starts from today again
        assertEquals("2026-12-20", event.date)
        assertEquals("2026-12-11", defaultShareDate(clock))
    }

    private fun sampleEvent() = com.abu3lhassan.daydan.events.ShareEvent(
        id = "ev", type = "prayer", title = "صلاة", placeId = null,
        place = com.abu3lhassan.daydan.events.PlaceSnapshot("بيت", "حي", "https://maps.app.goo.gl/x"),
        host = "", date = "2026-12-20", time = "18:30", openingTime = "", prayer = "", imamLine = "", description = "",
        notes = "", templateId = "builtin-prayer-ar", language = "ar", invitationText = "", textEdited = false, createdAt = 1L, updatedAt = 1L
    )
}
