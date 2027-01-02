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

            assertTrue(activity.copyReport("exact snapshot"))
            val clip = activity.getSystemService(ClipboardManager::class.java).primaryClip
            assertEquals("exact snapshot", clip?.getItemAt(0)?.text?.toString())
        } finally {
            controller.destroy()
        }
    }

    @Test fun sanitizeStripsMessagesFromOuterCauseAndSuppressedExceptions() {
        val root = IllegalArgumentException("secret path /sdcard/private/token.txt")
        val suppressed = SecurityException("https://private.example/auth?key=supersecret")
        val outer = IllegalStateException("user typed confidential note", root).apply {
            addSuppressed(suppressed)
        }
        val clean = CrashLog.sanitize(outer)
        assertTrue(clean.contains("java.lang.IllegalStateException"))
        assertTrue(clean.contains("Caused by: java.lang.IllegalArgumentException"))
        assertTrue(clean.contains("Suppressed: java.lang.SecurityException"))
        assertTrue(clean.contains("\tat app.lessphone.CrashLogTest."))
        for (secret in listOf("/sdcard/private/token.txt", "private.example", "supersecret", "confidential note")) {
            assertFalse("sanitized trace must not contain $secret", clean.contains(secret))
        }
    }

    @Test fun sanitizeRespectsCharacterCap() {
        val error = RuntimeException("secret")
        error.stackTrace = Array(400) { i ->
            StackTraceElement("app.lessphone.VeryLongClassNameNumber$i", "veryLongMethodName", "File$i.kt", i + 1)
        }
        val clean = CrashLog.sanitize(error, maxChars = 12_000)
        assertTrue("expected <= 12000 chars, got ${clean.length}", clean.length <= 12_000)
        assertFalse(clean.contains("secret"))
    }

    @Test fun reportSanitizesLegacyRawCrashFileIncludingMultilineMessages() {
        val file = File(app.noBackupFilesDir, "crash.txt")
        try {
            file.writeText(
                """
                2027-01-02T01:23:45.678
                java.lang.IllegalStateException: Cannot open /storage/emulated/0/Downloads/secret.json
                extra line with user input: alice@example.com
                	at app.lessphone.data.LauncherModel.prepareImport(LauncherModel.kt:540)
                	Suppressed: java.io.IOException: https://secret.example/callback?code=999
                		at app.lessphone.MainActivity.onDisk(MainActivity.kt:120)
                Caused by: java.io.FileNotFoundException: /data/user/0/my-secret-file.txt
                	at java.base/java.io.FileInputStream.open(Native Method)
                	... 12 more
                """.trimIndent(),
            )
            val report = CrashLog.report(app, defaultHome = true, keepHome = false)
            assertTrue(report.contains("2027-01-02T01:23:45.678"))
            assertTrue(report.contains("java.lang.IllegalStateException"))
            assertTrue(report.contains("\tat app.lessphone.data.LauncherModel.prepareImport(LauncherModel.kt:540)"))
            assertTrue(report.contains("\tSuppressed: java.io.IOException"))
            assertTrue(report.contains("Caused by: java.io.FileNotFoundException"))
            assertTrue(report.contains("\tat java.base/java.io.FileInputStream.open(Native Method)"))
            assertTrue(report.contains("\t... 12 more"))
            for (secret in listOf("secret.json", "alice@example.com", "secret.example", "code=999", "my-secret-file.txt")) {
                assertFalse("legacy crash report must not leak $secret", report.contains(secret))
            }
        } finally {
            file.delete()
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
