package app.lessphone

import app.lessphone.core.AppDay
import app.lessphone.core.AppEntry
import app.lessphone.core.Catalog
import app.lessphone.core.Day
import app.lessphone.core.Limits
import app.lessphone.core.Prefs
import app.lessphone.core.Prompt
import app.lessphone.core.Review
import app.lessphone.core.Rules
import app.lessphone.core.SessionTracker
import app.lessphone.core.Spent
import app.lessphone.core.buildCatalog
import app.lessphone.data.BackupRestore
import app.lessphone.service.Held
import app.lessphone.ui.HomeInfo
import app.lessphone.ui.LauncherHost
import app.lessphone.ui.SystemPage
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow

val christmas = HomeInfo("3:40", "Friday, 25th December", 58, monthDay = "25 December")

private val names = listOf(
    "AliExpress", "Amazon Alexa", "Amazon Shopping", "Authenticator", "Booking", "Calculator", "Calendar", "Chrome",
    "Clock", "Contacts", "Drive", "Files", "Gallery", "Gmail", "Google Maps", "Health", "Instagram", "Keep", "Messages",
    "Notes", "Outlook", "Photos", "Reddit", "Slack", "Spotify", "Telegram", "Uber", "Waze", "WhatsApp", "YouTube", "Zoom",
)

class FakeHost(initial: Prefs = Prefs()) : LauncherHost {
    var entries = names.map { entry(it) }
    override val prefs = MutableStateFlow(initial)
    override val catalog = MutableStateFlow<Catalog>(buildCatalog(entries, initial))
    override val usageDay = MutableStateFlow(Day())
    override val waiting = MutableStateFlow<Set<String>>(emptySet())
    override val exempt = setOf(entry("Contacts").pkg)
    val log = mutableListOf<String>()
    var use = AppDay()
    var quiet = true
    var heldItems = emptyList<Held>()
    var offered = emptyList<AppEntry>()
    var now = 1_766_700_000_000L
    var at: LocalDateTime? = null
    var history = Review(listOf(Day("2026-12-25")), emptyList(), AppDay(), null)
    var running = false
    var ranOut: Map<String, Long> = emptyMap()
    var endedAt: Map<String, Long> = emptyMap()
    var time: Spent? = null
    var access = true
    var default = true
    var shorts = true
    var sites = true

    override fun update(transform: (Prefs) -> Prefs) {
        prefs.value = transform(prefs.value)
        rebuild()
    }

    /** The real package, which is what short videos are recognised by. */
    fun withYouTube() {
        entries = entries.filter { it.label != "YouTube" } + AppEntry("com.google.android.youtube", "Main", 0, "YouTube")
        rebuild()
    }

    private fun rebuild() {
        catalog.value = buildCatalog(entries, prefs.value)
    }

