package app.lessphone

import android.content.ClipboardManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.lessphone.core.Prefs
import app.lessphone.core.Quiet
import app.lessphone.core.Site
import app.lessphone.ui.SUPPORT_EMAIL
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CrashLogTest {
    private val app get() = ApplicationProvider.getApplicationContext<LessPhoneApp>()

    @Test fun formatIncludesSafeDiagnosticsWithoutPii() {
        val report = CrashLog.format(
            Diagnostics(
                versionName = "1.0.0-beta.2",
                versionCode = 5,
                androidRelease = "15",
                sdkInt = 35,
                manufacturer = "Google",
                model = "Pixel 9",
                defaultHome = false,
                keepHome = true,
                accessEnabled = true,
                shortsEnabled = false,
                sitesEnabled = true,
                quietEnabled = false,
                batteryUnrestricted = true,
            ),
            crash = null,
        )
        assertTrue(report.contains("LessPhone 1.0.0-beta.2 (5)"))
        assertTrue(report.contains("Android 15 (API 35), Google Pixel 9"))
        assertTrue(report.contains("Mode: keep-home"))
        assertTrue(report.contains("Services: LessPhoneService=on, ShortsService=off, SiteService=on, QuietService=off"))
        assertTrue(report.contains("Battery optimization: unrestricted"))
        assertTrue(report.contains("No crash recorded."))
    }

    @Test fun reportOmitsPrivateSettingsAppsContactsAndWebsites() {
        File(app.noBackupFilesDir, "crash.txt").delete()
        app.model.update {
            Prefs(
                favourites = listOf("com.secret.app/Main@0"),
                timed = setOf("com.secret.app", Site.key("private-site.example")),
                quiet = Quiet(on = true, people = setOf("com.whatsapp|Alice Secret")),
            )
        }
        app.model.onFront("com.secret.app")
        app.model.onFront(null)

        val report = CrashLog.report(app, defaultHome = true, keepHome = false)
        assertTrue(report.contains("LessPhone ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"))
        assertTrue(report.contains("Mode: default-home"))
        assertTrue(report.contains("Services: LessPhoneService="))
        assertTrue(report.contains("Battery optimization:"))
        for (forbidden in listOf("com.secret.app", "private-site.example", "Alice Secret", "com.whatsapp")) {
            assertFalse("report must not leak $forbidden", report.contains(forbidden))
        }
    }

    @Test fun shareReportIntentPreFillsSupportEmailAndSubject() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        try {
            val activity = controller.get()
            val intent = activity.buildShareReportIntent("sample diagnostics")
            assertEquals(Intent.ACTION_SEND, intent.action)
            assertEquals("text/plain", intent.type)
            assertArrayEquals(arrayOf(SUPPORT_EMAIL), intent.getStringArrayExtra(Intent.EXTRA_EMAIL))
            assertTrue(intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().contains(BuildConfig.VERSION_NAME))
            assertEquals("sample diagnostics", intent.getStringExtra(Intent.EXTRA_TEXT))

            activity.copyReport()
            val clip = activity.getSystemService(ClipboardManager::class.java).primaryClip
            assertTrue(clip?.getItemAt(0)?.text?.toString().orEmpty().contains("LessPhone ${BuildConfig.VERSION_NAME}"))
        } finally {
            controller.destroy()
        }
    }

    @Test fun cancellingSaveBackupPickerClearsPendingCallback() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        try {
            val activity = controller.get()
            var invoked = false
            activity.saveBackup { invoked = true }
            assertTrue(activity.hasPendingBackupCallback())
            activity.onSaveBackupResult(null)
            assertFalse("cancelling picker must clear backupDone", activity.hasPendingBackupCallback())
            assertFalse("cancelling picker must not invoke callback", invoked)
        } finally {
            controller.destroy()
        }
    }
}
