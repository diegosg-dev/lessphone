package demo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.lessphone.BuildConfig
import app.lessphone.R
import app.lessphone.core.*
import app.lessphone.data.BackupRestore
import app.lessphone.data.PrefsFormat
import app.lessphone.service.Held
import app.lessphone.ui.HomeInfo
import app.lessphone.ui.LauncherHost
import app.lessphone.ui.PRIVACY_URL
import app.lessphone.ui.SUPPORT_EMAIL
import app.lessphone.ui.SystemPage
import app.lessphone.ui.clockTimeOf
import app.lessphone.ui.readInfo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import shim.System
import shim.Words

lateinit var phone: Phone

enum class Front { Less, OtherHome, App, Sys }
enum class Shade { Closed, Notifications, Quick }
class Shown(val key: String, val pkg: String, val title: String, val text: String)
class Waiting(val held: Held, val until: Long)
class Question(val title: String, val text: String, val yes: String, val act: () -> Unit)
class Running(val until: Long, val whole: Long)

/**
 * The phone around LessPhone. What the app's LauncherModel, LessPhoneService, PauseActivity and QuietService do with
 * Android is done here with a phone that is only drawn. Every decision is still made by the app's own code in core/.
 */
class Phone(prefs: Prefs, fresh: Boolean) : LauncherHost {
    // ---- What is on the screen ----
    var front by mutableStateOf(if (prefs.keepHome) Front.OtherHome else Front.Less)
    var app by mutableStateOf<AppEntry?>(null)
    /** Inside an app: "short" for the short videos, or the address in a browser. */
    var inside by mutableStateOf<String?>(null)
    var sys by mutableStateOf("")
    var prompt by mutableStateOf<Prompt?>(null)
    var locked by mutableStateOf(false)
    var recents by mutableStateOf(false)
    var shade by mutableStateOf(Shade.Closed)
    var question by mutableStateOf<Question?>(null)
    var torch by mutableStateOf(false)
    var line by mutableStateOf<Running?>(null)
    var notice by mutableStateOf<String?>(null)
    private var noticeUntil = 0L
    var homePresses by mutableStateOf(0)
    val used = mutableStateListOf<AppEntry>()

    // ---- What the user allowed ----
    var default by mutableStateOf(!fresh && !prefs.keepHome)
    var access by mutableStateOf(!fresh)
    var shorts by mutableStateOf(!fresh)
    var sites by mutableStateOf(!fresh)
    var quietAccess by mutableStateOf(!fresh)

    var battery by mutableStateOf(58)
    var alarm: LocalTime? = null
    var info by mutableStateOf(readInfo(58, null))

    private var entries = installed
    override val prefs = MutableStateFlow(prefs)
    private var named = namedApps(entries, prefs.renamed)
    override val catalog = MutableStateFlow(buildCatalog(entries, prefs, named))
    private var usage = LocalDate.now().let { if (fresh) UsageLog(Day(it.toString()), emptyList()) else UsageLog(todaySoFar(it), pastDays(it)) }
    override val usageDay = MutableStateFlow(usage.today)
    override val waiting = MutableStateFlow<Set<String>>(emptySet())
    override val exempt: Set<String> = setOf(LESS, "android", "com.android.systemui", "com.android.phone", SETTINGS, DIALER, "other.home")
    private val sessions = SessionTracker()

    private val rules get() = prefs.value.rules
    private val atHome get() = front == Front.Less || front == Front.OtherHome
    override fun now() = System.currentTimeMillis()

    // ---- As in LauncherModel ----

    override fun update(transform: (Prefs) -> Prefs) {
        val old = prefs.value
        val new = transform(old)
        if (new == old) return
        prefs.value = new
        if (new.renamed != old.renamed) named = namedApps(entries, new.renamed)
        if (new.renamed != old.renamed || new.favourites != old.favourites || new.folders != old.folders || new.hidden != old.hidden) relist()
        if (new.rules != old.rules) {
            new.blockedUntil.filter { (place, until) -> until > (old.blockedUntil[place] ?: 0) }.keys.forEach(sessions::stop)
            evaluate()
        }
        if (new.quiet != old.quiet) judgeAgain()
        if (new.dots != old.dots) countDots()
    }

