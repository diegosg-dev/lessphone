package demo

import app.lessphone.core.AppDay
import app.lessphone.core.AppEntry
import app.lessphone.core.Day
import app.lessphone.core.Folder
import app.lessphone.core.Level
import app.lessphone.core.Prefs
import java.time.DayOfWeek
import java.time.LocalDate

const val LESS = "app.lessphone"
const val SETTINGS = "com.android.settings"
const val DIALER = "com.google.android.dialer"
const val CAMERA = "com.android.camera2"
const val CLOCK = "com.google.android.deskclock"
const val CALENDAR = "com.google.android.calendar"
const val CHROME = "com.android.chrome"
const val GOOGLE = "com.google.android.googlequicksearchbox"
const val WHATSAPP = "com.whatsapp"
const val INSTAGRAM = "com.instagram.android"
const val YOUTUBE = "com.google.android.youtube"

/** Under their real package names, which is what LessPhone recognises distracting apps by. */
private val names = listOf(
    "AliExpress" to "com.alibaba.aliexpresshd", "Amazon Shopping" to "com.amazon.mShop.android.shopping", "Authenticator" to "com.google.android.apps.authenticator2",
    "Booking" to "com.booking", "Calculator" to "com.google.android.calculator", "Calendar" to CALENDAR, "Camera" to CAMERA, "Chrome" to CHROME, "Clock" to CLOCK,
    "Contacts" to "com.google.android.contacts", "Drive" to "com.google.android.apps.docs", "Facebook" to "com.facebook.katana", "Files" to "com.google.android.apps.nbu.files",
    "Gmail" to "com.google.android.gm", "Google" to GOOGLE, "Google Maps" to "com.google.android.apps.maps", "Health" to "com.google.android.apps.fitness",
    "Instagram" to INSTAGRAM, "Keep" to "com.google.android.keep", "Messages" to "com.google.android.apps.messaging", "Outlook" to "com.microsoft.office.outlook",
    "Phone" to DIALER, "Photos" to "com.google.android.apps.photos", "Reddit" to "com.reddit.frontpage", "Settings" to SETTINGS, "Slack" to "com.Slack",
    "Spotify" to "com.spotify.music", "Telegram" to "org.telegram.messenger", "TikTok" to "com.zhiliaoapp.musically", "Uber" to "com.ubercab",
    "Waze" to "com.waze", "WhatsApp" to WHATSAPP, "X" to "com.twitter.android", "YouTube" to YOUTUBE, "Zoom" to "us.zoom.videomeetings",
)
private val system = setOf(SETTINGS, DIALER, CAMERA, CLOCK, CHROME, GOOGLE, "com.google.android.calculator", "com.google.android.contacts")

val installed = names.map { (name, pkg) -> AppEntry(pkg, "Main", 0, name, system = pkg in system) }
fun idOf(name: String) = installed.first { it.label == name }.id
fun entryOf(pkg: String) = installed.first { it.pkg == pkg }

val travel = Folder("travel", "Travel", listOf("Uber", "Google Maps", "Booking", "Waze").map(::idOf))

/** A phone that has been set up for a while. */
val readyPrefs = Prefs(
    favourites = listOf("Calendar", "WhatsApp", "Spotify", "Instagram", "YouTube").map(::idOf) + travel.id + listOf("Gmail", "Health").map(::idOf),
    folders = listOf(travel),
).with(
    Prefs().rules.copy(timed = setOf(INSTAGRAM, YOUTUBE, "com.zhiliaoapp.musically", "com.reddit.frontpage", "com.twitter.android", "com.facebook.katana")).at(Level.Medium),
).atSetup(null)

private fun min(n: Number) = n.toLong() * 60_000

/** Made up, but the same each time. The last days are calmer than those before, as in the app's own pictures. */
fun madeUpDay(date: LocalDate, late: Boolean): Day {
    val d = date.epochDay.toInt()
    val free = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    return Day(date.toString(), mapOf(
        INSTAGRAM to AppDay(6 + d % 3, min(if (late) 22 + d % 5 else 41 + d % 7), declined = if (late) 2 else 0),
        YOUTUBE to AppDay(3, min((if (late) 20 + d % 5 * 5 else 38 + d % 9) + if (free) 14 else 0)),
        WHATSAPP to AppDay(14 + d % 6, min(28 + d * 7 % 17)),
        "com.spotify.music" to AppDay(3, min(16 + d * 3 % 14)),
        "com.google.android.apps.maps" to AppDay(1, min(4 + d % 4)),
        "com.google.android.gm" to AppDay(5, min(7 + d % 5)),
    ))
}

fun pastDays(today: LocalDate) = (21L downTo 1L).map { madeUpDay(today.minusDays(it), late = it <= 8) }

fun todaySoFar(date: LocalDate) = Day(date.toString(), mapOf(
    INSTAGRAM to AppDay(4, min(24), declined = 2), YOUTUBE to AppDay(2, min(38)), WHATSAPP to AppDay(9, min(14)), "com.spotify.music" to AppDay(2, min(8)),
))