    override fun changeRules(change: (Rules) -> Rules) = update { it.withRules(now, change) }
    override fun loosensActiveBlock(change: (Rules) -> Rules): Boolean {
        val current = prefs.value
        if (current.slowToLoosen) return false
        val next = change(current.chosen.current(now)).current(now)
        return SessionTracker(endedAt).loosensActiveBlock(
            0,
            Limits(current.rules, exempt, at) { use.ms },
            Limits(next, exempt, at) { use.ms },
        )
    }
    override fun hasActiveDailyLimit(): Boolean {
        val current = prefs.value
        if (current.slowToLoosen) return false
        val limits = Limits(current.rules, exempt, at) { use.ms }
        return (current.rules.limited - exempt).any { pkg ->
            current.rules.budget(pkg) != 0 && limits.cap(pkg) != null
        }
    }
    override fun promptBefore(pkg: String) = opening(pkg, at)
    override fun standing(pkg: String) = opening(pkg, at ?: LocalDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault()))

    private fun opening(pkg: String, time: LocalDateTime?): Prompt? =
        SessionTracker(if (running) mapOf(pkg to 1_000L) else endedAt, ranOut)
            .opening(pkg, 0, Limits(prefs.value.rules, exempt, time) { use.ms })

    override fun useToday(pkg: String) = use
    override fun shareLeft(pkg: String) = Limits(prefs.value.rules, exempt, at) { usageDay.value.msOf(it) }.shareLeft(pkg)
    override fun leftToday(pkg: String) = Limits(prefs.value.rules, exempt, at) { use.ms }.left(pkg)?.let { ((it + 59_999) / 60_000).toInt() }
    override fun today(): java.time.LocalDate = java.time.LocalDate.now()
    override fun spent(pkg: String) = time
    override fun sessionLeft(pkg: String) = if (running && pkg in prefs.value.timed) 6 * 60_000L else null
    override fun declined(pkg: String) { log += "declined $pkg" }
    override fun review() = history
    var sunday = false
    override fun sundayLook() = if (sunday) history.week else null
    override fun clearUsage() { log += "clear" }
    override fun shortcuts(app: AppEntry) = offered
    override fun unpin(app: AppEntry) { log += "unpin ${app.label}" }
    override fun toggleTorch() { log += "torch" }
    override fun openSystem(page: SystemPage) { log += "system $page" }
    override fun openBatterySettings() { log += "battery" }
    override fun isQuietAllowed() = quiet
    override fun openPip() { log += "pip" }
    override fun openQuietAccess() { log += "quiet access" }
    override fun held() = heldItems
    override fun openHeld(item: Held) { log += "held ${item.title}" }
    override fun dotsChanged() { log += "dots" }
    override fun isProtected() = false
    override fun saveBackup(done: (Boolean) -> Unit) = done(true)
    var restore: BackupRestore? = null
    override fun restoreBackup(done: (BackupRestore?) -> Unit) = done(restore)
    var reportText = "LessPhone test"
    var copySucceeds = true
    override fun openPrivacy() { log += "privacy" }
    override fun contactSupport() { log += "support" }
    override fun report() = reportText
    override fun shareReport(report: String) { log += "share:$report" }
    override fun copyReport(report: String): Boolean {
        log += "copy:$report"
        return copySucceeds
    }

    override fun launch(app: AppEntry) { log += "launch ${app.label}" }
    override fun startSession(pkg: String, seconds: Int, extra: Boolean): Boolean {
        log += if (extra) "extra $pkg $seconds" else "session $pkg $seconds"
        return true
    }
    override fun showInfo(app: AppEntry) { log += "info ${app.label}" }
    override fun uninstall(app: AppEntry) { log += "uninstall ${app.label}" }
    override fun openClock() { log += "clock" }
    override fun openCalendar() { log += "calendar" }
    override fun openPhone() { log += "phone" }
    override fun openCamera() { log += "camera" }
    override fun openNotifications() { log += "notifications" }
    override fun openQuickSettings() { log += "quick settings" }
    override fun showRecents(): Boolean { log += "recents"; return access }
    override fun searchWeb(query: String) { log += "web $query" }
    override fun openGoogle() { log += "google" }
    var searches = true
    override fun searchIn(browser: AppEntry): Boolean { if (searches) log += "search in ${browser.label}"; return searches }
    override fun browsers() = setOf(entry("Chrome").pkg)
    var defaultBrowser: String? = app.lessphone.core.Browser.Chrome.pkg
    override fun defaultBrowser() = defaultBrowser
    override fun lockScreen(): Boolean { log += "lock"; return access }
    override fun isDefaultHome() = default
    override fun requestDefaultHome() { log += "role" }
    override fun openHomeSettings() { log += "home settings" }
    override fun isAccessEnabled() = access
    override fun isShortsEnabled() = shorts
    override fun isSitesEnabled() = sites
    override fun now() = now
    override fun openAccessSettings() { log += "access settings" }
    override fun showOwnInfo() { log += "own info" }

    companion object {
        fun ids(vararg labels: String) = labels.map { entry(it).id }
        val eight = Prefs(favourites = ids("Calendar", "WhatsApp", "Slack", "Uber", "Spotify", "Health", "Files", "Telegram"))
    }
}

/** Two full weeks that end the day before 27 December 2026, a Sunday. */
fun twoWeeks() = app.lessphone.core.review(
    Day("2026-12-27", mapOf("p.whatsapp" to AppDay(3, 10 * 60_000L))),
    (12..26).map { d ->
        val late = d >= 20
        Day("2026-12-$d", mapOf(
            "p.instagram" to AppDay(6, (if (late) 22L else 41L + d % 4) * 60_000, declined = if (late) 2 else 0),
            "p.whatsapp" to AppDay(9, (38L + d * 7 % 23) * 60_000), "p.youtube" to AppDay(2, (if (late) 20L + d % 5 * 6 else 34L) * 60_000),
        ))
    },
)