    private fun relist() { catalog.value = buildCatalog(entries, prefs.value, named) }
    fun relisted() { named = namedApps(entries, prefs.value.renamed); relist() }

    override fun changeRules(change: (Rules) -> Rules) = update { it.withRules(now(), change) }

    private fun limits(rules: Rules = this.rules) = Limits(
        rules.on(day()), exempt, LocalDateTime.now(), { usage.of(it).opens }, usage::visiting,
        extended = { usage.of(it).extended },
        dayEndsIn = if (rules.weekend == Weekend()) null else Hours.DAY * 60_000L - sinceDayStart(),
    ) { usage.today.msOf(it) }

    override fun loosensActiveBlock(change: (Rules) -> Rules): Boolean {
        catchUp(); settle()
        val current = prefs.value
        if (current.slowToLoosen) return false
        val next = change(current.chosen.current(now())).current(now())
        if (day(next.dayStart) != day() && hasActiveDailyLimit()) return true
        return sessions.loosensActiveBlock(now(), limits(current.rules), limits(next))
    }

    override fun hasActiveDailyLimit(): Boolean {
        catchUp(); settle()
        if (prefs.value.slowToLoosen) return false
        val limits = limits()
        return (rules.limited - exempt).any {
            limits.rules.budget(it) != 0 && limits.cap(it) != null ||
                (limits.rules.extensions.daily ?: 0) > 0 && limits.extraMinutes(it) == 0
        }
    }

    private fun catchUp() = update { it.settled(now()) }
    private fun day(start: Int = prefs.value.dayStart): LocalDate = LocalDateTime.now().minusMinutes(start.toLong()).toLocalDate()
    private fun sinceDayStart() = LocalDateTime.now().minusMinutes(prefs.value.dayStart.toLong()).toLocalTime().toNanoOfDay() / 1_000_000
    override fun today() = day()

    private fun settle() { usage.settle(now(), day().toString(), sinceDayStart()); publish() }
    private fun publish() { if (usageDay.value != usage.today) usageDay.value = usage.today }

    override fun promptBefore(pkg: String): Prompt? {
        catchUp(); settle()
        return if (call == Call.Talking) null else sessions.opening(pkg, now(), limits())
    }
    override fun standing(pkg: String): Prompt? = sessions.opening(pkg, now(), limits())
    override fun useToday(pkg: String) = usage.of(pkg).copy(ms = usage.today.msOf(pkg))
    override fun leftToday(pkg: String) = limits().left(pkg)?.let { ((it + 59_999) / 60_000).toInt() }
    override fun shareLeft(pkg: String) = limits().shareLeft(pkg)
    override fun spent(pkg: String) = usage.spent(pkg)
    override fun sessionLeft(pkg: String) = sessions.remaining(pkg, now())
    override fun declined(pkg: String) { usage.declined(pkg); publish(); log("You left ${nameOf(pkg)} alone. That is counted under Screen time.") }
    override fun review(): Review { settle(); return review(usage.today, usage.past) }
    override fun sundayLook() = if (day().dayOfWeek == DayOfWeek.SUNDAY) { settle(); weekBack(usage.today, usage.past) } else null
    override fun clearUsage() { usage.clear(keepToday = prefs.value.slowToLoosen && rules.hasBudgets); publish() }

