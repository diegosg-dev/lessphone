@file:Suppress("PackageDirectoryMismatch")
package app.lessphone.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import app.lessphone.core.formatDate
import demo.phone
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import shim.Words
import shim.titlecase

/** The same as in the app, where the numbers come from Android instead. */
@Immutable
data class HomeInfo(
    val time: String,
    val date: String,
    val battery: Int,
    val alarm: String? = null,
    val weekday: String = date.substringBefore(',', ""),
    val monthDay: String = date.substringAfter(',').trim(),
)

@Composable fun rememberHomeInfo(): HomeInfo = phone.info

fun readInfo(battery: Int, alarm: LocalTime?): HomeInfo {
    val locale = Words.locale
    val today = LocalDate.now()
    val hours = DateTimeFormatter.ofPattern(if (locale.language == "en") "h:mm" else "H:mm", locale)
    return HomeInfo(
        time = LocalTime.now().format(hours),
        date = formatDate(today, locale, "EEEEdMMMM"),
        weekday = today.format(DateTimeFormatter.ofPattern("EEEE", locale)).replaceFirstChar { it.titlecase(locale) },
        monthDay = today.format(DateTimeFormatter.ofPattern(if (locale.language == "en") "d MMMM" else "dMMMM", locale)),
        battery = battery,
        alarm = alarm?.format(hours),
    )
}
