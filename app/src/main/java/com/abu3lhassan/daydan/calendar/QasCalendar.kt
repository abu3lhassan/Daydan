package com.abu3lhassan.daydan.calendar

import java.time.Instant
import java.time.LocalDate

/**
 * Month starts from the Qatif Astronomy Society's yearly calendar (qasweb.org/calendar), published as an Excel file:
 * one sheet per Hijri month, with the society's day "01" and its civil date in the day table.
 * They come in as EXPECTED: the society computes them and says itself it does not establish months,
 * so the crescent card still asks at each month's end, and the person's own answers are never replaced.
 */
object QasCalendar {
    private val SHEETS = listOf("محرم", "صفر", "ربيع1", "ربيع2", "جمادى1", "جمادى2", "رجب", "شعبان", "رمضان", "شوال", "ذوالقعدة", "ذوالحجة")
    private val YMD = Regex("""^\s*(\d{4})/(\d{1,2})/(\d{1,2})\s*$""")
    private val MD = Regex("""^\s*(\d{1,2})/(\d{1,2})\s*$""")

    fun url(hijriYear: Int) = "https://qasweb.org/files/calendars/$hijriYear.xls"

    /** The file's bytes, or null when offline, missing (a year not published yet) or larger than [maxBytes]. */
    fun download(url: String, maxBytes: Int = 8 shl 20): ByteArray? { return try {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Daydan")
        try {
            if (c.responseCode !in 200..299) null
            else c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 shl 10)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } finally { c.disconnect() }
    } catch (_: java.io.IOException) { null } }

    /** (hijri year, month, civil date of day 1) for every month sheet that reads cleanly. */
    fun starts(hijriYear: Int, sheets: List<Pair<String, Map<Pair<Int, Int>, Any>>>): List<Triple<Int, Int, LocalDate>> =
        sheets.mapNotNull { (name, cells) ->
            val month = SHEETS.indexOf(name.replace(" ", "")) + 1
            if (month == 0) return@mapNotNull null
            val conj = YMD.find(cells[7 to 1]?.toString() ?: "") ?: return@mapNotNull null
            val dayOneRow = (8..40).firstOrNull { r -> cells[r to 2]?.toString()?.trim()?.toIntOrNull() == 1 } ?: return@mapNotNull null
            val md = MD.find(cells[dayOneRow to 4]?.toString() ?: "") ?: return@mapNotNull null
            val conjDate = runCatching { LocalDate.of(conj.groupValues[1].toInt(), conj.groupValues[2].toInt(), conj.groupValues[3].toInt()) }.getOrNull() ?: return@mapNotNull null
            val m = md.groupValues[1].toInt(); val d = md.groupValues[2].toInt()
            // day 1 follows the conjunction by a few days, which may cross into January
            val year = if (m < conjDate.monthValue) conjDate.year + 1 else conjDate.year
            val start = runCatching { LocalDate.of(year, m, d) }.getOrNull() ?: return@mapNotNull null
            if (start.isBefore(conjDate) || start.isAfter(conjDate.plusDays(4))) return@mapNotNull null
            Triple(hijriYear, month, start)
        }.sortedBy { it.second }

    /**
     * Adds or refreshes EXPECTED rows; CONFIRMED rows stay, and a row that would break the table is left out.
     * Returns the table and how many of the society's months could not be used as published (they differ from a
     * confirmed month, or would break the 29/30-day table), so the screen can say so instead of "up to date".
     */
    fun merge(rows: List<MonthStart>, starts: List<Triple<Int, Int, LocalDate>>, now: Instant): Pair<List<MonthStart>, Int> {
        var skipped = 0
        val table = starts.fold(rows) { table, (y, m, date) ->
            val existing = table.firstOrNull { it.hijriYear == y && it.hijriMonth == m }
            when {
                existing?.startDate == date -> table
                existing?.status == MonthStartStatus.CONFIRMED -> { skipped++; table }
                else -> {
                    val (next, error) = MonthStartRules.upsert(table, MonthStart(y, m, date, MonthStartStatus.EXPECTED, now))
                    if (error != null) skipped++
                    next
                }
            }
        }
        return table to skipped
    }
}
