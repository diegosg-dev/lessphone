package app.lessphone

import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.TouchInjectionScope
import app.lessphone.core.Hint
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import app.lessphone.core.Extensions
import app.lessphone.core.Level
import app.lessphone.core.Friction
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import app.lessphone.core.Act
import app.lessphone.core.Action
import app.lessphone.core.AppEntry
import app.lessphone.core.Prefs
import app.lessphone.core.SetupStep
import app.lessphone.core.recommended
import app.lessphone.core.Trigger
import app.lessphone.ui.GOOGLE_APP
import app.lessphone.ui.LauncherRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConfigUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val host = FakeHost(FakeHost.eight)
    private val search get() = compose.onNodeWithContentDescription("Search apps")

    private fun start() {
        compose.setContent { LauncherRoot(host, 0, christmas) }
        compose.waitForIdle()
    }

    private fun swipe(dx: Float, dy: Float) {
        compose.onRoot().performTouchInput {
            val c = Offset(width * .6f, height * .55f)
            swipe(c, c + Offset(dx * width, dy * height), 120)
        }
        compose.waitForIdle()
    }

    private fun settings() {
        compose.onRoot().performTouchInput { longClick(Offset(width * .85f, height * .6f)) }
        compose.waitForIdle()
    }

    private fun more() { compose.onNodeWithText("More settings").performScrollTo(); tap("More settings") }
    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    /** Several rows of a card offer the same words. */
    private fun tapFirst(text: String) { compose.onAllNodesWithText(text).onFirst().performClick(); compose.waitForIdle() }

    private fun set(trigger: Trigger, act: Act) = host.update { it.withAction(trigger, Action(act)) }

    @Test fun everyDirectionCanDoAnything() {
        set(Trigger.SwipeUp, Act.QuickSettings)
        set(Trigger.SwipeDown, Act.Apps)
        set(Trigger.SwipeLeft, Act.Camera)
        set(Trigger.SwipeRight, Act.Recents)
        start()
        swipe(0f, -.25f); swipe(-.4f, 0f); swipe(.35f, 0f)
        assertEquals(listOf("quick settings", "camera", "recents"), host.log)
        search.assertIsNotDisplayed()
        swipe(0f, .3f)
        search.assertIsDisplayed()
    }

    @Test fun swipingLeftBringsTheAppsInFromTheRightAndSwipingRightTakesThemBack() {
        start()
        compose.onRoot().performTouchInput {
            down(center); repeat(5) { moveBy(Offset(-width * .08f, 0f)) }
        }
        compose.waitForIdle()
        // Hidden from screen readers until it is open, so it is only in the unmerged tree.
        val left = compose.onNodeWithContentDescription("Search apps", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x
        val half = compose.onRoot().fetchSemanticsNode().size.width / 2f
        assertTrue("part way in, the list stands on the right: $left", left > half)
        compose.onRoot().performTouchInput { moveBy(Offset(-width * .08f, 0f)); up() }
        compose.waitForIdle()
        search.assertIsDisplayed()
        swipe(.4f, 0f)
        search.assertIsNotDisplayed()
    }

    @Test fun aListOpenedFromTheLeftClosesTheSameWayBack() {
        set(Trigger.SwipeRight, Act.Apps)
        start()
        swipe(.35f, 0f)
        search.assertIsDisplayed()
        swipe(-.4f, 0f)
        search.assertIsNotDisplayed()
    }

    @Test fun dockStillOpensListWithListGesturesDisabled() {
        set(Trigger.SwipeUp, Act.None)
        set(Trigger.SwipeRight, Act.None)
        set(Trigger.SwipeLeft, Act.None)
        start()
        swipe(0f, -.25f)
        search.assertIsNotDisplayed()
        val allApps = compose.onNodeWithContentDescription("All apps")
        val bounds = allApps.getBoundsInRoot()
        assertTrue("fallback All apps touch target should be at least 48dp, was ${bounds.bottom - bounds.top}", bounds.bottom - bounds.top >= 48.dp)
        allApps.performClick()
        compose.waitForIdle()
        search.assertIsDisplayed()
    }

    @Test fun holdShortcutToAssignAnApp() {
        start()
        compose.onNodeWithContentDescription("Phone").performTouchInput { longClick() }
        tap("Open an app")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Gmail"))
        tap("Gmail")
        compose.onAllNodesWithText("Gmail")[0].assertIsDisplayed().performClick()
        assertEquals(Action(Act.App, entry("Gmail").id), host.prefs.value.action(Trigger.LeftCorner))
        assertEquals(listOf("launch Gmail"), host.log)
    }

    @Test fun holdScreenTimeToChangeCentreShortcut() {
        start()
        compose.onNodeWithText("0 min").performTouchInput { longClick() }
        tap("All apps")
        assertEquals(Act.Apps, host.prefs.value.action(Trigger.BottomCenter).act)
        tap("All apps")
        search.assertIsDisplayed()
    }

    @Test fun swipeUpCanBeSetToAnApp() {
        start()
        settings()
        tap("Gestures"); tap("Swipe up"); tap("Open an app")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Gmail"))
        tap("Gmail")
        compose.onNodeWithText("Gmail").assertIsDisplayed()
        assertEquals(Action(Act.App, entry("Gmail").id), host.prefs.value.action(Trigger.SwipeUp))
        repeat(2) { compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle() }
        swipe(0f, -.25f)
        assertEquals(listOf("launch Gmail"), host.log)
    }

    @Test fun swipeRightDoesNothingUntilItIsGivenSomething() {
        start()
        swipe(.35f, 0f)
        search.assertIsNotDisplayed()
        assertTrue(host.log.isEmpty())
        settings(); tap("Gestures"); tap("Swipe right"); tap("Google Search")
        repeat(2) { compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle() }
        swipe(.35f, 0f)
        assertEquals(listOf("google"), host.log)
    }

    @Test fun browsersAreOfferedByNameForAnyGesture() {
        start()
        settings(); tap("Gestures"); tap("Swipe up"); tap("Chrome")
        assertEquals(Action(Act.App, entry("Chrome").id), host.prefs.value.action(Trigger.SwipeUp))
        repeat(2) { compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle() }
        swipe(0f, -.25f)
        assertEquals("ready to type in", listOf("search in Chrome"), host.log)
        // The Google app too, whether it was picked as an app or as Google Search.
        host.log.clear()
        host.entries += AppEntry(GOOGLE_APP, "Main", 0, "Google")
        host.update { it.withAction(Trigger.SwipeUp, Action(Act.App, host.entries.last().id)) }
        swipe(0f, -.25f)
        assertEquals(listOf("google"), host.log)
        host.update { it.withAction(Trigger.SwipeUp, Action(Act.App, entry("Chrome").id)) }
        host.searches = false
        swipe(0f, -.25f)
        assertEquals("a browser that cannot only opens", "launch Chrome", host.log.last())
    }

    @Test fun aBrowserThatPausesIsNotSearchedPastTheQuestion() {
        host.update { it.withAction(Trigger.SwipeUp, Action(Act.App, entry("Chrome").id)).copy(timed = setOf(entry("Chrome").pkg)) }
        start()
        swipe(0f, -.25f)
        assertTrue(host.log.none { it.startsWith("search in") || it.startsWith("launch") })
        compose.onNodeWithText("Not now").assertIsDisplayed()
    }

    @Test fun appsStandInTheMiddleOfTheSpaceBelowTheClock() {
        host.update { Prefs(favourites = FakeHost.ids("Gmail", "Slack")) }
        start()
        val space = compose.onNodeWithContentDescription("Battery", substring = true).getBoundsInRoot().bottom to
            compose.onNodeWithContentDescription("Phone").getBoundsInRoot().top
        val middle = (compose.onNodeWithText("Gmail").getBoundsInRoot().top + compose.onNodeWithText("Slack").getBoundsInRoot().bottom) / 2
        val off = middle - (space.first + space.second) / 2
        assertTrue("off by $off", off > (-24).dp && off < 24.dp)
    }

    /** Two different homes must give the very same picture halfway from one page to the next, and back. */
    @Test fun homeNeverShinesThroughBetweenPages() {
        var run by mutableIntStateOf(0)
        val other = christmas.copy(time = "12:59", battery = 5, monthDay = "1 May", weekday = "Monday")
        compose.setContent { key(run) { LauncherRoot(host, 0, if (run == 0) christmas else other) } }
        fun frames(): List<IntArray> {
            compose.waitForIdle()
            settings()
            compose.mainClock.autoAdvance = false
            val seen = listOf("Gestures" to true, "Back" to false).flatMap { (target, forward) ->
                if (forward) compose.onNodeWithText(target).performClick() else compose.onNodeWithContentDescription(target).performClick()
                val part = List(4) {
                    compose.mainClock.advanceTimeBy(32)
                    val image = compose.onRoot().captureToImage()
                    IntArray(image.width * image.height).also { image.readPixels(it) }
                }
                compose.mainClock.advanceTimeBy(2_000)
                part
            }
            compose.mainClock.autoAdvance = true
            return seen
        }
        val first = frames()
        run = 1
        val second = frames()
        first.zip(second).forEachIndexed { i, (a, b) -> assertTrue("home is visible in frame $i", a.contentEquals(b)) }
        assertTrue("pages did move", !first[0].contentEquals(first[3]))
    }

    private fun setup(step: SetupStep) = assertEquals(step, host.prefs.value.setupStep)
    private fun back() { compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle() }

    @Test fun theFirstStartGoesThroughEveryStepAndEndsAtHome() {
        host.withYouTube(); host.access = false; host.default = false
        host.update { Prefs() }
        start()
        compose.onNodeWithText("Welcome to LessPhone").assertIsDisplayed()
        tap("Set up LessPhone")
        compose.onNodeWithText("Step 1 of 6").assertIsDisplayed()
        tap("AliExpress"); tap("AliExpress")
        search.performTextInput("boo"); compose.waitForIdle(); tap("Booking"); tap("Continue")
        assertEquals(FakeHost.ids("Booking"), host.prefs.value.favourites)
        // The usual ones are ticked, and nothing holds before a level was chosen.
        compose.onNodeWithText("YouTube").assertIsSelected()
        tap("Continue")
        assertTrue(host.prefs.value.timed.isEmpty())
        compose.onNodeWithText("Medium").assertIsSelected()
        tap("Strict"); tap("Continue")
        assertEquals(setOf("com.google.android.youtube"), host.prefs.value.timed)
        assertEquals(Level.Strict, host.prefs.value.rules.level)
        tap("Open accessibility settings")
        assertEquals(listOf("access settings"), host.log)
        setup(SetupStep.Access)
        tap("Not now"); tap("Choose home screen")
        assertEquals("role", host.log.last())
        tap("Not now")
        compose.onNodeWithText("Try it").assertIsDisplayed()
        tap("Skip")
        compose.onNodeWithText("Limits aren’t working. Tap to fix").assertIsDisplayed()
        tap("Go to home screen")
        assertNull(host.prefs.value.setupStep)
        compose.onNodeWithText("3:40").assertIsDisplayed()
        // The closed list holds a second "Booking"; the first is on home.
        compose.onAllNodesWithText("Booking")[0].performClick()
        assertEquals("launch Booking", host.log.last())
    }

    @Test fun theLastStepChangesGesturesAndSettingsAndComesBack() {
        host.withYouTube(); host.access = false
        host.update { Prefs(setup = SetupStep.Finish.ordinal) }
        start()
        fun show(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        tap("Swipe left"); tap("Notifications")
        assertEquals(Action(Act.Notifications), host.prefs.value.action(Trigger.SwipeLeft))
        setup(SetupStep.Finish)
        show("Daily limits"); tap("Daily limits"); back()
        compose.onNodeWithText("You’re all set").assertExists()
        setup(SetupStep.Finish)
    }

    @Test fun theSwipesAreTriedOnceOnTheWayToTheLastStep() {
        host.update { Prefs(setup = SetupStep.DefaultHome.ordinal) }
        host.default = false
        start()
        tap("Not now")
        fun swipe(gesture: TouchInjectionScope.() -> Unit) { compose.onNodeWithText("Try it").performTouchInput(gesture); compose.waitForIdle() }
        fun whole(gesture: TouchInjectionScope.() -> Unit) { compose.onRoot().performTouchInput(gesture); compose.waitForIdle() }
        whole { swipeUp() }; whole { swipeLeft() }
        compose.onNodeWithText("Skip").assertIsDisplayed()
        whole { swipeDown() }
        assertTrue("nothing opens while trying", "notifications" !in host.log)
        tap("Continue")
        compose.onNodeWithText("You’re all set").assertIsDisplayed()
    }

    @Test fun hintsComeOneAtATimeAndGoOnceDone() {
        host.update { Prefs(setup = SetupStep.Finish.ordinal, favourites = FakeHost.ids("Booking")) }
        start()
        tap("Go to home screen")
        val app = "Hold an app to limit, rename or hide it"
        val empty = "Hold an empty spot to open Settings"
        compose.onNodeWithText(app).assertIsDisplayed()
        compose.onNodeWithText(empty).assertDoesNotExist()
        compose.onAllNodesWithText("Booking")[0].performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(setOf(Hint.HoldEmpty), host.prefs.value.hints)
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        tap(empty)
        assertEquals(emptySet<Hint>(), host.prefs.value.hints)
        compose.onNodeWithText(empty).assertDoesNotExist()
    }

    @Test fun hintsStillShowBeforeBecomingDefaultHomeWhenNoLimitIsBroken() {
        host.default = false
        host.update { Prefs(setup = SetupStep.Finish.ordinal, favourites = FakeHost.ids("Booking")) }
        start()
        tap("Go to home screen")
        compose.onNodeWithText("Make this your home screen").assertIsDisplayed()
        compose.onNodeWithText("Hold an app to limit, rename or hide it").assertIsDisplayed()
        tap("Hold an app to limit, rename or hide it")
        compose.onNodeWithText("Hold an empty spot to open Settings").assertIsDisplayed()
    }

    @Test fun setupAccessShowsRestrictedSettingsGuidanceAboveTheFold() {
        host.access = false
        host.update { Prefs(setup = SetupStep.Access.ordinal) }
        start()
        compose.onNodeWithText("App info").assertIsDisplayed()
        compose.onNodeWithText("Allow restricted settings", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Android 14+", substring = true).assertIsDisplayed()
        tap("App info")
        assertEquals(listOf("own info"), host.log)
    }

    // ---- Beside another home screen ----

    private val keep = "Keep my own home screen (preview)"
    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    @Test fun whoeverKeepsTheirHomeScreenIsOnlyAskedAboutLimitsAndLandsOnThem() {
        host.withYouTube(); host.access = false; host.default = false
        host.update { Prefs() }
        start()
        scrollTo(keep); tap(keep)
        compose.onNodeWithText("Step 1 of 4").assertIsDisplayed()
        setup(SetupStep.Distracting)
        back(); setup(SetupStep.Welcome)
        scrollTo(keep); tap(keep)
        tap("Continue"); tap("Continue")
        compose.onNodeWithText("no pause or limit works", substring = true).assertExists()
        tap("Not now")
        compose.onNodeWithText("Step 4 of 4").assertIsDisplayed()
        compose.onNodeWithText("On your home screen").assertDoesNotExist()
        compose.onNodeWithText("LessPhone is still your home screen").assertDoesNotExist()
        back(); setup(SetupStep.Access)
        tap("Not now"); tap("Done")
        assertNull(host.prefs.value.setupStep)
        assertTrue("never asked to be the home screen", "role" !in host.log)
        assertEquals(setOf("com.google.android.youtube"), host.prefs.value.timed)
        // The limits are the first page: no clock underneath, no way back, nothing about home.
        compose.onNodeWithText("Distracting apps").assertIsDisplayed()
        compose.onNodeWithText("3:40", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        compose.onNodeWithText("Apps on home").assertDoesNotExist()
        tap("Daily limits"); back()
        compose.onNodeWithText("Distracting apps").assertIsDisplayed()
        assertFalse("back leaves the app", compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
        more(); tap("Setup guide")
        setup(SetupStep.Distracting)
    }

    @Test fun besideAnotherHomeTheFirstPageShowsAndChangesWhatIsLimited() {
        host.withYouTube()
        host.default = false
        host.update { Prefs(keepHome = true, timed = setOf("com.google.android.youtube")).atSetup(null) }
        start()
        compose.onNodeWithText("Pauses before it opens").assertIsDisplayed()
        // Straight to its card, without looking for it in a list.
        tap("YouTube"); compose.onNodeWithText("Block for…").assertExists()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle()
        tap("Block all distracting apps")
        compose.onNodeWithText("Block for ", substring = true).performClick(); compose.waitForIdle()
        assertTrue("com.google.android.youtube" in host.prefs.value.blockedUntil)
        compose.onNodeWithText("Blocked until", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test fun besideAnotherHomeTheDailyLimitCanEndBeforeTheVisit() {
        host.default = false
        host.running = true
        host.update { Prefs(keepHome = true, timed = setOf("p.spotify"), budgets = mapOf("p.spotify" to 2)).atSetup(null) }
        start()
        compose.onNodeWithText("2 minutes left").assertIsDisplayed()
        compose.onNodeWithText("6 min left in this visit").assertDoesNotExist()
    }

    @Test fun besideAnotherHomeAShortBlockDoesNotHideAnAlwaysBlockedApp() {
        host.default = false
        host.update {
            Prefs(keepHome = true, budgets = mapOf("p.spotify" to 0),
                blockedUntil = mapOf("p.spotify" to host.now + 60_000L)).atSetup(null)
        }
        start()
        compose.onNodeWithText("You blocked this app").assertIsDisplayed()
    }

    @Test fun besideAnotherHomeAMissingPermissionIsSaidEvenWithNothingLimited() {
        host.default = false; host.access = false
        host.update { Prefs(keepHome = true).atSetup(null) }
        start()
        compose.onNodeWithText("Limits aren’t working. Tap to fix").assertIsDisplayed()
        compose.onNodeWithText("No apps or websites are limited yet", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Block all distracting apps").assertDoesNotExist()
        tap("Limit an app or website")
        compose.onNodeWithText("Daily limits").assertIsDisplayed()
    }

    @Test fun keepingTheHomeScreenCanBeSwitchedOnAndOffLater() {
        start(); settings(); more()
        flip(keep)
        assertTrue(host.prefs.value.keepHome)
        // Only Android can change the home screen. Until then LessPhone has to go on being one.
        assertEquals("home settings", host.log.last())
        compose.onNodeWithText("LessPhone is still your home screen").assertExists()
        back(); back()
        compose.onNodeWithText("3:40").assertIsDisplayed()
        host.default = false
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.waitForIdle()
        compose.onNodeWithText("3:40", useUnmergedTree = true).assertDoesNotExist()
        more(); flip(keep)
        assertFalse(host.prefs.value.keepHome)
        back()
        compose.onNodeWithText("3:40").assertIsDisplayed()
        compose.onNodeWithText("Make this your home screen").assertIsDisplayed()
    }

    @Test fun theFirstStartCanBeSkippedAndTakenAgainWithoutLosingAnything() {
        host.withYouTube()
        host.update { Prefs() }
        start()
        tap("Skip setup")
        assertTrue(host.prefs.value.rules.limited.isEmpty())
        compose.onNodeWithText("Choose your apps").assertIsDisplayed()
        val tuned = app.lessphone.core.Rules(timed = setOf("com.google.android.youtube"), friction = Friction(wait = 45))
        host.update { it.with(tuned).withFavourite(entry("Booking").id) }
        settings(); more(); tap("Setup guide")
        tap("Set up LessPhone"); tap("Continue"); tap("Continue")
        compose.onNodeWithText("45-second pause.", substring = true).assertIsSelected()
        tap("Continue")
        assertEquals(tuned, host.prefs.value.rules)
        // What is allowed already is only said.
        compose.onNodeWithText("This access is on.", substring = true).assertIsDisplayed()
        tap("Continue"); tap("Continue"); tap("Skip"); tap("Go to home screen")
        compose.onNodeWithText("3:40").assertIsDisplayed()
    }

    @Test fun theFirstStartTakesNumbersOfYourOwn() {
        host.withYouTube(); host.access = false
        host.update { Prefs(setup = SetupStep.Level.ordinal) }
        start()
        compose.onNodeWithText("Longest visit").assertDoesNotExist()
        tap("Custom")
        // Starts from Medium, and nothing holds before "Continue".
        compose.onNodeWithText("20 s").assertIsSelected()
        tap("10 s"); tap("15 min")
        fun show(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        compose.onAllNodesWithText("Custom")[1].performClick(); compose.waitForIdle()
        turnTo(25); tap("Set to 25 s")
        compose.onNodeWithText("25 s").assertIsSelected()
        show("Block the app"); flip("Block the app")
        assertTrue(host.prefs.value.timed.isEmpty())
        tap("Continue")
        val rules = host.prefs.value.rules
        assertEquals(setOf("com.google.android.youtube"), rules.timed)
        assertEquals(Friction(wait = 25, longest = 15, daily = 60, rest = 15), rules.friction)
        assertTrue(rules.block)
        setup(SetupStep.Access)
        // They are still there on the way back.
        back()
        compose.onNodeWithText("25-second pause.", substring = true).assertExists()
    }

    @Test fun withoutDistractingAppsOrLimitsTheFirstStartSkipsAccess() {
        host.update { Prefs(setup = SetupStep.Distracting.ordinal) }
        start()
        compose.onNodeWithText("Step 2 of 4").assertIsDisplayed()
        tap("Continue without apps")
        setup(SetupStep.DefaultHome)
        compose.onNodeWithText("Step 3 of 4").assertIsDisplayed()
        back(); setup(SetupStep.Distracting)
        tap("Continue without apps")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle()
        setup(SetupStep.Distracting)
        tap("AliExpress")
        compose.onNodeWithText("Step 2 of 6").assertIsDisplayed()
        tap("Continue")
        compose.onNodeWithText("Step 3 of 6").assertIsDisplayed()
        tap("No limits for now")
        compose.onNodeWithText("Step 3 of 5").assertIsDisplayed()
        tap("Continue")
        assertTrue(host.prefs.value.timed.isEmpty())
        assertEquals("kept for later", setOf(entry("AliExpress").pkg), host.prefs.value.picked)
        setup(SetupStep.DefaultHome)
        compose.onNodeWithText("Step 4 of 5").assertIsDisplayed()
        back(); setup(SetupStep.Level)
    }

    @Test fun keepingHomeAndOptingOutOfLimitsSkipsAccessToFinish() {
        host.update { Prefs(keepHome = true, setup = SetupStep.Distracting.ordinal) }
        start()
        compose.onNodeWithText("Step 1 of 2").assertIsDisplayed()
        tap("Continue without apps")
        setup(SetupStep.Finish)
        compose.onNodeWithText("Step 2 of 2").assertIsDisplayed()
        back(); setup(SetupStep.Distracting)
        tap("AliExpress"); tap("Continue"); tap("No limits for now")
        compose.onNodeWithText("Step 2 of 3").assertIsDisplayed()
        tap("Continue")
        setup(SetupStep.Finish)
        compose.onNodeWithText("Step 3 of 3").assertIsDisplayed()
        back(); setup(SetupStep.Level)
    }

    @Test fun theFirstHomeOffersGoodAppsFoldersAndASearch() {
        host.entries += listOf(AppEntry("com.whatsapp", "Main", 0, "Chat"), AppEntry("org.telegram.messenger", "Main", 0, "Second chat"), AppEntry("com.google.android.apps.maps", "Main", 0, "Way"))
        host.update { Prefs(setup = SetupStep.HomeApps.ordinal) }
        start()
        compose.onNodeWithText("Recommended").assertIsDisplayed()
        compose.onNodeWithText("Way").assertIsDisplayed()
        tap("Chat")
        compose.onNodeWithText("1 of 10").assertIsDisplayed()
        // One of a kind is enough to begin with.
        val recommended = host.catalog.value.recommended.map { it.name }
        assertEquals(listOf("Chat", "Way"), recommended)

        search.performTextInput("zoo"); compose.waitForIdle()
        compose.onNodeWithText("Recommended").assertDoesNotExist()
        tap("Zoom")
        compose.onNodeWithText("2 of 10").assertIsDisplayed()
        search.performTextInput("qqq"); compose.waitForIdle()
        compose.onNodeWithText("No app with that name.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Clear").performClick(); compose.waitForIdle()

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("New folder")); tap("New folder")
        compose.onNode(hasSetTextAction() and hasContentDescription("New folder")).performTextInput("Travel")
        tap("Save")
        search.performTextInput("uber"); compose.waitForIdle(); tap("Uber"); tap("Done")
        setup(SetupStep.HomeApps)
        assertEquals(FakeHost.ids("Uber"), host.prefs.value.folders.single().apps)
        compose.onNodeWithText("3 of 10").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Travel")); tap("Travel")
        tap("Remove folder")
        setup(SetupStep.HomeApps)
        assertTrue(host.prefs.value.folders.isEmpty())
    }

    @Test fun homeCannotBeReachedUnderTheFirstStart() {
        host.update { Prefs() }
        start()
        swipe(0f, -.25f); swipe(-.4f, 0f)
        search.assertIsNotDisplayed()
        compose.onNodeWithText("Set up LessPhone").assertIsDisplayed()
    }

    @Test fun allDistractingAppsAreBlockedAtOnce() {
        host.withYouTube()
        val both = setOf("com.google.android.youtube", app.lessphone.core.Site.key("x.com"))
        // Also while nothing pauses: the switches say which ones.
        host.update { it.copy(picked = both) }
        start(); settings(); tap("Distracting apps")
        compose.onNodeWithText("Block all for…").performScrollTo()
        tap("Block all for…"); tap("4 h"); tap("Block for 4 h")
        assertEquals(both.associateWith { host.now + 4 * 3_600_000L }, host.prefs.value.blockedUntil)
        assertTrue(host.prefs.value.timed.isEmpty())
        tap("Block all for…")
        compose.onNodeWithText("All distracting apps are blocked").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(31_000)
        tap("Unblock")
        assertTrue(host.prefs.value.blockedUntil.isEmpty())
    }

    @Test fun aFolderOpensBelowItsNameAndClosesAgain() {
        val folder = app.lessphone.core.Folder("fun", "Fun", FakeHost.ids("Reddit", "Instagram"))
        host.update { it.withFolder(folder).reordered(listOf(folder.id) + FakeHost.eight.favourites) }
        start()
        // The closed list holds every app too; what is on home can be told apart by its place.
        fun top(name: String) = compose.onAllNodesWithText(name)[0].fetchSemanticsNode().boundsInRoot.top
        val inside = { compose.onAllNodes(hasText("Reddit") and hasClickAction()).fetchSemanticsNodes().size }
        val calendar = top("Calendar")
        val closed = inside()
        tap("Fun")
        assertEquals("its apps are there", closed + 1, inside())
        assertTrue("what follows makes room", top("Calendar") > calendar)
        tap("Fun")
        assertEquals("tapping it again closes it", closed, inside())
        assertEquals(calendar, top("Calendar"), 1f)
        tap("Fun")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals("so does going back", closed, inside())
        assertTrue(host.log.isEmpty())
    }

    @Test fun aFolderIsMadeFilledOpenedAndRemoved() {
        start()
        settings()
        tap("Apps on home"); tap("New folder")
        compose.onNode(hasSetTextAction() and hasContentDescription("New folder")).performTextInput("Travel")
        tap("Save")
        // Straight on to what goes in it. An app that was on home moves inside.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Uber"))
        tap("Uber")
        val folder = host.prefs.value.folders.single()
        assertEquals("Travel", folder.name)
        assertEquals(FakeHost.ids("Uber"), folder.apps)
        assertEquals(FakeHost.eight.favourites - folder.apps + folder.id, host.prefs.value.favourites)

        repeat(3) { compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle() }
        tap("Travel")
        compose.onNode(hasText("Uber") and hasClickAction()).performClick()
        assertEquals(listOf("launch Uber"), host.log)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText("Travel").performTouchInput { longClick() }
        compose.waitForIdle()
        tap("Remove folder")
        assertTrue(host.prefs.value.folders.isEmpty())
        assertEquals(7, host.prefs.value.favourites.size)
    }

    @Test fun settingsStartWithTheUsersTimeThenHome() {
        start()
        settings()
        val order = listOf("Screen time", "Distracting apps", "Daily limits", "Blocked hours", "Grouped notifications", "Apps on home", "Gestures")
            .map { compose.onNodeWithText(it).assertExists().getBoundsInRoot().top }
        assertEquals(order.sorted(), order)
        compose.onNodeWithText("Apps on home").assertIsDisplayed()
        compose.onNodeWithText("Gestures").assertIsDisplayed()
        compose.onNodeWithText("Distracting apps").assertExists()
        more()
        compose.onNodeWithText("Permissions").assertIsDisplayed()
        compose.onNodeWithText("Modes").assertDoesNotExist()
    }

    private fun openSetting(name: String) {
        start(); settings()
        compose.onNodeWithText(name).performScrollTo(); tap(name)
    }

    @Test fun closedHoursAreAddedAndKeepAnAppShut() {
        openSetting("Blocked hours")
        tap("Add blocked hours")
        compose.onNodeWithText("Nothing is blocked yet", substring = true).assertIsDisplayed()
        tap("Blocked apps"); tap("AliExpress")
        compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle()
        compose.onNodeWithContentDescription("Sunday").performClick(); compose.waitForIdle()
        compose.onNodeWithText("these won’t open: AliExpress", substring = true).assertIsDisplayed()
        val hours = host.prefs.value.hours.single()
        assertEquals(setOf(entry("AliExpress").pkg), hours.apps)
        assertEquals((1..6).toSet(), hours.days)
        tap("Starts at")
        compose.onNodeWithContentDescription("Hour earlier").performClick(); compose.waitForIdle()
        assertEquals(21 * 60, host.prefs.value.hours.single().start)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        tap("Remove")
        assertTrue(host.prefs.value.hours.isEmpty())
    }

    private fun row(name: String) = compose.onNode((hasText(name) or hasContentDescription(name)) and androidx.compose.ui.test.isToggleable())

    private fun flip(name: String) { row(name).performScrollTo().performClick(); compose.waitForIdle() }

    @Test fun oneTapOnALevelSlowsDownTheUsualApps() {
        host.withYouTube()
        openSetting("Distracting apps")
        assertTrue("nothing by itself", host.prefs.value.rules.limited.isEmpty())
        row("YouTube").assertIsOn()
        compose.onNodeWithText("WhatsApp").assertDoesNotExist()
        tap("Medium")
        assertEquals(setOf("com.google.android.youtube"), host.prefs.value.timed)
        assertEquals(Level.Medium, host.prefs.value.rules.level)
        compose.onNodeWithText("Add another app").performScrollTo(); tap("Add another app")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reddit")); tap("Reddit")
        compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle()
        row("Reddit").assertIsOn()
        flip("YouTube")
        assertEquals(setOf(entry("Reddit").pkg), host.prefs.value.timed)
        // Off and on again brings back the same apps, with another level just as well.
        flip("Pause distracting apps")
        assertTrue(host.prefs.value.timed.isEmpty())
        row("Reddit").assertIsOn(); row("YouTube").assertIsOff()
        pick("Strict")
        assertEquals(setOf(entry("Reddit").pkg), host.prefs.value.timed)
        assertTrue(host.prefs.value.block)
        flip("Reddit")
        row("Pause distracting apps").assertIsOff(); row("Reddit").assertIsOff()
    }

    /** Turns the dial to one of its steps, counted from one. */
    private fun turnTo(step: Int) {
        compose.onNodeWithContentDescription("How long?").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(step.toFloat()) }
        compose.waitForIdle()
    }

    @Test fun aFewTimesAreOfferedAndAnyOtherIsCustom() {
        val reddit = entry("Reddit").pkg
        openSetting("Daily limits")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reddit")); tap("Reddit")
        tapFirst("Custom"); turnTo(5)
        tap("Set to 25 min")
        assertEquals(25, host.prefs.value.budgets[reddit])
        // Back on the card, which shows it. Tapping it goes on from there.
        compose.onNodeWithText("25 min").assertIsSelected().performClick(); compose.waitForIdle()
        turnTo(13)
        compose.onNodeWithText("1:15").assertIsDisplayed()
        tap("Set to 75 min")
        assertEquals(75, host.prefs.value.budgets[reddit])
        tap("Pause before opening")
        // The wait, the weekend and the visits. The daily limit shows its own time instead.
        compose.onAllNodesWithText("Custom").assertCountEquals(3); tapFirst("Custom"); turnTo(45); tap("Set to 45 s")
        assertEquals(45, host.prefs.value.rules.waitOf(reddit))
        tapFirst("No limit")
        assertNull(host.prefs.value.rules.budget(reddit))
    }

    private fun pick(name: String) { compose.onNodeWithText(name).performScrollTo(); tap(name) }

    @Test fun everyNumberCanBeTunedAndLevelsComeBack() {
        host.withYouTube()
        openSetting("Distracting apps")
        tap("Light"); pick("Custom")
        compose.onNodeWithText("30 s").performClick()
        assertEquals(30, host.prefs.value.friction.wait)
        assertNull(host.prefs.value.rules.level)
        flip("Block the app")
        assertTrue(host.prefs.value.block)
        compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Custom").assertIsSelected()
        compose.onNodeWithText("30-second pause.\nBlocked for 15 min when your time runs out.").assertIsDisplayed()
        tap("Light")
        compose.onNodeWithText("Custom").assertIsNotSelected()
        assertEquals(Friction(), host.prefs.value.friction)
        assertFalse(host.prefs.value.block)
    }

    @Test fun anAppCanHaveItsOwnWaitAndSkipTheSharedTime() {
        val reddit = entry("Reddit").pkg
        host.update { it.copy(timed = setOf(reddit)).with(it.copy(timed = setOf(reddit)).rules.at(Level.Medium)) }
        openSetting("Daily limits")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reddit")); tap("Reddit")
        tap("60 s"); tapFirst("No limit")
        assertEquals(60, host.prefs.value.rules.waitOf(reddit))
        assertNull(host.prefs.value.rules.budget(reddit))
        compose.onAllNodesWithText("Default").onFirst().performClick(); compose.waitForIdle()
        assertEquals(20, host.prefs.value.rules.waitOf(reddit))
    }

    @Test fun moreLimitsHoldForAllDistractingApps() {
        host.withYouTube()
        openSetting("Distracting apps")
        compose.onNodeWithText("More limits").assertDoesNotExist()
        tap("Medium"); pick("More limits")
        tap("2 h")
        tap("5")
        compose.onNodeWithText("Longer pause with each visit").performScrollTo().performClick(); compose.waitForIdle()
        compose.onAllNodesWithText("1 h").let { it[it.fetchSemanticsNodes().lastIndex - 1] }.performScrollTo().performClick(); compose.waitForIdle()
        val rules = host.prefs.value.rules
        assertEquals(listOf(120, 5, 60), listOf(rules.together, rules.opensEach, rules.weekend.daily))
        assertTrue(rules.growing)
        assertEquals("on top of the level", Level.Medium, rules.level)
    }

    @Test fun oneAppCanHaveItsOwnWeekendAndVisits() {
        val reddit = entry("Reddit").pkg
        openSetting("Daily limits")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reddit")); tap("Reddit")
        compose.onAllNodesWithText("1 h")[1].performClick(); compose.waitForIdle()
        tap("10")
        val rules = host.prefs.value.rules
        assertEquals(mapOf(reddit to 60), rules.weekend.budgets)
        assertEquals(10, rules.mostOpens(reddit))
        assertNull(rules.budget(reddit))
    }

    @Test fun theDayCanStartInTheMorning() {
        openSetting("Daily limits")
        compose.onNodeWithText("A new day starts at").assertExists()
        compose.onNodeWithText("4:00", substring = true).performClick(); compose.waitForIdle()
        assertEquals(240, host.prefs.value.dayStart)
    }

    @Test fun appsAddedWhileItIsOffJoinTheOthers() {
        host.withYouTube()
        openSetting("Distracting apps")
        pick("Add another app")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reddit")); tap("Reddit")
        assertTrue(host.prefs.value.timed.isEmpty())
        compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle()
        pick("Light")
        assertEquals(setOf("com.google.android.youtube", entry("Reddit").pkg), host.prefs.value.timed)
    }

    @Test fun withoutAnyOfTheUsualAppsALevelAsksForSome() {
        openSetting("Distracting apps")
        tap("Light")
        compose.onNodeWithText("Add another app").assertIsDisplayed()
        tap("AliExpress")
        assertTrue(host.prefs.value.timed.isEmpty())
        back()
        assertEquals("on, as was asked", setOf(entry("AliExpress").pkg), host.prefs.value.timed)
        row("Pause distracting apps").assertIsOn()
    }

    @Test fun groupingSaysSoWhenNoAppIsGroupedYet() {
        host.update { it.copy(quiet = it.quiet.copy(on = true)) }
        openSetting("Grouped notifications")
        val hint = compose.onNodeWithText("No app is grouped yet", substring = true)
        hint.assertIsDisplayed()
        compose.onNodeWithText("At set times").performScrollTo(); tap("At set times")
        hint.assertDoesNotExist()
    }

    @Test fun dailyLimitsCountThoseOfALevelToo() {
        val reddit = entry("Reddit").pkg
        host.update { it.copy(timed = setOf(reddit)).with(it.copy(timed = setOf(reddit)).rules.at(Level.Medium)) }
        start(); settings()
        compose.onNodeWithText("1 app").assertIsDisplayed()
    }

    @Test fun settingsFadeInAtFullSize() {
        start()
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { longClick(Offset(width * .85f, height * .6f)) }
        compose.mainClock.advanceTimeUntil { compose.onAllNodesWithText("Settings").fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeByFrame()
        // Already where it will stay, not growing out of a corner.
        val last = compose.onNodeWithText("Gestures").fetchSemanticsNode()
        assertTrue("cut off while opening: ${last.boundsInRoot}", last.boundsInRoot.height >= last.size.height)
        compose.mainClock.autoAdvance = true
    }

    @Test fun anIdeaForClosedHoursComesWithTheSlowedApps() {
        host.withYouTube()
        openSetting("Blocked hours")
        tap("At night")
        val hours = host.prefs.value.hours.single()
        assertEquals(setOf("com.google.android.youtube"), hours.apps)
        assertEquals(22 * 60 to 7 * 60, hours.start to hours.end)
        compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle()
        compose.onAllNodesWithText("At night").assertCountEquals(1)
    }

    @Test fun theWeekIsOnHomeOnSundaysAndInTodayAlways() {
        host.history = twoWeeks()
        start()
        val line = compose.onNodeWithText("less than the week before", substring = true)
        line.assertDoesNotExist()
        settings()
        tap("Screen time")
        line.assertIsDisplayed().performClick(); compose.waitForIdle()
        compose.onNodeWithText("14 times").assertIsDisplayed()
        compose.onNodeWithText("Instagram").assertExists()
    }

    @Test fun onSundayTheWeekStandsUnderTheClock() {
        host.history = twoWeeks(); host.sunday = true
        start()
        val line = compose.onNodeWithText("less than the week before", substring = true)
        val bounds = line.getBoundsInRoot()
        assertTrue(bounds.top >= compose.onNodeWithContentDescription("Battery", substring = true).getBoundsInRoot().top)
        assertTrue(bounds.bottom <= compose.onNodeWithText("Calendar").getBoundsInRoot().top)
        line.performClick(); compose.waitForIdle()
        compose.onNodeWithText("Changed most").assertExists()
    }

    @Test fun stayingClosedIsOneSwitchForAll() {
        host.withYouTube(); openSetting("Distracting apps"); pick("Custom")
        assertEquals("on like any level", setOf("com.google.android.youtube"), host.prefs.value.timed)
        flip("Block the app")
        assertTrue(host.prefs.value.block)
        compose.onNodeWithText("Picture-in-picture").performScrollTo(); tap("Picture-in-picture")
        assertEquals("pip", host.log.last())
    }

    @Test fun whatFloatingVideosNeedIsSaidWhereAppsAreSlowed() {
        host.withYouTube(); host.quiet = false; openSetting("Distracting apps")
        compose.onNodeWithText("Stop videos when time is up").assertDoesNotExist()
        pick("Light")
        pick("Stop videos when time is up")
        compose.onNodeWithText("Open notification settings").assertExists()
    }

    private fun hold(text: String) { compose.onNodeWithText(text).performTouchInput { longClick() }; compose.waitForIdle() }

    @Test fun anAppIsBlockedForAWhileAndOpenedAgainOnlyAfterAWait() {
        start(); hold("Spotify")
        tap("Block for…"); tap("4 h"); tap("Block for 4 h")
        val pkg = entry("Spotify").pkg
        assertEquals(mapOf(pkg to host.now + 4 * 3_600_000L), host.prefs.value.blockedUntil)
        hold("Spotify")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Block for…").performClick()
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Spotify is blocked").assertIsDisplayed()
        compose.onNodeWithText("Unblock").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(27_000)
        compose.mainClock.autoAdvance = true
        tap("Unblock")
        assertTrue(host.prefs.value.blockedUntil.isEmpty())
    }

    @Test fun cardsStandInTheMiddleOfTheScreen() {
        start()
        val screen = compose.onRoot().getBoundsInRoot()
        fun assertCentered(first: String, last: String) {
            compose.waitForIdle()
            val above = compose.onAllNodesWithText(first).onLast().getBoundsInRoot().top - screen.top
            val below = screen.bottom - compose.onNodeWithText(last).getBoundsInRoot().bottom
            assertTrue("$first: $above above, $below below", (above - below).value in -40f..40f)
        }
        compose.onNodeWithText("Spotify").performTouchInput { longClick() }
        assertCentered("Spotify", "Uninstall")
        compose.onNodeWithText("Block for…").performClick()
        assertCentered("Block Spotify", "Block for 1 h")
    }

    @Test fun aFolderIsBlockedAtOnceButNeverThePhoneItself() {
        val folder = app.lessphone.core.Folder("fun", "Fun", FakeHost.ids("Reddit", "Instagram", "Contacts"))
        host.update { it.withFolder(folder) }
        start(); hold("Fun")
        tap("Block for…"); tap("Custom"); turnTo(30); tap("Block for 7 days")
        assertEquals(setOf(entry("Reddit").pkg, entry("Instagram").pkg), host.prefs.value.blockedUntil.keys)
        settings(); tap("Blocked hours")
        compose.onNodeWithText("Blocked now").assertIsDisplayed()
        tap("Reddit")
        compose.onNodeWithText("Reddit is blocked").assertIsDisplayed()
    }

    @Test fun blockedHoursCanHaveAName() {
        host.update { it.copy(hours = listOf(app.lessphone.core.Hours("h", apps = setOf("a")))) }
        start(); settings(); tap("Blocked hours")
        tap("10:00 PM – 7:00 AM"); tap("Name")
        compose.onNode(hasSetTextAction()).performTextInput("No screen evening")
        tap("Save")
        assertEquals("No screen evening", host.prefs.value.hours.single().name)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("No screen evening").assertIsDisplayed()
        compose.onNodeWithText("10:00 PM – 7:00 AM · Every day · 1 app").assertIsDisplayed()
        tap("In the morning")
        assertEquals("a suggestion brings its name", "In the morning", host.prefs.value.hours.last().name)
    }

    @Test fun aWebsiteIsLimitedLikeAnApp() {
        host.sites = false
        host.withYouTube()
        start(); settings(); tap("Distracting apps")
        tap("Light")
        compose.onNodeWithText("Add a website").performScrollTo(); tap("Add a website"); tap("x.com")
        assertTrue("web:x.com" in host.prefs.value.timed)
        compose.onNodeWithText("Websites in browser tabs").assertIsDisplayed()
        compose.onNodeWithText("Not now").performScrollTo(); tap("Not now")
        compose.onNodeWithText("Block for…").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle()
        row("x.com").performScrollTo().assertIsOn()
        compose.onNodeWithText("Websites in browser tabs can’t be detected. Tap to fix").performScrollTo().assertIsDisplayed()
        host.sites = true
        compose.onNodeWithContentDescription("Back").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Daily limits").performScrollTo(); tap("Daily limits")
        tap("Add a website"); tap("Another website")
        compose.onNode(hasSetTextAction() and hasContentDescription("Add a website")).performTextInput("two words")
        tap("Add")
        compose.onNodeWithText("Enter a website address", substring = true).assertIsDisplayed()
        assertEquals("it stays there to be corrected", 1, host.prefs.value.rules.limited.count { it.startsWith("web:") })
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.onNodeWithText("Enter a website address", substring = true).assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasContentDescription("Add a website")).performTextInput("news.example.org/today")
        tap("Add")
        compose.onNodeWithText("news.example.org").assertIsDisplayed()
        tap("30 min")
        assertEquals(30, host.prefs.value.budgets["web:news.example.org"])
    }

    @Test fun aWebsitePausesEvenWhenNothingElseDoesAndIsBlockedFromItsName() {
        host.sites = true
        host.withYouTube()
        start(); settings(); tap("Distracting apps")
        compose.onNodeWithText("Add a website").performScrollTo(); tap("Add a website"); tap("x.com")
        assertEquals("only what was asked for", setOf("web:x.com"), host.prefs.value.timed)
        tap("30 s")
        assertEquals(30, host.prefs.value.rules.ownWait["web:x.com"])
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle()
        row("YouTube").performScrollTo().assertIsOff()
        row("x.com").performScrollTo().assertIsOn()
        compose.onAllNodesWithText("x.com").onLast().performClick(); compose.waitForIdle()
        tap("Block for…"); tap("Block for 1 h")
        assertEquals(host.now + 3_600_000L, host.prefs.value.blockedUntil["web:x.com"])
        compose.onNodeWithText("Blocked until", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun blockedHoursTakeWebsitesToo() {
        host.update { it.copy(hours = listOf(app.lessphone.core.Hours("h"))) }
        start(); settings(); tap("Blocked hours"); tap("10:00 PM – 7:00 AM"); tap("Blocked apps")
        tap("Add a website"); tap("reddit.com")
        assertEquals(setOf("web:reddit.com"), host.prefs.value.hours.single().apps)
        compose.onNodeWithText("reddit.com").assertIsDisplayed()
    }

    @Test fun closingAutomaticallyAndTheLineAreInCustom() {
        host.withYouTube(); start(); settings(); tap("Distracting apps")
        pick("Custom")
        compose.onNodeWithText("Close the app automatically").performScrollTo(); tap("Close the app automatically")
        assertTrue(host.prefs.value.autoClose)
        compose.onNodeWithText("Show time left").performScrollTo(); tap("Show time left")
        assertFalse(host.prefs.value.timeLine)
    }

    @Test fun shortVideosAskForTheirOwnAccessOnlyWhenLimited() {
        host.shorts = false
        host.withYouTube()
        openSetting("Daily limits")
        compose.onNodeWithText("LessPhone can treat", substring = true).assertDoesNotExist()
        tap("YouTube Shorts"); tap("Blocked")
        assertEquals(mapOf("com.google.android.youtube#short" to 0), host.prefs.value.budgets)
        compose.onNodeWithText("LessPhone can treat", substring = true).assertIsDisplayed()
    }

    @Test fun removingOrLooseningActiveBlockedHoursRequiresAWait() {
        val reddit = entry("Reddit").pkg
        val night = app.lessphone.core.Hours("n", start = 22 * 60, end = 7 * 60, apps = setOf(reddit), name = "At night")
        host.update { it.copy(hours = listOf(night)) }
        host.at = java.time.LocalDateTime.parse("2026-12-25T23:00")
        openSetting("Blocked hours")
        tap("At night")

        // Removing while active shows the 30-second wait card; keeping leaves the schedule intact.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Remove").performClick()
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Active right now").assertIsDisplayed()
        compose.onNodeWithText("Change limit").assertDoesNotExist()
        compose.onNodeWithText("Keep current limit").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.mainClock.autoAdvance = true
        assertEquals(listOf(night), host.prefs.value.hours)

        // Waiting 30 seconds allows removing it.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Remove").performClick()
        compose.mainClock.advanceTimeBy(31_000)
        compose.mainClock.autoAdvance = true
        tap("Change limit")
        assertTrue(host.prefs.value.hours.isEmpty())
    }

    @Test fun inactiveBlockedHoursAndSlowToLoosenSkipTheShortWait() {
        val reddit = entry("Reddit").pkg
        val night = app.lessphone.core.Hours("n", start = 22 * 60, end = 7 * 60, apps = setOf(reddit), name = "At night")
        host.update { it.copy(hours = listOf(night), slowToLoosen = true) }
        host.at = java.time.LocalDateTime.parse("2026-12-25T23:00")
        openSetting("Blocked hours")
        tap("At night")
        // With "Wait a day to loosen" on, the 24-hour wait handles it without the 30-second card.
        tap("Remove")
        compose.onNodeWithText("Active right now").assertDoesNotExist()
        assertTrue(host.prefs.value.chosen.hours.isEmpty())
        assertEquals(listOf(night), host.prefs.value.rules.hours)
    }

    @Test fun raisingAReachedDailyLimitRequiresAWait() {
        val reddit = entry("Reddit").pkg
        host.update { it.copy(budgets = mapOf(reddit to 30)) }
        host.use = app.lessphone.core.AppDay(opens = 2, ms = 30 * 60_000L)
        openSetting("Daily limits")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reddit")); tap("Reddit")
        compose.mainClock.autoAdvance = false
        compose.onAllNodesWithText("No limit").onFirst().performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Active right now").assertIsDisplayed()
        compose.onNodeWithText("Change limit").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(27_000)
        compose.mainClock.autoAdvance = true
        tap("Change limit")
        assertNull(host.prefs.value.rules.budget(reddit))
    }

    @Test fun restoringOverAnActiveBlockRequiresWaitingAndCanBeCancelled() {
        var applied = false
        host.restore = app.lessphone.data.BackupRestore(needsWait = true) { applied = true }
        start(); settings(); more()
        compose.onNodeWithText("Backup").performScrollTo()
        tap("Backup")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Restore from a file").performClick()
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Replace current setup?").assertIsDisplayed()
        compose.onNodeWithText("overwrites your current apps, folders, gestures and limits", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Replace setup").assertDoesNotExist()
        compose.onNodeWithText("Keep current setup").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        assertFalse(applied)
        compose.onNodeWithText("Restore from a file").performClick()
        compose.mainClock.advanceTimeBy(31_000)
        compose.mainClock.autoAdvance = true
        assertFalse(applied)
        tap("Replace setup")
        assertTrue(applied)
        compose.onNodeWithText("Restored.").assertIsDisplayed()
    }

    @Test fun restoringWithoutAnActiveBlockAsksForConfirmation() {
        var applied = false
        host.restore = app.lessphone.data.BackupRestore(needsWait = false) { applied = true }
        start(); settings(); more()
        compose.onNodeWithText("Backup").performScrollTo()
        tap("Backup")
        tap("Restore from a file")
        compose.onNodeWithText("Replace current setup?").assertIsDisplayed()
        assertFalse(applied)
        tap("Keep current setup")
        assertFalse(applied)
        compose.onNodeWithText("Restored.").assertDoesNotExist()
        tap("Restore from a file")
        tap("Replace setup")
        assertTrue(applied)
        compose.onNodeWithText("Restored.").assertIsDisplayed()
    }

    @Test fun aboutPageShowsBetaInfoPrivacyAndSupportLinks() {
        start(); settings(); more()
        compose.onNodeWithText("About").performScrollTo()
        tap("About")
        compose.onNodeWithText("LessPhone ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})").assertIsDisplayed()
        compose.onNodeWithText("PolyForm Strict", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Privacy policy").performScrollTo(); tap("Privacy policy")
        compose.onNodeWithText("Support").performScrollTo(); tap("Support")
        assertEquals(listOf("privacy", "support"), host.log)
    }

    @Test fun reportPageSupportsShareAndClipboardCopyWithDisplayedSnapshot() {
        host.reportText = "Displayed snapshot v1"
        start(); settings(); more()
        compose.onNodeWithText("Report a problem").performScrollTo()
        tap("Report a problem")
        compose.onNodeWithText("Displayed snapshot v1").assertIsDisplayed()
        // Mutating host.report() after opening must not alter what Share or Copy sends.
        host.reportText = "Changed report v2"
        tap("Share report")
        tap("Copy report")
        compose.onNodeWithText("Copied to clipboard").assertIsDisplayed()
        assertEquals(listOf("share:Displayed snapshot v1", "copy:Displayed snapshot v1"), host.log)
    }

    @Test fun reportPageDoesNotShowCopiedWhenClipboardCopyFails() {
        host.reportText = "Displayed snapshot v1"
        host.copySucceeds = false
        start(); settings(); more()
        compose.onNodeWithText("Report a problem").performScrollTo()
        tap("Report a problem")
        tap("Copy report")
        compose.onNodeWithText("Copied to clipboard").assertDoesNotExist()
        compose.onNodeWithText("Copy report").assertIsDisplayed()
        compose.onNodeWithText("Couldn’t copy to clipboard", substring = true).assertIsDisplayed()
        assertEquals(listOf("copy:Displayed snapshot v1"), host.log)
    }

    @Test fun adaptiveAndExtraTimeCanBeTunedWithoutChangingTheLevel() {
        host.withYouTube()
        openSetting("Distracting apps")
        tap("Medium"); pick("More limits")
        flip("Adaptive pauses")
        compose.onNodeWithText("Longer pause with each visit").assertDoesNotExist()
        pick("0")
        compose.onNodeWithText("Time per extension").assertDoesNotExist()
        pick("1"); pick("3 min")
        assertTrue(host.prefs.value.adaptive)
        assertEquals(Extensions(3, 1), host.prefs.value.extensions)
        assertEquals(Level.Medium, host.prefs.value.rules.level)
        compose.onAllNodesWithText("Custom")[2].performScrollTo().performClick()
        turnTo(4); tap("Set to 4")
        assertEquals(Extensions(3, 4), host.prefs.value.extensions)
    }

    @Test fun customBreakDialExtendsToFourHours() {
        host.withYouTube()
        openSetting("Distracting apps")
        tap("Strict"); pick("Custom")
        compose.onAllNodesWithText("Custom").onLast().performScrollTo().performClick()
        turnTo(72); tap("Set to 4 h")
        assertEquals(240, host.prefs.value.friction.rest)
        assertEquals(15, host.prefs.value.friction.longest)
    }

    @Test fun newFolderDisablesSaveWhileNameIsBlank() {
        start(); settings(); tap("Apps on home")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("New folder"))
        tap("New folder")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNode(hasSetTextAction() and hasContentDescription("New folder")).performTextInput("   ")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Clear").performClick(); compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasContentDescription("New folder")).performTextInput("Work")
        compose.onNodeWithText("Save").assertIsEnabled().performClick(); compose.waitForIdle()
        assertEquals("Work", host.prefs.value.folders.single().name)
    }

    @Test fun unsupportedDefaultBrowserShowsNonBlockingWarningForWebsites() {
        host.defaultBrowser = "org.mozilla.firefox"
        openSetting("Daily limits")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Websites (beta)"))
        compose.onNodeWithText("Your default browser isn’t supported", substring = true).assertIsDisplayed()
        compose.onNodeWithText("DuckDuckGo", substring = true).assertIsDisplayed()
        tap("Add a website")
        compose.onAllNodesWithText("Your default browser isn’t supported", substring = true).onLast().assertIsDisplayed()
        tap("x.com")
        compose.onAllNodesWithText("Your default browser isn’t supported", substring = true).onLast().assertIsDisplayed()
    }

    @Test fun limitsSearchKeepsAddWebsiteReachableWhenNoAppMatches() {
        openSetting("Daily limits")
        search.performTextInput("zzzz-no-app")
        compose.waitForIdle()
        compose.onNodeWithText("No app with that name.").assertIsDisplayed()
        compose.onNodeWithText("Add a website").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("x.com").assertIsDisplayed()
    }

    @Test fun screenTimeChartsExposeTalkBackSummaryDescriptions() {
        host.history = twoWeeks()
        openSetting("Screen time")
        compose.onNode(hasContentDescription("Daily screen time:", substring = true)).assertExists()
        compose.onNodeWithText("less than the week before", substring = true).performClick()
        compose.waitForIdle()
        compose.onNode(hasContentDescription("This week compared with the week before:", substring = true)).assertExists()
    }
}
