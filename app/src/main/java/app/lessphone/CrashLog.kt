package app.lessphone

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import app.lessphone.service.LessPhoneService
import app.lessphone.service.QuietService
import app.lessphone.service.ShortsService
import app.lessphone.service.SiteService
import java.io.File
import java.time.LocalDateTime
import java.util.Collections
import java.util.IdentityHashMap

/** Safe, non-PII diagnostic state attached to a problem report. */
data class Diagnostics(
    val versionName: String,
    val versionCode: Int,
    val androidRelease: String,
    val sdkInt: Int,
    val manufacturer: String,
    val model: String,
    val defaultHome: Boolean,
    val keepHome: Boolean,
    val accessEnabled: Boolean,
    val shortsEnabled: Boolean,
    val sitesEnabled: Boolean,
    val quietEnabled: Boolean,
    val batteryUnrestricted: Boolean?,
)

/** Keeps the last crash on the phone, where the user can read it and decide whether to send it. */
object CrashLog {
    internal const val FORMAT_MARKER = "# lessphone-crash-v2"
    private const val MAX_CRASH_CHARS = 12_000
    private val CRASH_VERSION = Regex("""^Crash version: [A-Za-z0-9._+-]+ \(\d+\)$""")
    private val TIMESTAMP = Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?$""")
    private val STACK_FRAME = Regex("""^(\s+)at ([A-Za-z0-9_$.<>/-]+)\(([A-Za-z0-9_.$ -]+(?::\d+)?)\)$""")
    private val ELIDED_FRAMES = Regex("""^(\s*)\.\.\. (\d+) more$""")
    private val EXCEPTION_HEADER = Regex(
        """^(\s*)(Caused by: |Suppressed: )?([A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*(?:\.[A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*)+|[A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*(?:Exception|Error|Throwable))(?::.*)?$""",
    )
    private val CIRCULAR_HEADER = Regex(
        """^(\s*)(Caused by: |Suppressed: )?\[CIRCULAR REFERENCE:\s*([A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*(?:\.[A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*)+|[A-Za-z_${'$'}][A-Za-z0-9_${'$'}]*(?:Exception|Error|Throwable))(?::[^\]]*)?\]$""",
    )

    private fun file(context: Context) = File(context.noBackupFilesDir, "crash.txt")

    fun install(context: Context) {
        val app = context.applicationContext
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file(app).writeText(formatRecord(error)) }
            next?.uncaughtException(thread, error)
        }
    }

    /** Formats a crash file with a format marker, crashing build version, timestamp, and sanitized stack trace. */
    fun formatRecord(
        error: Throwable,
        at: LocalDateTime = LocalDateTime.now(),
        versionName: String = BuildConfig.VERSION_NAME,
        versionCode: Int = BuildConfig.VERSION_CODE,
        maxChars: Int = MAX_CRASH_CHARS,
    ): String {
        val header = "$FORMAT_MARKER\nCrash version: $versionName ($versionCode)\n$at\n"
        val remaining = (maxChars - header.length).coerceAtLeast(0)
        return header + sanitize(error, maxChars = remaining)
    }

    /** Formats [error] keeping only exception class names and stack frames (never arbitrary message text). */
    fun sanitize(error: Throwable, maxChars: Int = MAX_CRASH_CHARS): String {
        val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        val out = StringBuilder()

        fun appendThrowable(t: Throwable, indent: String, prefix: String) {
            if (out.length >= maxChars) return
            if (!seen.add(t)) {
                out.append(indent).append(prefix).append("[CIRCULAR REFERENCE: ").append(t.javaClass.name).append("]\n")
                return
            }
            out.append(indent).append(prefix).append(t.javaClass.name).append('\n')
            for (frame in t.stackTrace) {
                if (out.length >= maxChars) return
                out.append(indent).append("\tat ").append(frame.toString()).append('\n')
            }
            for (suppressed in t.suppressed) {
                if (out.length >= maxChars) return
                appendThrowable(suppressed, "$indent\t", "Suppressed: ")
            }
            val cause = t.cause
            if (cause != null && out.length < maxChars) {
                appendThrowable(cause, indent, "Caused by: ")
            }
        }

        appendThrowable(error, "", "")
        return out.toString().trimEnd().take(maxChars)
    }

    /**
     * Parses a stored crash file written with [FORMAT_MARKER].
     * Unrecognized legacy files lacking the marker are discarded rather than regex-sanitized.
     */
    fun parseStored(raw: String, maxChars: Int = MAX_CRASH_CHARS): String? {
        val lines = raw.lineSequence().iterator()
        if (!lines.hasNext() || lines.next().trimEnd('\r') != FORMAT_MARKER) return null
        val out = StringBuilder()
        while (lines.hasNext() && out.length < maxChars) {
            val line = lines.next().trimEnd('\r')
            val safe = when {
                CRASH_VERSION.matches(line) -> line
                TIMESTAMP.matches(line) -> line
                STACK_FRAME.matches(line) -> line
                ELIDED_FRAMES.matches(line) -> line
                else -> {
                    val circular = CIRCULAR_HEADER.matchEntire(line)
                    val header = if (circular == null) EXCEPTION_HEADER.matchEntire(line) else null
                    when {
                        circular != null -> "${circular.groupValues[1]}${circular.groupValues[2]}[CIRCULAR REFERENCE: ${circular.groupValues[3]}]"
                        header != null -> "${header.groupValues[1]}${header.groupValues[2]}${header.groupValues[3]}"
                        else -> null
                    }
                }
            }
            if (safe != null) {
                if (out.isNotEmpty()) out.append('\n')
                out.append(safe)
            }
        }
        return out.toString().take(maxChars).takeIf { it.isNotBlank() }
    }

    fun collect(
        context: Context,
        defaultHome: Boolean = isDefaultHome(context),
        keepHome: Boolean = (context.applicationContext as? LessPhoneApp)?.model?.prefs?.value?.keepHome ?: false,
    ): Diagnostics = Diagnostics(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        androidRelease = Build.VERSION.RELEASE.orEmpty(),
        sdkInt = Build.VERSION.SDK_INT,
        manufacturer = Build.MANUFACTURER.orEmpty(),
        model = Build.MODEL.orEmpty(),
        defaultHome = defaultHome,
        keepHome = keepHome,
        accessEnabled = runCatching { LessPhoneService.isEnabled(context) }.getOrDefault(false),
        shortsEnabled = runCatching { ShortsService.isEnabled(context) }.getOrDefault(false),
        sitesEnabled = runCatching { SiteService.isEnabled(context) }.getOrDefault(false),
        quietEnabled = runCatching { QuietService.isEnabled(context) }.getOrDefault(false),
        batteryUnrestricted = runCatching {
            context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrNull(),
    )

    fun format(info: Diagnostics, crash: String?): String = buildString {
        appendLine("LessPhone ${info.versionName} (${info.versionCode})")
        appendLine("Android ${info.androidRelease} (API ${info.sdkInt}), ${info.manufacturer} ${info.model}")
        val mode = when {
            info.keepHome && !info.defaultHome -> "keep-home"
            info.keepHome -> "keep-home (still default home)"
            info.defaultHome -> "default-home"
            else -> "not-default-home"
        }
        appendLine("Mode: $mode")
        fun state(on: Boolean) = if (on) "on" else "off"
        appendLine(
            "Services: LessPhoneService=${state(info.accessEnabled)}, " +
                "ShortsService=${state(info.shortsEnabled)}, " +
                "SiteService=${state(info.sitesEnabled)}, " +
                "QuietService=${state(info.quietEnabled)}",
        )
        val battery = when (info.batteryUnrestricted) {
            true -> "unrestricted"
            false -> "optimized"
            null -> "unknown"
        }
        appendLine("Battery optimization: $battery")
        appendLine()
        val safeCrash = crash?.let(::parseStored)
        append(safeCrash ?: "No crash recorded.")
    }

    fun report(
        context: Context,
        defaultHome: Boolean = isDefaultHome(context),
        keepHome: Boolean = (context.applicationContext as? LessPhoneApp)?.model?.prefs?.value?.keepHome ?: false,
    ): String {
        val crashFile = file(context)
        val raw = runCatching { crashFile.readText() }.getOrNull()
        val crash = raw?.takeIf { parseStored(it) != null }
        if (raw != null && crash == null) runCatching { crashFile.delete() }
        return format(collect(context, defaultHome = defaultHome, keepHome = keepHome), crash)
    }

    private fun isDefaultHome(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
        else context.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName == context.packageName
    }.getOrDefault(false)
}
