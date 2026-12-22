package com.example.sitelog.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Date handling in one place. Instants are stored as epoch milliseconds (UTC); calendar dates are local yyyy-MM-dd strings. */
object DateUtil {
    private fun fmt(pattern: String, tz: String?) = SimpleDateFormat(pattern, Locale.US).apply { timeZone = if (tz.isNullOrBlank()) TimeZone.getDefault() else TimeZone.getTimeZone(tz) }

    /** The calendar date at [epochMs] in the given zone (default: the phone's current zone). */
    fun localDate(epochMs: Long, tzId: String? = null): String = fmt("yyyy-MM-dd", tzId).format(Date(epochMs))

    /** "2026-12-22 08:30 +08:00" style stamp, in the zone the photo was taken in. */
    fun stamp(epochMs: Long, tzId: String? = null): String = fmt("yyyy-MM-dd HH:mm XXX", tzId).format(Date(epochMs))

    /** Epoch milliseconds (UTC midnight) for a yyyy-MM-dd string, as the Material date picker expects; null if invalid. */
    fun pickerMillis(date: String): Long? = runCatching { fmt("yyyy-MM-dd", "UTC").apply { isLenient = false }.parse(date)?.time }.getOrNull()

    /** The yyyy-MM-dd string for a date-picker selection (UTC midnight millis). */
    fun fromPickerMillis(ms: Long): String = fmt("yyyy-MM-dd", "UTC").format(Date(ms))
}
