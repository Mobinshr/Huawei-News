package com.mobinshr.huaweinews

import android.icu.util.Calendar
import android.icu.util.PersianCalendar
import java.time.Instant
import java.util.Locale

/** Parses the timestamp supplied by Telegram's ISO-8601 datetime attribute. */
object NewsTimestampParser {
    fun parse(value: String): Instant? =
        runCatching { Instant.parse(value.trim()) }.getOrNull()
}

/** Formats the original publication instant as a Jalali date and local device time. */
object NewsDateFormatter {
    private val persianMonths = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    fun format(publishedAt: String): String? {
        val instant = NewsTimestampParser.parse(publishedAt) ?: return null
        val calendar = PersianCalendar().apply {
            // PersianCalendar uses the device's default time zone.
            timeInMillis = instant.toEpochMilli()
        }
        val month = calendar.get(Calendar.MONTH)
        val monthName = persianMonths.getOrNull(month) ?: return null
        return String.format(
            Locale.US,
            "%02d %s %04d · %02d:%02d",
            calendar.get(Calendar.DAY_OF_MONTH),
            monthName,
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE)
        )
    }
}
