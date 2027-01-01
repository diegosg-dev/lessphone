package demo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.lessphone.core.Prefs
import app.lessphone.core.Prompt
import app.lessphone.core.pastLimit
import app.lessphone.core.waitFor
import app.lessphone.ui.LauncherRoot
import app.lessphone.ui.LessPhoneTheme
import app.lessphone.ui.PauseScreen
import kotlinx.browser.document
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import shim.Bars
import shim.Context
import shim.Keyboard
import shim.Words

/** As wide as the phone in the app's own pictures: 360 × 780 dp. */
private const val WIDTH = 360f

private fun listen(f: (String, String) -> Unit): Unit = js("{ globalThis.lessphoneSend = f; }")
private fun tell(state: String): Unit = js("globalThis.lessphoneState(state)")
private fun failed(text: String): Unit = js("console.error(text)")

private val orders = Channel<Pair<String, String>>(Channel.UNLIMITED)

/** Goes up for a new phone, so that nothing of the old one stays. */
private var phones by mutableStateOf(0)

private fun begin(kind: String) {
    Keyboard.target = null
    phone = when (kind) {
        "fresh" -> Phone(Prefs(), fresh = true)
        "beside" -> Phone(readyPrefs.copy(keepHome = true), fresh = false)
        else -> Phone(readyPrefs, fresh = false)
    }
    phones++
}

private fun obey(what: String, arg: String) {
    when (what) {
        "begin" -> begin(arg)
        "back" -> phone.back()
        "home" -> if (!phone.locked) phone.home()
        "recents" -> if (!phone.locked) phone.recents = !phone.recents
        "power" -> phone.power()
        "skip" -> phone.skip(arg.toLong() * 60_000)
        "days" -> phone.skipDays(arg.toInt())
        "sunday" -> phone.skipDays((7 - phone.today().dayOfWeek.value).let { if (it == 0) 7 else it })
        "runout" -> phone.runOut()
        "notify" -> arg.split('|').let { phone.notify(it[0], it[1], it[2]) }
        "call" -> phone.ring()
        "battery" -> phone.battery = arg.toInt()
        "language" -> { Words.locale = Words.locales.first { it.language == arg }; phone.relisted() }
        "launch" -> arg.split('|').let { phone.launch(entryOf(it[0]), it.getOrNull(1)) }
        "allow" -> phone.allow(arg, true)
        "forbid" -> phone.allow(arg, false)
        "dots" -> phone.update { it.copy(dots = arg == "on") }
        "quiet" -> phone.update { it.copy(quiet = it.quiet.copy(on = arg == "on", others = app.lessphone.core.Arrival.Later)) }
        "autoclose" -> phone.changeRules { it.copy(autoClose = arg == "on") }
        "slow" -> phone.changeRules { r -> r.copy(timed = r.timed + arg, blockedUntil = r.blockedUntil - arg) }
        "unslow" -> phone.changeRules { r -> r.copy(timed = r.timed - arg, blockedUntil = r.blockedUntil - arg) }
        "block" -> phone.changeRules { it.withBlock(setOf(arg), phone.now() + 3_600_000) }
        // On LessPhone's own screens.
        "page" -> { onLess(); Hooks.open(arg.split(',').filter { it.isNotEmpty() }) }
        "menu" -> { onLess(); Hooks.menu(if (arg == "Travel") travel.id else idOf(arg)) }
        "list" -> { onLess(); Hooks.list(arg == "search") }
        "clear" -> { phone.call = Phone.Call.None; phone.banner = null; phone.recents = false; onLess(); Hooks.clear() }
    }
    phone.tick()
}

private fun onLess() {
    if (phone.locked) phone.power()
    phone.shade = Shade.Closed; phone.question = null
    if (phone.front != Front.Less || phone.prompt != null || phone.recents) phone.openLess()
}

private fun state(): String {
    val p = phone.prefs.value
    fun text(s: String?) = JsonPrimitive(s ?: "")
    return JsonObject(mapOf(
        "front" to text(phone.front.name), "app" to text(phone.app?.pkg), "inside" to text(phone.inside), "sys" to text(phone.sys),
        "prompt" to text(phone.prompt?.let { if (it is Prompt.Ask) "Ask" else if (it is Prompt.TimeUp) "TimeUp" else if (it is Prompt.LimitUp) "LimitUp" else if (it is Prompt.Blocked) "Blocked" else "Closed" }),
        "page" to text(Hooks.page()), "folder" to text(Hooks.folder()), "locked" to JsonPrimitive(phone.locked), "shade" to text(phone.shade.name),
        "setup" to text(p.setupStep?.name), "level" to text(p.chosen.level?.name), "slowed" to JsonPrimitive(p.chosen.timed.size),
        "blocked" to JsonPrimitive(p.blockedUntil.size), "homeApps" to JsonPrimitive(p.favourites.size), "quiet" to JsonPrimitive(p.quiet.on), "held" to JsonPrimitive(phone.held().size),
        "running" to JsonPrimitive(phone.line != null), "call" to text(phone.call.name), "language" to text(Words.locale.language), "battery" to JsonPrimitive(phone.battery),
        "clock" to text("${phone.info.weekday}, ${phone.info.time}"), "said" to text(phone.said), "keyboard" to JsonPrimitive(Keyboard.shown), "torch" to JsonPrimitive(phone.torch),
        "default" to JsonPrimitive(phone.default), "access" to JsonPrimitive(phone.access),
    )).toString()
}

