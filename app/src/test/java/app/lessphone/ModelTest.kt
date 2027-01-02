package app.lessphone

import androidx.test.core.app.ApplicationProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.os.Looper
import android.os.SystemClock
import app.lessphone.core.Extensions
import app.lessphone.core.AppDay
import app.lessphone.core.AppEntry
import app.lessphone.core.Day
import app.lessphone.core.Hours
import app.lessphone.core.Limits
import app.lessphone.core.Prefs
import app.lessphone.core.SetupStep
import app.lessphone.data.LauncherModel
import app.lessphone.data.PrefsFormat
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ModelTest {
    private val model get() = ApplicationProvider.getApplicationContext<LessPhoneApp>().model

    @Test fun settingsFromTheFirstVersionsStillLoad() {
        val old = """{"favourites":["com.a/A@0","com.b/B@0"],"renamed":{"com.a/A@0":"Mail"},"timed":["com.b"],
            "lastMinutes":{"com.b":20},"pauseSeconds":5,"snow":"December","gone":1,"actions":{"SwipeUp":{"act":"Camera"}}}"""
        assertTrue(model.import(old))
        val p = model.prefs.value
        assertEquals(listOf("com.a/A@0", "com.b/B@0"), p.favourites)
        assertEquals(setOf("com.b"), p.rules.timed)
        assertTrue(p.budgets.isEmpty() && !p.quiet.on)
    }

    /** Before there was one wait for all, each app had its own, and its own break. */
    @Test fun waitsAndBreaksOfSingleAppsCarryOver() {
        val old = """{"timed":["a"],"waits":{"b":20,"a":5},"breaks":{"b":30},"pauseSeconds":15,"wantedAt":9999999999999,"slowToLoosen":true,
            "wanted":{"timed":[],"waits":{"b":5},"breaks":{},"pauseSeconds":0}}"""
        val p = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString(app.lessphone.data.PrefsFormat, old)
        assertEquals(setOf("a", "b"), p.rules.timed)
        assertTrue(p.rules.block)
        assertEquals(setOf("b"), p.chosen.timed)
        assertFalse(p.chosen.block)
    }

    @Test fun aBackupBringsEverythingBack() {
        model.update { it.copy(favourites = listOf("x"), statusBar = true) }
        model.changeRules { it.withBudget("com.b", 15).withOpens("com.b", 5).withWeekend("com.b", 45).copy(together = 60, opensEach = 9, growing = true, dayStart = 240) }
        val saved = model.export()
        val before = model.prefs.value
        model.update { Prefs() }
        assertTrue(model.import(saved))
        assertEquals(before, model.prefs.value)
    }

    @Test fun otherFilesAreRefusedAndChangeNothing() {
        model.update { it.copy(statusBar = true) }
        for (text in listOf("", "hello", "[1,2]", "{}", "{\"name\":\"other\",\"version\":1}", "{\"favourites\":7}")) assertFalse(text, model.import(text))
        assertTrue(model.prefs.value.statusBar)
    }

    @Test fun aBackupIsNoWayAroundSlowLimits() {
        model.changeRules { it.copy(slowToLoosen = true).withBudget("com.b", 5) }
        assertTrue(model.import("""{"favourites":[]}"""))
        assertEquals(5, model.prefs.value.rules.budgets["com.b"])
        assertNull(model.prefs.value.chosen.budgets["com.b"])
    }

    /** Each of these would crash the page that shows it, or the home screen itself. */
    @Test fun aDamagedBackupIsPutRight() {
        val text = """{"favourites":["a","a"],"folders":[{"key":"f","name":"A","apps":["x","x"]},{"key":"f","name":"B"}],
            "hours":[{"key":"h","days":[0,1,9],"start":-5,"end":99999},{"key":"h"}],
            "quiet":{"times":[1200,-60,480,480]},"waits":[1],"breaks":{"a":"x"},"budgets":{"a":-3}}"""
        assertTrue(model.import(text))
        val p = model.prefs.value
        assertEquals(listOf("a"), p.favourites)
        assertEquals(listOf("x"), p.folders.single().apps)
        val hours = p.hours.single()
        assertEquals(setOf(1), hours.days)
        assertTrue(hours.start in 0 until 1440 && hours.end in 0 until 1440)
        assertEquals(listOf(480, 1200, 1380), p.quiet.times)
        assertFalse(p.block)
        assertTrue(p.budgets.values.all { it >= 0 })
    }

    @Test fun oldModeSettingsDoNotOverrideHomeOrBlockApps() {
        val old = """{"favourites":["mail"],"modes":[{"id":"work","name":"Work","home":["other"],"closed":["mail"]}],
            "run":{"id":"work"},"actions":{"SwipeRight":{"act":"Modes"}}}"""
        assertTrue(model.import(old))
        assertEquals(listOf("mail"), model.prefs.value.favourites)
        assertNull(model.promptBefore("mail"))
        assertFalse(model.export().contains("work"))
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun file(name: String) = File(context.noBackupFilesDir, name)
    private fun day(ago: Long, ms: Long) = Day(LocalDate.now().minusDays(ago).toString(), mapOf("ig" to AppDay(1, ms)))

    /** A model of its own whose file work only happens when [disk] is run. */
    private fun fresh(disk: ArrayDeque<Runnable> = ArrayDeque()) =
        LauncherModel(context, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), java.util.concurrent.Executor { disk.add(it) }.asCoroutineDispatcher())

    private fun ArrayDeque<Runnable>.run() { while (isNotEmpty()) removeFirst().run() }

    @Test fun pastDaysAreThereEvenBeforeTheyWereReadOnTheSide() {
        file("today.json").writeText(Json.encodeToString(Day.serializer(), day(1, 60_000)))
        file("past.json").writeText(Json.encodeToString(ListSerializer(Day.serializer()), listOf(day(3, 120_000), day(2, 180_000))))
        val disk = ArrayDeque<Runnable>()
        val model = fresh(disk)
        // The day ends while only a decision is being made. It has to reach the disk with the next save.
        model.countUsage()
        assertEquals(360_000L, model.spent("ig")?.week)
        model.onFront(null)
        disk.run()
        val saved = Json.decodeFromString(ListSerializer(Day.serializer()), file("past.json").readText())
        assertEquals(listOf(day(3, 0).date, day(2, 0).date, day(1, 0).date), saved.map { it.date })
        assertEquals(LocalDate.now().toString(), Json.decodeFromString(Day.serializer(), file("today.json").readText()).date)
    }

    @Test fun nothingIsWrittenWhenNothingWasCounted() {
        val disk = ArrayDeque<Runnable>()
        val model = fresh(disk)
        model.onFront("ig")
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(1))
        model.onFront(null)
        disk.run()
        assertTrue(SystemClock.elapsedRealtime() > 0 && file("today.json").delete())
        model.promptBefore("mail")
        model.settleUsage()
        disk.run()
        assertFalse(file("today.json").exists())
    }

    @Test fun afterAReinstallTheGuideAsksForAccessAgainAndKeepsTheRest() {
        val prefs = File(context.filesDir, "prefs.json")
        val done = Prefs(favourites = listOf("x"), timed = setOf("ig")).atSetup(null)
        prefs.writeText(Json.encodeToString(Prefs.serializer(), done))
        file("apps.json").writeText("[]")
        assertNull("an update changes nothing", fresh().prefs.value.setupStep)
        // Android brings back the settings, but not what is only of this installation.
        file("apps.json").delete()
        val back = fresh().prefs.value
        assertEquals(SetupStep.Welcome, back.setupStep)
        assertEquals(done, back.atSetup(null))
        assertNull("nor for those from before there was a guide", done.copy(setup = null).setupStep)
    }

    @Test fun theListKeepsUpWithEveryKindOfChange() {
        val apps = listOf("Mail", "Zoom", "Álbum").map { AppEntry("p.$it", "A", 0, it) }
        file("apps.json").writeText(Json.encodeToString(ListSerializer(AppEntry.serializer()), apps))
        val model = fresh()
        fun names() = model.catalog.value.apps.map { it.name }
        val zoom = apps[1].id
        assertEquals(listOf("Álbum", "Mail", "Zoom"), names())
        model.update { it.withFavourite(zoom) }
        assertEquals("Zoom", model.catalog.value.favourites.single().name)
        model.update { it.renamed(zoom, "Calls", "Zoom") }
        assertEquals(listOf("Álbum", "Calls", "Mail"), names())
        assertEquals("Calls", model.catalog.value.favourites.single().name)
        model.update { it.toggledHidden(zoom) }
        assertEquals(listOf("Álbum", "Mail"), names())
        assertEquals("Calls", model.catalog.value.hidden.single().name)
        model.update { Prefs() }
        assertEquals(listOf("Álbum", "Mail", "Zoom"), names())
    }

    @Test fun movingTheStartOfTheDayIsNoWayAroundALimitThatIsReached() {
        val now = java.time.LocalDateTime.now()
        val minute = now.hour * 60 + now.minute
        // Only before six in the morning can it change which day it is.
        model.changeRules { it.copy(dayStart = 360, timed = setOf("com.b"), opensEach = 1) }
        assertEquals(now.toLocalDate().minusDays(if (minute < 360) 1 else 0), model.day())
        model.onFront("com.b")
        model.onFront(null)
        assertTrue(model.hasActiveDailyLimit())
        assertEquals(app.lessphone.core.Prompt.LimitUp("com.b", app.lessphone.core.Cap.Opens), model.promptBefore("com.b"))
        assertEquals(minute < 360, model.loosensActiveBlock { it.copy(dayStart = 0) })
        assertTrue(model.loosensActiveBlock { it.copy(opensEach = 2) })
    }

    @Test fun aPendingScheduleEditSurvivesReload() {
        val night = Hours("sleep", apps = setOf("ig"))
        val prefs = Prefs(hours = listOf(night), slowToLoosen = true)
        val at = LocalDateTime.parse("2026-12-25T22:30")
        for (change in listOf(night.copy(start = 23 * 60), night.copy(days = setOf(1)), night.copy(apps = setOf("yt")))) {
            val pending = prefs.withRules(1000) { it.withHours(change) }
            fun reload(p: Prefs) = Json.decodeFromString(PrefsFormat, Json.encodeToString(PrefsFormat, p)).checked().settled(2000)
            val restored = reload(pending)
            // Files written by earlier releases used the same key for the old and new schedules.
            assertEquals(restored, reload(pending.copy(hours = listOf(change, night))))
            assertEquals(pending.wantedAt, restored.wantedAt)
            assertTrue(Limits(restored.rules, at = at).closed("ig") != null)
            assertEquals(listOf(change), restored.settled(restored.wantedAt).hours)
            assertTrue(Limits(restored.withoutWanted().checked().rules, at = at).closed("ig") != null)
        }
    }

    @Test fun restoringAnOlderBackupRequiresTheActiveBlockWait() {
        val backup = model.export()
        model.changeRules { it.withBlock(setOf("ig"), System.currentTimeMillis() + 3_600_000) }
        assertFalse(model.import(backup))
        val restore = model.prepareImport(backup)!!
        assertTrue(restore.needsWait)
        assertTrue(model.limits().closed("ig") != null)
        restore.apply()
        assertNull(model.limits().closed("ig"))
    }

    @Test fun anApprovedExceptionSurvivesProcessRestartUntilItsDeadline() {
        val disk = ArrayDeque<Runnable>()
        val first = fresh(disk)
        first.changeRules { it.withOpens("ig", 1) }
        first.onFront("ig")
        first.onFront(null)
        assertTrue(first.promptBefore("ig") != null)
        first.startSession("ig", 300, extra = true)
        disk.run()
        val restored = fresh()
        assertNull(restored.promptBefore("ig"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(5))
        assertTrue(restored.promptBefore("ig") != null)
    }

    @Test fun extensionsAreCountedPerAppAndLimitedAtAcceptance() {
        model.changeRules { it.copy(timed = setOf("a", "b"), extensions = Extensions(3, 1)) }
        assertTrue(model.startSession("a", 900, extra = true))
        assertEquals(180_000L, model.sessions.remaining("a", SystemClock.elapsedRealtime()))
        assertFalse(model.startSession("a", 60, extra = true))
        assertEquals(1, model.useToday("a").extended)
        assertEquals(0, model.limits().extraMinutes("a"))
        assertTrue(model.hasActiveDailyLimit())
        assertTrue(model.startSession("b", 180, extra = true))
        assertTrue(model.startSession("a", 60))
        assertEquals(1, model.useToday("a").extended)
        model.changeRules { it.copy(slowToLoosen = true) }
        model.clearUsage()
        assertEquals(0, model.limits().extraMinutes("a"))
    }

    @Test fun enablingExtraTimeDuringAClosureIsLoosening() {
        model.changeRules { it.withBudget("site", 0).copy(extensions = Extensions(daily = 0)) }
        assertFalse(model.startSession("site", 300, extra = true))
        assertTrue(model.loosensActiveBlock { it.copy(extensions = Extensions()) })
        val text = model.export()
        model.update { Prefs() }
        assertTrue(model.import(text))
        assertEquals(Extensions(daily = 0), model.prefs.value.extensions)
    }

    @Test fun oemEmergencySafetyAndInCallPackagesAreAlwaysExempt() {
        val emergencyHandler = shadowOf(context.packageManager)
            .addActivityIfNotPresent(ComponentName("com.vendor.emergencydialer", "com.vendor.emergencydialer.Dial"))
        @Suppress("DEPRECATION")
        shadowOf(context.packageManager).setResolveInfosForIntent(
            Intent("com.android.phone.EmergencyDialer.DIAL"),
            listOf(ResolveInfo().apply { activityInfo = emergencyHandler }),
        )
        val freshModel = fresh()
        val expected = listOf(
            "com.google.android.apps.safetyhub",
            "com.samsung.android.incallui",
            "com.android.incallui",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.samsung.android.emergency",
            "com.android.emergency",
            "com.android.cellbroadcastreceiver",
            "com.google.android.cellbroadcastreceiver",
            "com.samsung.android.cellbroadcastreceiver",
            "com.oplus.sos",
            "com.miui.sos",
            "com.vendor.emergencydialer",
        )
        for (pkg in expected) {
            assertTrue("$pkg should be exempt", pkg in freshModel.exempt)
        }
        freshModel.changeRules { rules ->
            expected.fold(rules) { r, pkg -> r.toggledTimed(pkg).withBudget(pkg, 0) }
        }
        for (pkg in expected) {
            assertNull("$pkg must never be prompted or blocked", freshModel.promptBefore(pkg))
        }
    }

    @Test fun pinningWhenHomeIsFullReturnsFalseAndLeavesFavouritesAtTen() {
        val full = (1..Prefs.MAX_FAVOURITES).map { "p.app$it/Main@0" }
        model.update { it.copy(favourites = full) }
        val shortcut = android.content.pm.ShortcutInfo.Builder(context, "s1")
            .setShortLabel("News")
            .setIntent(Intent(Intent.ACTION_VIEW))
            .build()
        assertFalse(model.pinned(shortcut))
        assertEquals(full, model.prefs.value.favourites)

        model.update { it.copy(favourites = full.dropLast(1)) }
        assertTrue(model.pinned(shortcut))
        assertEquals(Prefs.MAX_FAVOURITES, model.prefs.value.favourites.size)
    }

    @Test fun defaultBrowserResolvesCurrentDefaultBrowserPackage() {
        val firefox = shadowOf(context.packageManager)
            .addActivityIfNotPresent(ComponentName("org.mozilla.firefox", "org.mozilla.firefox.App"))
        @Suppress("DEPRECATION")
        shadowOf(context.packageManager).setResolveInfosForIntent(
            Intent(Intent.ACTION_VIEW, android.net.Uri.fromParts("https", "", null)).addCategory(Intent.CATEGORY_BROWSABLE),
            listOf(ResolveInfo().apply { activityInfo = firefox }),
        )
        assertEquals("org.mozilla.firefox", model.defaultBrowser())
    }
}
