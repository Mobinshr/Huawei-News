package com.mobinshr.huaweinews

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** Parses the timestamp supplied by Telegram's ISO-8601 datetime attribute. */
object NewsTimestampParser {
    fun parse(value: String): Instant? =
        runCatching { Instant.parse(value.trim()) }.getOrNull()
}

data class JalaliDate(
    val year: Int,
    val month: Int,
    val day: Int
)

/** Gregorian-to-Jalali conversion using integer calendar arithmetic. */
object JalaliCalendar {
    private val gregorianMonthDays = intArrayOf(
        0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334
    )

    fun fromGregorian(year: Int, month: Int, day: Int): JalaliDate {
        require(month in 1..12) { "Gregorian month must be between 1 and 12." }
        require(day in 1..31) { "Gregorian day is out of range." }

        var gy = year
        var jy = if (gy > 1600) {
            gy -= 1600
            979
        } else {
            gy -= 621
            0
        }

        val adjustedYear = if (month > 2) gy + 1 else gy
        var days = 365 * gy +
            (adjustedYear + 3) / 4 -
            (adjustedYear + 99) / 100 +
            (adjustedYear + 399) / 400 -
            80 + day + gregorianMonthDays[month - 1]

        jy += 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461

        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }

        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + days / 31
            jd = 1 + days % 31
        } else {
            jm = 7 + (days - 186) / 30
            jd = 1 + (days - 186) % 30
        }

        return JalaliDate(jy, jm, jd)
    }
}

/** Formats the original publication instant as a Jalali date and local device time. */
object NewsDateFormatter {
    private val persianMonths = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    fun format(publishedAt: String): String? {
        val instant = NewsTimestampParser.parse(publishedAt) ?: return null
        val localDateTime = ZonedDateTime.ofInstant(instant, ZoneId.systemDefault())
        val jalali = JalaliCalendar.fromGregorian(
            localDateTime.year,
            localDateTime.monthValue,
            localDateTime.dayOfMonth
        )
        val monthName = persianMonths.getOrNull(jalali.month - 1) ?: return null
        return String.format(
            Locale.US,
            "%02d %s %04d · %02d:%02d",
            jalali.day,
            monthName,
            jalali.year,
            localDateTime.hour,
            localDateTime.minute
        )
    }
}
