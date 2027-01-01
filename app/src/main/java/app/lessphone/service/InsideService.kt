package app.lessphone.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.lessphone.core.Feed
import app.lessphone.core.Site

/**
 * What [ShortsService] and [SiteService] share. Both have to look inside a window, which [LessPhoneService]
 * must stay unable to do, and each is a switch of its own.
 */
abstract class InsideService : AccessibilityService() {
    protected val handler = Handler(Looper.getMainLooper())
    private val looking = Runnable(::look)
    private var lookedAt = -LOOK_GAP_MS

    /** Whether there is anything to find in [pkg]. */
    protected abstract fun watches(pkg: String?): Boolean

    /** The window of [pkg] is in front. */
    protected abstract fun lookInto(root: AccessibilityNodeInfo, pkg: String)

    protected abstract fun disconnected()

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!watches(event.packageName?.toString())) return
        // Looking makes the app search its whole window, and some change theirs several times a second.
        val wait = lookedAt + LOOK_GAP_MS - SystemClock.uptimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || wait <= 0) look()
        else {
            handler.removeCallbacks(looking)
            handler.postDelayed(looking, wait)
        }
    }

    protected fun look() {
        handler.removeCallbacks(looking)
        lookedAt = SystemClock.uptimeMillis()
        val root = rootInActiveWindow ?: return
        // Something else may be in front, such as LessPhone's own question: nothing to learn there.
        val pkg = root.packageName?.toString() ?: return
        if (watches(pkg)) lookInto(root, pkg)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        shutDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    private fun shutDown() {
        handler.removeCallbacksAndMessages(null)
        disconnected()
    }

    private companion object {
        const val LOOK_GAP_MS = 1_000L
    }
}

/**
 * Leaves [key] without leaving more than that, if it is a part of an app. False if only going home is left.
 * With [home] a website leads home as well, instead of back to where it was opened from.
 */
fun leaveInside(key: String, home: Boolean = true): Boolean = when {
    Feed.of(key) != null -> ShortsService.leave()
    Site.of(key) != null -> SiteService.leave(key, home)
    else -> false
}

/** The home screen in use, LessPhone or another. */
fun Context.homePackage(): String? = packageManager.resolveActivity(
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY,
)?.activityInfo?.packageName

/**
 * The home screens that came with the phone. While another one is in use, its recent apps are still
 * drawn by one of these.
 */
fun Context.builtInHomes(): Set<String> {
    val settings = packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName
    return packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        .map { it.activityInfo }
        .filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0 }
        // Settings stands in as home while the phone starts up.
        .mapTo(HashSet()) { it.packageName } - setOfNotNull(settings)
}

/**
 * Leads home without it counting as the user leaving. That is what makes Android shrink a video into a
 * small window that plays on, and the home button, or pressing it for the user, always counts.
 */
fun AccessibilityService.goHome() {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    if (runCatching { startActivity(home) }.isFailure) performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
}

/** While one of the services is on its way out, nobody is asked about what is still on the screen. */
val leavingInside: Boolean get() = ShortsService.leaving || SiteService.leaving
