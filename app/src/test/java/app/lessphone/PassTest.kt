package app.lessphone

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.lessphone.core.Offers
import app.lessphone.core.Pass
import app.lessphone.core.Plan
import app.lessphone.core.Prefs
import app.lessphone.core.Prompt
import app.lessphone.core.Rules
import app.lessphone.data.LauncherModel
import app.lessphone.data.Shop
import app.lessphone.ui.LauncherRoot
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val DAY = 24 * 60 * 60_000L

@RunWith(RobolectricTestRunner::class)
class PassTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun sevenWholeDaysAreFree() {
        val pass = Pass(since = 1_000)
        assertEquals(7, pass.daysLeft(1_000))
        assertEquals(7, pass.daysLeft(1_001))
        assertEquals(1, pass.daysLeft(1_000 + 7 * DAY - 1))
        assertTrue(pass.holds(1_000 + 7 * DAY - 1))
        assertEquals(0, pass.daysLeft(1_000 + 7 * DAY))
        assertFalse(pass.holds(1_000 + 7 * DAY))
        // A clock that was wrong never shows more than there is.
        assertEquals(7, pass.daysLeft(-30 * DAY))
    }

    @Test fun anyPlanKeepsLimitsAndTheBestOneCounts() {
        for (plan in Plan.entries) assertTrue(Pass(0, setOf(plan)).holds(400 * DAY))
        assertEquals(Plan.Lifetime, Pass(0, setOf(Plan.Monthly, Plan.Lifetime)).plan)
        assertEquals(Plan.Yearly, Plan.of("lessphone_yearly"))
        assertNull(Plan.of("something_else"))
    }

    private fun sold(pass: Pass?): LauncherModel {
        val file = File(context.filesDir, "pass.json")
        if (pass == null) file.delete() else file.writeText(Json.encodeToString(Pass.serializer(), pass))
        return LauncherModel(context, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), sold = true)
    }

    @Test fun theFreeWeekBeginsWithTheFirstStartAndDoesNotBeginAgain() {
        assertEquals(7, sold(null).pass.value!!.daysLeft(System.currentTimeMillis()))
        val begun = System.currentTimeMillis() - 5 * DAY
        assertEquals(begun, sold(Pass(begun)).pass.value!!.since)
    }

    @Test fun limitsStopAfterTheFreeWeekAndComeBackWithAPlan() {
        val model = sold(Pass(System.currentTimeMillis() - 8 * DAY))
        var looks = 0
        model.onLimitsChanged = { looks++ }
        model.changeRules { Rules(timed = setOf("a"), budgets = mapOf("b" to 0), blockedUntil = mapOf("c" to System.currentTimeMillis() + DAY)) }
        for (app in listOf("a", "b", "c")) assertNull(app, model.promptBefore(app))
        assertTrue(model.rulesInForce.limited.isEmpty())
        // What was chosen is still there, and changing it needs no wait: it blocks nothing.
        assertEquals(setOf("a", "b", "c"), model.prefs.value.rules.limited)
        assertFalse(model.loosensActiveBlock { Rules() })
        assertFalse(model.hasActiveDailyLimit())

        looks = 0
        model.owns(setOf(Plan.Monthly))
        assertEquals("the app in front is looked at again", 1, looks)
        assertTrue(model.promptBefore("a") is Prompt.Ask)
        assertTrue(model.promptBefore("b") is Prompt.Closed)
        assertTrue(model.promptBefore("c") is Prompt.Closed)

        // Cancelled or paid back.
        model.owns(emptySet())
        assertNull(model.promptBefore("a"))
    }

    @Test fun limitsHoldDuringTheFreeWeek() {
        val model = sold(Pass(System.currentTimeMillis() - 6 * DAY))
        model.changeRules { it.copy(timed = setOf("a")) }
        assertTrue(model.promptBefore("a") is Prompt.Ask)
    }

    /** Previews and debug builds are unknown to Google Play. They must not run out. */
    @Test fun otherBuildsAreNeverSold() {
        assertFalse(context.packageName == Shop.SOLD_AS)
        val model = ApplicationProvider.getApplicationContext<LessPhoneApp>().model
        assertNull(model.pass.value)
        assertNull(model.shop)
        model.changeRules { it.copy(timed = setOf("a")) }
        assertTrue(model.promptBefore("a") is Prompt.Ask)
    }

    /** With Google's own library, on a phone without Google Play. Nobody loses a plan over it. */
    @Test fun withoutGooglePlayNothingIsLost() {
        var said: Set<Plan>? = null
        val shop = Shop(context, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) { said = it }
        shop.openPage()
        repeat(20) { shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1)); Thread.sleep(20) }
        assertEquals(Offers.State.Unreachable, shop.offers.value.state)
        assertNull(said)
        shop.closePage()
    }
}

