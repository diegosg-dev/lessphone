package shim

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document

internal actual fun jsNow(): Double = js("Date.now()")
internal actual fun jsIso(ms: Double): String = js("new Date(ms).toISOString().slice(0, 10)")
internal actual fun jsParse(text: String): Double = js("Date.parse(text + 'T00:00:00Z')")
internal actual fun jsWall(ms: Double): Double = js("ms - new Date(ms).getTimezoneOffset() * 60000")
internal actual fun jsFromWall(ms: Double): Double =
    js("{ const d = new Date(ms); return new Date(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate(), d.getUTCHours(), d.getUTCMinutes(), d.getUTCSeconds(), d.getUTCMilliseconds()).getTime(); }")
internal actual fun jsFormat(ms: Double, tag: String, options: String, utc: Boolean): String =
    js("{ const o = Object.fromEntries(options.split(',').map(x => x.split(':'))); if (utc) o.timeZone = 'UTC'; return new Intl.DateTimeFormat(tag, o).format(new Date(ms)); }")
internal actual fun jsNfd(text: String): String = js("text.normalize('NFD')")
internal actual fun jsCompare(a: String, b: String): Int = js("Math.sign(a.localeCompare(b, undefined, { sensitivity: 'base' }))")
internal actual fun jsPlural(tag: String, n: Int): String = js("new Intl.PluralRules(tag).select(n)")
internal actual fun jsFont(): String = js("globalThis.lessphoneFont")

actual fun jsListen(f: (String, String) -> Unit): Unit = js("{ globalThis.lessphoneSend = f; }")
actual fun jsTell(state: String): Unit = js("globalThis.lessphoneState(state)")
actual fun jsFailed(text: String): Unit = js("console.error(text)")
actual fun jsCopy(text: String): Unit = js("{ try { if (navigator.clipboard && navigator.clipboard.writeText) navigator.clipboard.writeText(text).catch(function(){}); } catch (e) {} }")

@OptIn(ExperimentalComposeUiApi::class)
actual fun startViewport(content: @Composable () -> Unit) {
    ComposeViewport(document.getElementById("screen")!!, configure = { fontFallbackUrl = null }, content = content)
}
