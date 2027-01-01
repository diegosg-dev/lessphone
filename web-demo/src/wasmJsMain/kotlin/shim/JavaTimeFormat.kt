@file:Suppress("PackageDirectoryMismatch")
package java.time.format

import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import shim.Js

enum class TextStyle { FULL, SHORT, NARROW }

/** The handful of patterns the app has. */
class DateTimeFormatter private constructor(private val pattern: String, private val locale: Locale) {
    fun format(time: LocalTime): String {
        val minute = time.minute.toString().padStart(2, '0')
        val hour = (time.hour + 11) % 12 + 1
        return when (pattern) {
            "H:mm" -> "${time.hour}:$minute"
            "h:mm" -> "$hour:$minute"
            "h:mm a" -> "$hour:$minute ${if (time.hour < 12) "AM" else "PM"}"
            else -> error("Unknown time pattern $pattern")
        }
    }

    fun format(date: LocalDate): String {
        val at = date.epochDay * 86_400_000.0
        return when (pattern) {
            "EEEE" -> Js.formatUtc(at, locale.tag, "weekday:long")
            "MMMM" -> Js.formatUtc(at, locale.tag, "month:long")
            "d MMMM" -> "${date.dayOfMonth} ${Js.formatUtc(at, locale.tag, "month:long")}"
            "dMMMM" -> Js.formatUtc(at, locale.tag, "day:numeric,month:long")
            "EEEEdMMMM" -> Js.formatUtc(at, locale.tag, "weekday:long,day:numeric,month:long")
            else -> error("Unknown date pattern $pattern")
        }
    }

    companion object { fun ofPattern(pattern: String, locale: Locale) = DateTimeFormatter(pattern, locale) }
}