    override fun startSession(pkg: String, seconds: Int, extra: Boolean): Boolean {
        if (extra) settle()
        val limits = limits()
        // Checked again at acceptance, as the app does, in case an old prompt is still on screen.
        val allowed = if (extra) minOf(seconds, limits.extraMinutes(pkg) * 60) else seconds
        if (allowed <= 0) return false
        val duration = allowed * 1_000L
        val closes = limits.closesIn(pkg)
        sessions.startMs(pkg, now(), minOf(duration, closes ?: duration), if (extra) limits else null)
        if (extra) { usage.extended(pkg); publish() }
        log("${nameOf(pkg)}: ${allowed / 60} min. The line at the top of the app closes in as they run out.")
        evaluate()
        return true
    }

    private fun nameOf(key: String) = catalog.value.nameFor(key)

    // ---- As in LessPhoneService: what is in front, and whether it may stay ----

    private var checkAt: Long? = null
    private var warnAt: Long? = null

    /** What limits know the thing in front by, and the app around it. */
    private fun lookAgain() {
        val pkg = when (front) { Front.Less -> LESS; Front.OtherHome -> "other.home"; Front.Sys -> SETTINGS; Front.App -> app?.pkg ?: LESS }
        val site = if (sites && Browser.of(pkg) != null) inside?.let { Site.match(it, rules.limited.filterTo(HashSet()) { k -> Site.of(k) != null }) } else null
        val short = if (shorts && inside == "short") Feed.inApp(pkg)?.key else null
        val place = if (front == Front.App) app?.place ?: pkg else pkg
        val key = if (place != pkg) place else site ?: short ?: pkg
        if (access) sessions.onForeground(key, now(), if (key == site) pkg else ownerOf(key))
        evaluate()
    }

    private fun evaluate(ended: Boolean = false) {
        checkAt = null; warnAt = null; line = null
        if (!access) return
        if (locked) { sessions.leftAlone(); return covered() }
        if (prompt != null) return covered()
        usage.settle(now(), day().toString(), sinceDayStart())
        // A call always gets through.
        if (atHome || call == Call.Talking) return inFront()
        val next = sessions.prompt(now(), limits())
        if (next != null) {
            covered()
            if (next !is Prompt.Ask && ended && prefs.value.autoClose) {
                show(Words.string(R.string.closed_itself, nameOf(next.pkg)))
                if (!leaveInside(next.pkg, home = true)) home()
                return
            }
            prompt = next
            notice = null
            return
        }
        inFront()
        if (prefs.value.timeLine) sessions.running(now())?.let { (left, whole) -> line = Running(now() + left, whole) }
        sessions.nextCheck(now(), limits())?.let { left ->
            checkAt = now() + left + 20
            if (left > 100_000) warnAt = now() + left - 60_000
        }
    }

    private fun covered() { usage.onFront(null, now(), day().toString(), true, sinceDayStart()); publish() }
    private fun inFront() {
        val key = sessions.foreground.takeUnless { atHome || it == LESS }
        usage.onFront(key, now(), day().toString(), false, sinceDayStart(), if (key == null) null else sessions.within ?: sessions.foreground)
        publish()
    }

    private fun show(text: String) { notice = text; noticeUntil = realNow() + 2_600 }
    private fun realNow() = System.currentTimeMillis() - System.ahead

    fun tick() {
        if (notice != null && realNow() > noticeUntil) notice = null
        if (banner != null && realNow() > bannerUntil) banner = null
        warnAt?.let { if (now() >= it) { warnAt = null; show(Words.plural(R.plurals.minutes_left, 1, 1)) } }
        checkAt?.let { if (now() >= it) { catchUp(); evaluate(ended = true) } }
        deliver()
        val fresh = readInfo(battery, alarm)
        if (fresh != info) { info = fresh; catchUp(); settle(); if (atHome) evaluate() }
    }

    // ---- As in PauseActivity ----

    fun pick(p: Prompt, seconds: Int) {
        // The day or blocked hours may have changed while the question was on screen.
        catchUp(); settle()
        val current = sessions.prompt(now(), limits())
        if (current != null && current != p) { prompt = current; return }
        prompt = null
        if (current == null) return evaluate()
        if (p is Prompt.Ask) update { it.copy(lastMinutes = it.lastMinutes + (p.pkg to seconds / 60)) }
        if (!startSession(p.pkg, seconds, extra = p.pastLimit)) evaluate()
    }

