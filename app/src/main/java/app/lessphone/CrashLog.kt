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
    private fun file(context: Context) = File(context.noBackupFilesDir, "crash.txt")

    fun install(context: Context) {
        val app = context.applicationContext
        val next = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file(app).writeText("${LocalDateTime.now()}\n${error.stackTraceToString().take(12_000)}") }
            next?.uncaughtException(thread, error)
        }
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
        append(crash?.takeIf { it.isNotBlank() } ?: "No crash recorded.")
    }

    fun report(
        context: Context,
        defaultHome: Boolean = isDefaultHome(context),
        keepHome: Boolean = (context.applicationContext as? LessPhoneApp)?.model?.prefs?.value?.keepHome ?: false,
    ): String {
        val crash = runCatching { file(context).readText() }.getOrNull()
        return format(collect(context, defaultHome = defaultHome, keepHome = keepHome), crash)
    }

    private fun isDefaultHome(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
        else context.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName == context.packageName
    }.getOrDefault(false)
}
