@file:Suppress("PackageDirectoryMismatch")
package androidx.compose.ui.platform

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale
import shim.Context
import shim.Words

class Configuration(val locales: List<Locale>)
/** A new one for each language, so that what is remembered with it is worked out again. */
class Resources(val locale: Locale) { fun getString(id: Int) = Words.string(id) }

val LocalContext = staticCompositionLocalOf<Context> { Context }
val LocalConfiguration = staticCompositionLocalOf { Configuration(listOf(Words.locale)) }
val LocalResources = staticCompositionLocalOf { Resources(Words.locale) }