    fun leave() {
        val left = prompt ?: return
        prompt = null
        if (left !is Prompt.TimeUp) declined(left.pkg)
        if (!leaveInside(left.pkg, home = left !is Prompt.Ask)) home()
    }

    /** Short videos lead back to their app, a website to an empty tab. */
    private fun leaveInside(key: String, home: Boolean): Boolean = when {
        Feed.of(key) != null && inside == "short" -> { inside = null; lookAgain(); true }
        Site.of(key) != null && Browser.of(app?.pkg) != null -> { inside = null; if (home) home() else lookAgain(); true }
        else -> false
    }

    // ---- Moving about ----

    fun home() {
        shade = Shade.Closed; recents = false; prompt = null; question = null; inside = null
        if (default) { front = Front.Less; homePresses++ } else front = Front.OtherHome
        lookAgain()
    }

    fun openLess() { shade = Shade.Closed; recents = false; prompt = null; front = Front.Less; lookAgain() }

    fun back() {
        when {
            locked -> Unit
            question != null -> question = null
            shade != Shade.Closed -> shade = Shade.Closed
            recents -> recents = false
            shim.Keyboard.shown -> shim.Keyboard.hide()
            prompt != null -> leave()
            front == Front.App && inside != null -> { inside = null; lookAgain() }
            front == Front.App -> home()
            front == Front.Sys -> { if (cameFrom == Front.Less) { front = Front.Less; lookAgain() } else home() }
            front == Front.Less -> if (!shim.Back.press() && !default) home()
            else -> Unit
        }
    }

    private var cameFrom = Front.Less

    override fun launch(app: AppEntry) { launch(app, null) }
    fun launch(app: AppEntry, inside: String?) {
        if (app.pkg == SETTINGS) return system("all")
        shade = Shade.Closed; recents = false; prompt = null
        used.removeAll { it.pkg == app.pkg }; used.add(0, app)
        this.app = app; this.inside = inside; front = Front.App
        lookAgain()
    }
    fun go(inside: String?) { this.inside = inside; lookAgain() }

    fun system(page: String) {
        shade = Shade.Closed; recents = false; prompt = null
        if (front != Front.Sys) cameFrom = front
        sys = page; front = Front.Sys
        lookAgain()
    }

    fun power() {
        locked = !locked
        shade = Shade.Closed
        if (locked) evaluate() else lookAgain()
    }

    fun allow(what: String, on: Boolean) {
        when (what) {
            "access" -> access = on
            "shorts" -> shorts = on
            "sites" -> sites = on
            "quiet" -> { quietAccess = on; if (!on) waiting.value = emptySet() else countDots() }
            "home" -> default = on
        }
        if (what == "access" && !on) { line = null; checkAt = null; warnAt = null }
        lookAgain()
    }

    // ---- Notifications, as in QuietService ----

    val shown = mutableStateListOf<Shown>()
    private val kept = mutableStateListOf<Waiting>()
    var banner by mutableStateOf<Shown?>(null)
    private var bannerUntil = 0L
    private var count = 0

    fun notify(pkg: String, title: String, text: String) {
        val name = nameOf(pkg)
        val key = "n${count++}"
        val quiet = prefs.value.quiet
        when (val verdict = if (!quietAccess || pkg in exempt) Verdict.Pass else judge(Note(pkg, title, text), quiet, LocalDateTime.now())) {
            Verdict.Pass -> {
                post(Shown(key, pkg, title, text))
                log(
                    if (!quiet.on || !quietAccess) "$name came through at once: grouping is off."
                    else if (looksLikeCode("$title $text")) "$name came through at once: LessPhone saw that it is a sign-in code."
                    else "$name came through at once.",
                )
            }
            Verdict.Drop -> log("$name never shows notifications, so this one is gone.")
            is Verdict.Hold -> {
                kept += Waiting(Held(key, pkg, title, text, now(), null), now() + verdict.ms)
                log("$name has to wait until ${clockTimeOf(now() + verdict.ms)}. It is under Grouped notifications → Waiting now.")
            }
        }
    }

