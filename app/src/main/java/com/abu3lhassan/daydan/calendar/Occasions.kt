package com.abu3lhassan.daydan.calendar

import com.abu3lhassan.daydan.core.JObj
import com.abu3lhassan.daydan.core.JsonTree
import com.abu3lhassan.daydan.countdown.Countdown
import com.abu3lhassan.daydan.countdown.CountdownTarget
import com.abu3lhassan.daydan.countdown.Repeat
import java.time.Instant

data class OccasionSource(val book: String, val month: Int, val day: Int, val quote: String)

/** A religious occasion from res/raw/occasions.json (filled only from the review Ali approves). */
data class Occasion(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val kind: String,
    val sources: List<OccasionSource>,
    val localMonth: Int?,
    val localDay: Int?,
) {
    /** The date the calendar shows: the local practice when Ali filled it, otherwise al-Mufid's. */
    val month: Int get() = localMonth ?: sources.first { it.book == "mufid" }.month
    val day: Int get() = localDay ?: sources.first { it.book == "mufid" }.day
    val displayDate: String get() = if (localMonth != null) "local" else "mufid"

    /** Other reported dates, for the «وقيل» line. */
    val otherDates: List<OccasionSource> get() = sources.filter { it.month != month || it.day != day }

    fun title(arabic: Boolean) = if (arabic) titleAr else titleEn

    fun asCountdown() = Countdown("occ:$id", titleAr, CountdownTarget.Hijri(month, day, null), Repeat.YEARLY, null, "gold", Instant.EPOCH)
}

object Occasions {
    val BOOKS = setOf("mufid", "bahai")

    /** Parses the bundled list. An entry that breaks a rule is a build mistake, so it throws (the unit test catches it). */
    fun parse(json: String): List<Occasion> {
        @Suppress("UNCHECKED_CAST")
        val list = JsonTree.parse(json) as? List<Any?> ?: error("occasions.json must be an array")
        return list.map { raw ->
            @Suppress("UNCHECKED_CAST")
            val o = JObj(raw as Map<String, Any?>)
            val local = o.obj("localPractice")
            val occ = Occasion(
                id = o.str("id"), titleAr = o.str("titleAr"), titleEn = o.str("titleEn"), kind = o.str("kind"),
                sources = o.objs("sources").map { OccasionSource(it.str("book"), it.obj("date")!!.int("month"), it.obj("date")!!.int("day"), it.str("quote")) },
                localMonth = local?.int("month"), localDay = local?.int("day"),
            )
            require(occ.id.isNotBlank() && occ.titleAr.isNotBlank() && occ.titleEn.isNotBlank()) { "occasion ${occ.id}: both titles needed" }
            require(occ.sources.isNotEmpty() && occ.sources.all { it.book in BOOKS && it.quote.isNotBlank() && it.month in 1..12 && it.day in 1..30 }) {
                "occasion ${occ.id}: needs a source from al-Mufid or al-Baha'i with its quote"
            }
            require(occ.sources.any { it.book == "mufid" } || local != null) { "occasion ${occ.id}: no date to show" }
            require(o.str("displayDate", occ.displayDate) == occ.displayDate) { "occasion ${occ.id}: displayDate must be local only with localPractice" }
            occ
        }.also { all -> require(all.map { it.id }.toSet().size == all.size) { "duplicate occasion id" } }
    }

    fun on(occasions: List<Occasion>, month: Int, day: Int) = occasions.filter { it.month == month && it.day == day }
}