@RunWith(RobolectricTestRunner::class)
class PlanPageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val host = FakeHost(FakeHost.eight).apply { offers.value = ready }
    private val ready get() = Offers(mapOf(Plan.Monthly to "€0.00", Plan.Yearly to "€0.00", Plan.Lifetime to "€0.00"), Offers.State.Ready)

    private fun start(daysAgo: Int, vararg owned: Plan) {
        host.pass.value = Pass(host.now - daysAgo * DAY, owned.toSet())
        compose.setContent { LauncherRoot(host, 0, christmas) }
        compose.waitForIdle()
    }
    private fun settings() { compose.onRoot().performTouchInput { longClick(Offset(width * .85f, height * .6f)) }; compose.waitForIdle() }
    private fun tap(text: String) { compose.onNodeWithText(text).performScrollTo().performClick(); compose.waitForIdle() }
    private fun shot(name: String) = compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    private fun seen(text: String, times: Int = 1) = compose.onAllNodesWithText(text).assertCountEquals(times)

    @Test fun duringTheFreeWeek() {
        host.update { it.copy(timed = setOf(entry("Spotify").pkg)) }
        start(daysAgo = 2)
        seen("Free days are over. Limits are off", 0)
        settings(); shot("plan-settings"); seen("5 days free")
        tap("Plan"); shot("plan-free"); seen("Free for 5 more days")
        for (plan in listOf("Monthly", "Yearly", "Lifetime")) tap(plan)
        assertEquals(listOf("shop", "buy Monthly", "buy Yearly", "buy Lifetime"), host.log)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle()
        assertEquals("shop closed", host.log.last())
    }

    @Test fun afterTheFreeWeekHomeSaysSoAndStillWorks() {
        host.access = false
        host.update { it.copy(timed = setOf(entry("Instagram").pkg)) }
        start(daysAgo = 9); shot("plan-home")
        compose.onNodeWithText("Files").performClick(); compose.waitForIdle()
        assertEquals("launch Files", host.log.last())
        compose.onNodeWithText("Free days are over. Limits are off").performClick(); compose.waitForIdle()
        shot("plan-over"); seen("Your 7 free days are over")
    }

    @Test fun homeStaysQuietWithoutLimits() {
        start(daysAgo = 9)
        seen("Free days are over. Limits are off", 0)
        settings(); seen("Your 7 free days are over")
    }

    /** Choosing a limit that cannot start leads to why. */
    @Test fun aNewLimitAfterTheFreeWeekLeadsToThePlans() {
        host.withYouTube()
        start(daysAgo = 9); settings(); tap("Distracting apps"); tap("Medium")
        seen("Your 7 free days are over")
        assertTrue(host.prefs.value.timed.isNotEmpty())
    }

    @Test fun aSubscriberIsNotOfferedASecondSubscription() {
        start(daysAgo = 40, Plan.Monthly); settings(); tap("Plan"); shot("plan-monthly")
        seen("You have the monthly plan"); seen("Yearly", 0); seen("Lifetime")
        tap("Change or cancel"); assertEquals("manage", host.log.last())
    }

    @Test fun lifetimeWithASubscriptionStillRunningSaysToCancelIt() {
        start(daysAgo = 40, Plan.Monthly, Plan.Lifetime); settings(); tap("Plan")
        seen("You have LessPhone for good"); seen("Change or cancel"); seen("Monthly", 0)
        compose.onNodeWithText("cancel it in Google Play", substring = true).assertExists()
    }

    @Test fun withoutGooglePlayItCanBeTriedAgain() {
        host.offers.value = Offers(state = Offers.State.Unreachable)
        start(daysAgo = 9); settings(); tap("Plan"); shot("plan-unreachable"); tap("Try again")
        assertEquals("check shop", host.log.last())
    }

    @Test fun theFirstPageSaysThatItIsFreeForAWeek() {
        host.update { Prefs() }
        start(daysAgo = 0); compose.onRoot().performTouchInput { }
        shot("plan-welcome"); seen("Free for 7 days")
    }

    @Test @Config(qualifiers = "de-rDE-w320dp-h568dp-xhdpi") fun german() = small("german", "Tarif")
    @Test @Config(qualifiers = "fr-rFR-w320dp-h568dp-xhdpi") fun french() = small("french", "Formule")
    @Test @Config(qualifiers = "es-rES-w320dp-h568dp-xhdpi") fun spanish() = small("spanish", "Plan")
    @Test @Config(qualifiers = "pt-rBR-w320dp-h568dp-xhdpi") fun portuguese() = small("portuguese", "Plano")
    private fun small(name: String, plan: String) {
        host.update { it.copy(timed = setOf(entry("Instagram").pkg)) }
        start(daysAgo = 9); shot("plan-$name-home"); settings(); tap(plan); shot("plan-$name")
    }
}