    private fun post(it: Shown) { shown.add(0, it); banner = it; bannerUntil = realNow() + 4_500; countDots() }

    private fun deliver() {
        val due = kept.filter { it.until <= now() }
        if (due.isEmpty()) return
        kept.removeAll(due)
        due.forEach { post(Shown(it.held.key, it.held.pkg, it.held.title, it.held.text)) }
        log("Delivery: ${due.size} ${if (due.size == 1) "notification" else "notifications"} arrived together.")
    }

    private fun judgeAgain() {
        for (item in kept.toList()) {
            val verdict = judge(Note(item.held.pkg, item.held.title, item.held.text), prefs.value.quiet, LocalDateTime.now())
            kept.remove(item)
            when (verdict) {
                Verdict.Pass -> post(Shown(item.held.key, item.held.pkg, item.held.title, item.held.text))
                Verdict.Drop -> Unit
                is Verdict.Hold -> kept += Waiting(item.held, now() + verdict.ms)
            }
        }
    }

    private fun countDots() { waiting.value = if (prefs.value.dots && quietAccess) shown.map { it.pkg }.toSet() else emptySet() }
    override fun dotsChanged() = countDots()
    fun openShown(n: Shown) { shown.remove(n); banner = null; countDots(); entries.firstOrNull { it.pkg == n.pkg }?.let { launch(it) } }
    fun clearShown() { shown.clear(); countDots(); shade = Shade.Closed }
    override fun held() = kept.map { it.held }.sortedByDescending { it.at }
    override fun openHeld(item: Held) { kept.removeAll { it.held.key == item.key }; entries.firstOrNull { it.pkg == item.pkg }?.let { launch(it) } }

    // ---- A call ----

    enum class Call { None, Ringing, Talking }
    var call by mutableStateOf(Call.None)
    fun ring() { if (locked) power(); call = Call.Ringing }
    fun answer() {
        call = Call.Talking
        launch(entryOf(WHATSAPP))
        log("The call is through. LessPhone never stands in front of one, even if the app is blocked.")
    }
    fun hangUp() { call = Call.None; lookAgain() }

    // ---- Time that passes sooner ----

    /** Stops wherever something would have happened on the way. */
    fun skip(ms: Long) {
        val end = now() + ms
        var steps = 0
        while (steps++ < 50) {
            val next = listOfNotNull(checkAt, warnAt).minOrNull()?.takeIf { it in now()..end } ?: break
            System.ahead += next - now()
            tick()
        }
        if (end > now()) System.ahead += end - now()
        tick()
        lookAgain()
    }

    fun runOut() { checkAt?.let { skip(it - now() + 100) } }

    /** Whole days, with made-up use for each. */
    fun skipDays(days: Int) {
        home()
        settle()
        val before = usage.past + usage.today
        val from = day()
        System.ahead += days * 86_400_000L
        val today = day()
        val between = generateSequence(from.plusDays(1)) { it.plusDays(1) }.takeWhile { it < today }.map { madeUpDay(it, late = true) }.toList()
        // The day that was left halfway ends like any other.
        val whole = before.map { if (it.date == from.toString() && usage.past.isNotEmpty() && it.ms < 3_600_000) madeUpDay(from, late = true) else it }
        usage = UsageLog(Day(today.toString()), (whole + between).takeLast(UsageLog.KEEP))
        tick(); publish(); lookAgain()
        homePresses++
    }

    // ---- What else the screens ask of Android ----

    /** For the page around the phone. */
    var said by mutableStateOf("")
    private fun log(text: String) { said = text }

