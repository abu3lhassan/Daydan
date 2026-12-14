package com.abu3lhassan.daydan.ui

import com.abu3lhassan.daydan.calendar.HijriYmd
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Dates and words of the new screens, Arabic and English, Latin digits as in the rest of the app. */
object DaydanText {
    private val ar: Locale = Locale.forLanguageTag("ar-u-nu-latn")

    fun locale(arabic: Boolean): Locale = if (arabic) ar else Locale.ENGLISH

    private val monthsAr = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "شهر رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )
    private val monthsEn = listOf(
        "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qa'dah", "Dhu al-Hijjah"
    )

    fun hijriMonth(month: Int, arabic: Boolean) = (if (arabic) monthsAr else monthsEn)[(month - 1).coerceIn(0, 11)]

    /** "20 جمادى الآخرة" / "20 Jumada al-Akhirah" */
    fun hijriDayMonth(day: Int, month: Int, arabic: Boolean) = "$day ${hijriMonth(month, arabic)}"

    fun hijriFull(ymd: HijriYmd, arabic: Boolean) = "${hijriDayMonth(ymd.day, ymd.month, arabic)} ${ymd.year}" + if (arabic) " هـ" else " AH"

    fun weekday(date: LocalDate, arabic: Boolean): String = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale(arabic))

    /** "11 ديسمبر 2026" / "11 Dec 2026" */
    fun gregorian(date: LocalDate, arabic: Boolean): String =
        date.format(DateTimeFormatter.ofPattern(if (arabic) "d MMMM yyyy" else "d MMM yyyy", locale(arabic)))

    fun gregorianShort(date: LocalDate, arabic: Boolean): String =
        date.format(DateTimeFormatter.ofPattern(if (arabic) "d MMMM" else "d MMM", locale(arabic)))

    fun gregorianMonth(date: LocalDate, arabic: Boolean): String =
        date.format(DateTimeFormatter.ofPattern("MMMM", locale(arabic)))

    fun time(t: LocalTime, arabic: Boolean): String = t.format(DateTimeFormatter.ofPattern("h:mm a", locale(arabic)))

    fun days(n: Long, arabic: Boolean): String = when {
        n == 0L -> if (arabic) "اليوم" else "Today"
        !arabic -> if (n == 1L) "1 day" else "$n days"
        n == 1L -> "يوم واحد"
        n == 2L -> "يومان"
        n in 3..10 -> "$n أيام"
        else -> "$n يومًا"
    }

    fun t(arabic: Boolean, ar: String, en: String) = if (arabic) ar else en
}
