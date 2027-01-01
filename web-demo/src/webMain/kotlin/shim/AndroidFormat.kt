@file:Suppress("PackageDirectoryMismatch")
package android.text.format

import java.util.Date
import shim.Context
import shim.Js
import shim.Words

object DateFormat {
    fun is24HourFormat(context: Context) = Words.locale.language != "en"
    fun getBestDateTimePattern(locale: java.util.Locale, skeleton: String) = skeleton
    class TimeFormat { fun format(at: Date) = Js.formatLocal(at.time.toDouble(), Words.locale.tag, "hour:numeric,minute:2-digit") }
    fun getTimeFormat(context: Context) = TimeFormat()
}

object DateUtils {
    const val FORMAT_SHOW_TIME = 1
    const val FORMAT_SHOW_WEEKDAY = 2
    const val FORMAT_SHOW_DATE = 16
    const val FORMAT_NO_YEAR = 8

    fun formatDateTime(context: Context, at: Long, flags: Int): String {
        val time = Js.formatLocal(at.toDouble(), Words.locale.tag, "hour:numeric,minute:2-digit")
        if (flags and FORMAT_SHOW_DATE != 0) return Js.formatLocal(at.toDouble(), Words.locale.tag, "month:long,day:numeric")
        // Android puts the time first in English: "3:40 PM, Friday".
        if (flags and FORMAT_SHOW_WEEKDAY != 0) return "$time, " + Js.formatLocal(at.toDouble(), Words.locale.tag, "weekday:long")
        return time
    }
}