private class Life : LifecycleOwner { override val lifecycle = LifecycleRegistry(this) }

/** Android tells an app whether it can be seen. LessPhone uses that to be home again when it comes back. */
@Composable
private fun rememberLife(seen: Boolean, active: Boolean): LifecycleOwner {
    val life = remember { Life().apply { lifecycle.currentState = Lifecycle.State.CREATED } }
    LaunchedEffect(seen, active) {
        life.lifecycle.currentState = if (!seen) Lifecycle.State.CREATED else if (active) Lifecycle.State.RESUMED else Lifecycle.State.STARTED
    }
    return life
}

@Composable
private fun Device() {
    val at = phone
    val seen = at.front == Front.Less && at.prompt == null && !at.locked && !at.recents
    val prefs by at.prefs.collectAsState()
    val catalog by at.catalog.collectAsState()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CompositionLocalProvider(LocalLifecycleOwner provides rememberLife(seen, at.question == null && at.shade == Shade.Closed)) { LauncherRoot(at, at.homePresses) }
        when (at.front) {
            Front.Less -> Unit
            Front.OtherHome -> OtherHome()
            Front.App -> at.app?.let { key(it.id) { AppScreen(it) } }
            Front.Sys -> key(at.sys) { SysScreen(at.sys) }
        }
        val p = at.prompt
        if (p == null) {
            if (at.front != Front.Less || prefs.statusBar || prefs.keepHome && !at.default) StatusBar()
            at.line?.let { TimeLeft(it) }
        } else {
            val use = remember(p) { at.useToday(p.pkg) }
            Box(Modifier.fillMaxSize()) {
                LessPhoneTheme(prefs) {
                    PauseScreen(
                        info = at.info, appName = catalog.nameFor(p.pkg), prompt = p, waitSeconds = waitFor(p, use, prefs.rules), use = use,
                        lastMinutes = prefs.lastMinutes[p.pkg], onPick = { at.pick(p, it) }, onClose = at::leave,
                        leftToday = remember(p) { at.leftToday(p.pkg) }, longest = prefs.friction.longest, dayStart = prefs.dayStart, extensions = prefs.extensions,
                    )
                }
            }
        }
        if (at.recents) Recents()
        KeyboardPanel()
        ShadePanel()
        NoticeCard()
        Banner()
        NavPill()
        at.question?.let { QuestionCard(it) }
        if (at.locked) LockScreen()
    }
}

private var lastSize = IntSize(360, 780)

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    begin("ready")
    listen { what, arg -> orders.trySend(what to arg) }
    ComposeViewport(document.getElementById("screen")!!, configure = { fontFallbackUrl = null }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // The browser can report a width of 0 or 1 for a moment while it lays the page out. Text has no
            // height at that scale and Compose stops for good, so the last real size stays until the next one.
            if (constraints.maxWidth >= 40 && constraints.maxHeight >= 40) lastSize = IntSize(constraints.maxWidth, constraints.maxHeight)
            val density = Density(lastSize.width / WIDTH, 1f)
            val window = LocalWindowInfo.current
            val mine = remember(density, window) {
                object : WindowInfo by window {
                    override val containerDpSize get() = with(density) { DpSize(window.containerSize.width.toDp(), window.containerSize.height.toDp()) }
                }
            }
            CompositionLocalProvider(
                LocalDensity provides density, LocalWindowInfo provides mine, LocalSoftwareKeyboardController provides Keyboard,
                LocalConfiguration provides Configuration(listOf(Words.locale)), LocalResources provides remember(Words.locale) { Resources(Words.locale) },
            ) { Box(with(density) { Modifier.requiredSize(lastSize.width.toDp(), lastSize.height.toDp()) }) { key(phones) { Device() } } }
            LaunchedEffect(Unit) {
                for ((what, arg) in orders) {
                    try { obey(what, arg) } catch (e: Throwable) { failed("$what $arg: ${e.stackTraceToString()}") }
                    // The screens have to be there before the next order can open something on them.
                    repeat(if (what == "begin") 6 else 2) { withFrameNanos { } }
                }
            }
            LaunchedEffect(Unit) {
                var last = ""
                while (true) {
                    phone.tick()
                    val now = state()
                    if (now != last) { last = now; tell(now) }
                    delay(120)
                }
            }
        }
    }
}