    override fun shortcuts(app: AppEntry): List<AppEntry> = when (app.pkg) {
        WHATSAPP -> listOf("Ana", "Family")
        YOUTUBE -> listOf("Subscriptions")
        "com.google.android.gm" -> listOf("Compose")
        "com.google.android.apps.maps" -> listOf("Home", "Work")
        else -> emptyList()
    }.map { app.copy(label = it, shortcut = it.lowercase()) }
    override fun unpin(app: AppEntry) = update { it.withoutFavourite(app.id) }
    override fun showInfo(app: AppEntry) = system("app:${app.pkg}")
    override fun uninstall(app: AppEntry) {
        question = Question("Uninstall ${app.label}?", "Android asks this, not LessPhone.", "Uninstall") {
            entries = entries.filterNot { it.pkg == app.pkg }
            relisted()
        }
    }
    override fun openClock() = launch(entryOf(CLOCK))
    override fun openCalendar() = launch(entryOf(CALENDAR))
    override fun openPhone() = launch(entryOf(DIALER))
    override fun openCamera() = launch(entryOf(CAMERA))
    override fun toggleTorch() { torch = !torch }
    override fun openNotifications() { shade = Shade.Notifications }
    override fun openQuickSettings() { shade = Shade.Quick }
    override fun showRecents(): Boolean { if (access) recents = true; return access }
    override fun searchWeb(query: String) = launch(entryOf(CHROME), "search: $query")
    override fun openGoogle() = launch(entryOf(GOOGLE))
    override fun searchIn(browser: AppEntry): Boolean { launch(browser); return true }
    override fun browsers() = setOf(CHROME)
    override fun lockScreen(): Boolean { if (access) power(); return access }
    override fun openSystem(page: SystemPage) = system(if (page == SystemPage.All) "all" else page.name)
    override fun openBatterySettings() = system("Battery")
    override fun isDefaultHome() = default
    override fun requestDefaultHome() {
        question = Question("Set LessPhone as your default home app?", "Android asks this, not LessPhone.", "Set as default") { allow("home", true) }
    }
    override fun openHomeSettings() = system("home")
    override fun isAccessEnabled() = access
    override fun isShortsEnabled() = shorts
    override fun isSitesEnabled() = sites
    override fun openAccessSettings() = system("access")
    override fun isQuietAllowed() = quietAccess
    override fun openPip() = system("Picture-in-picture")
    override fun openQuietAccess() = system("quiet")
    override fun isProtected() = false
    override fun showOwnInfo() = system("app:$LESS")
    private var backup: String? = null
    override fun saveBackup(done: (Boolean) -> Unit) { backup = json.encodeToString(PrefsFormat, prefs.value); done(true) }
    override fun restoreBackup(done: (BackupRestore?) -> Unit) {
        val read = backup?.let { runCatching { json.decodeFromString(PrefsFormat, it).checked() }.getOrNull() } ?: return done(null)
        done(BackupRestore(loosensActiveBlock { read.chosen }) {
            update { old ->
                val next = old.withRules(now()) { read.chosen }
                read.with(next.rules).copy(wanted = next.wanted, wantedAt = next.wantedAt)
            }
        })
    }
    override fun openPrivacy() {
        launch(entryOf(CHROME), "lessphone.sgdev.es/privacy")
        log("Privacy policy: $PRIVACY_URL")
    }
    override fun contactSupport() {
        system("Email")
        log("Support: $SUPPORT_EMAIL")
    }
    override fun report() = "LessPhone ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), in a browser\nNo crash was recorded."
    override fun shareReport(report: String) {
        system("Share")
        log("Prepared problem report for sharing.")
    }
    override fun copyReport(report: String): Boolean {
        val copied = shim.jsCopy(report)
        if (copied) {
            show(Words.string(R.string.report_copied))
            log("Copied report to clipboard.")
        } else {
            log("Clipboard unavailable in this browser.")
        }
        return copied
    }

    private companion object { val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true } }
}
