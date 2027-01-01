@file:Suppress("PackageDirectoryMismatch")
package androidx.activity.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import shim.Back

/** As on Android: of all that are enabled, the one declared last answers. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val handler = remember { Back.Handler() }
    SideEffect { handler.enabled = enabled; handler.act = onBack }
    DisposableEffect(handler) {
        Back.handlers += handler
        onDispose { Back.handlers -= handler }
    }
}
