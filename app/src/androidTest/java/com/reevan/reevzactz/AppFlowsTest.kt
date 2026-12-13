package com.reevan.reevzactz

import android.text.format.DateFormat
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reevan.reevzactz.data.AppSettings
import com.reevan.reevzactz.ui.home.HOME_ADD_FIELD_TAG
import com.reevan.reevzactz.ui.plan.PLAN_FIELD_TAG
import com.reevan.reevzactz.util.TodayClock
import com.reevan.reevzactz.util.formatDay
import com.reevan.reevzactz.util.formatHour
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * End-to-end flows through the real Activity and **the real database, which is wiped before every
 * test** (and the app signed out of the cloud) — so never run these on the phone once it holds
 * real plans (see CLAUDE.md). The clock is
 * pinned to a fixed evening and moved forward by hand to see a plan become the next day's Home.
 */
@RunWith(AndroidJUnit4::class)
class AppFlowsTest {

    private val app = ApplicationProvider.getApplicationContext<ReevzActzApplication>()
    private val db get() = app.database
    private val zone = ZoneId.systemDefault()

    /** Saturday 28 November 2026, 9 PM: planning time. */
    private val evening = ZonedDateTime.of(LocalDateTime.of(2026, 11, 28, 21, 0), zone)
    private val today = LocalDate.of(2026, 11, 28)
    private val tomorrow = today.plusDays(1)

    @Volatile private var now: ZonedDateTime = evening

    @get:Rule(order = 0)
    val setUp = object : ExternalResource() {
        override fun before() {
            // Signed out: these flows must never reach the cloud (nor pull from it).
            app.cloud.signOut()
            db.clearAllTables()
            runBlocking { db.appSettingsDao().insertIfMissing(AppSettings()) }
            now = evening
            TodayClock.instance.now = { now }
        }

        override fun after() {
            TodayClock.instance.now = ZonedDateTime::now
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    // ---- Helpers ------------------------------------------------------------------------------

    /** Moves the clock to [time] and lets the app notice, as it would at the start of a day. */
    private fun setClock(time: ZonedDateTime) {
        now = time
        compose.runOnUiThread { TodayClock.instance.refresh() }
        compose.waitForIdle()
    }

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitUntil(condition: () -> Boolean) = compose.waitUntil(5_000, condition)

    private fun saved(day: LocalDate) = runBlocking { db.actDao().getDay(day) }.map { it.text to it.done }

    private fun planField(index: Int): SemanticsNodeInteraction =
        compose.onAllNodesWithTag(PLAN_FIELD_TAG)[index]

    private fun tab(label: String) = compose.onNode(hasText(label) and hasClickAction())

    /** Home's box for adding something to today. */
    private fun homeBox() = compose.onNodeWithTag(HOME_ADD_FIELD_TAG)

    private fun homeBoxText() =
        homeBox().fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text

    // ---- Flows ---------------------------------------------------------------------------------

    @Test
    fun firstOpen_homeIsEmpty_andOffersToPlan() {
        waitFor("Nothing planned for today")
        compose.onNodeWithText("Today").assertIsDisplayed()
        compose.onNodeWithText(formatDay(today)).assertIsDisplayed()

        compose.onNodeWithText("Plan tomorrow").performClick()
        compose.onNodeWithText("Tomorrow").assertIsDisplayed()
        compose.onNodeWithText(formatDay(tomorrow)).assertIsDisplayed()
        compose.onAllNodesWithTag(PLAN_FIELD_TAG).assertCountEquals(4)
    }

    @Test
    fun planTonight_showsOnHomeTomorrow_andCanBeCrossedOut() {
        tab("Plan").performClick()
        planField(0).performTextInput("Go for a run")
        planField(1).performTextInput("Call grandma")
        planField(3).performTextInput("Read 20 pages")
        waitUntil { saved(tomorrow).size == 3 }
        assertEquals(
            listOf("Go for a run" to false, "Call grandma" to false, "Read 20 pages" to false),
            saved(tomorrow),
        )

        // Still tonight: Home is today's (empty) plan.
        tab("Home").performClick()
        waitFor("Nothing planned for today")

        // 1 AM is still "tonight" with the default 4 AM start: Plan keeps the same boxes.
        setClock(evening.plusHours(4))
        tab("Plan").performClick()
        compose.onNodeWithText("Go for a run").assertIsDisplayed()

        // 4 AM: the new day. Home shows last night's plan; Plan is empty for the next day.
        setClock(evening.plusHours(7))
        tab("Home").performClick()
        waitFor("Go for a run")
        compose.onNodeWithText(formatDay(tomorrow)).assertIsDisplayed()
        compose.onNodeWithText("Call grandma").assertIsDisplayed()
        compose.onNodeWithText("Read 20 pages").assertIsDisplayed()

        compose.onNodeWithText("Call grandma").assertIsOff().performClick()
        waitUntil { saved(tomorrow)[1].second }
        compose.onNodeWithText("Call grandma").assertIsOn()
        // Tapping again brings it back.
        compose.onNodeWithText("Call grandma").performClick()
        waitUntil { !saved(tomorrow)[1].second }
        compose.onNodeWithText("Call grandma").performClick()
        waitUntil { saved(tomorrow)[1].second }

        tab("Plan").performClick()
        compose.onNodeWithText(formatDay(tomorrow.plusDays(1))).assertIsDisplayed()
        compose.onAllNodesWithText("Go for a run").assertCountEquals(0)
        compose.onAllNodesWithTag(PLAN_FIELD_TAG).assertCountEquals(4)
    }

    @Test
    fun home_addsSomethingForTodayItself_underThePlan() {
        runBlocking { db.actDao().plan(today, "Run", "Read") }
        waitFor("Read")

        // Enter adds it to the end of today's list; the box empties and keeps the cursor.
        homeBox().performClick()
        homeBox().performTextInput("Buy milk\n")
        waitUntil { saved(today) == listOf("Run" to false, "Read" to false, "Buy milk" to false) }
        assertEquals("", homeBoxText())
        homeBox().assertIsFocused()

        // So does the + in the box.
        homeBox().performTextInput("Call the bank")
        compose.onNodeWithContentDescription("Add").performClick()
        waitUntil { saved(today).map { it.first } == listOf("Run", "Read", "Buy milk", "Call the bank") }

        // An added one is like the rest: it crosses out with a tap.
        waitFor("Buy milk")
        compose.onNodeWithText("Buy milk").assertIsDisplayed().assertIsOff().performClick()
        waitUntil { saved(today)[2].second }

        // Enter in an empty box adds nothing and puts the keyboard away.
        homeBox().performClick()
        homeBox().assertIsFocused()
        homeBox().performImeAction()
        homeBox().assertIsNotFocused()
        assertEquals(4, saved(today).size)

        // What's typed but not added yet survives switching tabs; tomorrow's plan is untouched.
        homeBox().performTextInput("Post the letter")
        tab("Plan").performClick()
        compose.onAllNodesWithText("Buy milk").assertCountEquals(0)
        tab("Home").performClick()
        assertEquals("Post the letter", homeBoxText())
        assertEquals(emptyList<Pair<String, Boolean>>(), saved(tomorrow))
    }

    @Test
    fun home_withNothingPlanned_canStillAddForToday() {
        waitFor("Nothing planned for today")
        homeBox().performTextInput("Dentist at 5")
        homeBox().performImeAction()
        waitUntil { saved(today) == listOf("Dentist at 5" to false) }
        waitUntil { compose.onAllNodesWithText("Nothing planned for today").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Dentist at 5").assertIsDisplayed().assertIsOff()
    }

    @Test
    fun holdingAnActivity_carriesItOverToTomorrowsPlan_andOffToday() {
        // Today's Home (planned last night), and tonight's plan already has one thing.
        runBlocking { db.actDao().plan(today, "Run", "Read", "Cook") }
        tab("Plan").performClick()
        planField(0).performTextInput("Swim")
        waitUntil { saved(tomorrow) == listOf("Swim" to false) }

        tab("Home").performClick()
        waitFor("Read")
        compose.onNodeWithText("Read").performTouchInput { longClick() }
        compose.onNodeWithText("Carry over").performClick()

        // Off today, onto tomorrow — after what was already planned.
        waitUntil { saved(today) == listOf("Run" to false, "Cook" to false) }
        assertEquals(listOf("Swim" to false, "Read" to false), saved(tomorrow))
        waitUntil { compose.onAllNodesWithText("Read").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Run").assertIsDisplayed()
        // A plain tap still just crosses out.
        compose.onNodeWithText("Cook").assertIsOff().performClick()
        waitUntil { saved(today) == listOf("Run" to false, "Cook" to true) }

        // It's an input in Plan, and typing on keeps it.
        tab("Plan").performClick()
        planField(1).assert(hasText("Read"))
        planField(2).performTextInput("Nap")
        waitUntil { saved(tomorrow) == listOf("Swim" to false, "Read" to false, "Nap" to false) }

        // The next morning it's on Home, to do that day.
        setClock(evening.plusHours(12))
        tab("Home").performClick()
        waitFor("Read")
        compose.onNodeWithText("Swim").assertIsDisplayed()
        compose.onNodeWithText("Nap").assertIsDisplayed()
        compose.onNodeWithText("Read").assertIsOff()
    }

    @Test
    fun plus_addsBoxes_andClearRemovesExtrasButKeepsFour() {
        tab("Plan").performClick()
        compose.onNodeWithContentDescription("Add another").performClick()
        compose.onAllNodesWithTag(PLAN_FIELD_TAG).assertCountEquals(5)
        planField(4).performTextInput("Fifth thing")
        waitUntil { saved(tomorrow) == listOf("Fifth thing" to false) }

        compose.onNodeWithContentDescription("Clear").performClick()
        compose.onAllNodesWithTag(PLAN_FIELD_TAG).assertCountEquals(4)
        waitUntil { saved(tomorrow).isEmpty() }

        planField(0).performTextInput("Only thing")
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.onAllNodesWithTag(PLAN_FIELD_TAG).assertCountEquals(4)
        waitUntil { saved(tomorrow).isEmpty() }
    }

    @Test
    fun enter_movesToTheNextBox_insteadOfStartingANewLine() {
        tab("Plan").performClick()
        planField(0).performClick()
        planField(0).performTextInput("Run\n")
        planField(1).assertIsFocused()
        planField(1).performTextInput("Read")
        waitUntil { saved(tomorrow) == listOf("Run" to false, "Read" to false) }
        compose.onNodeWithText("Run").assertIsDisplayed()
    }

    @Test
    fun plan_survivesSwitchingTabs() {
        tab("Plan").performClick()
        planField(0).performTextInput("Water plants")
        tab("Home").performClick()
        tab("Plan").performClick()
        compose.onNodeWithText("Water plants").assertIsDisplayed()
    }

    @Test
    fun settings_showsThePastSevenDays_withDoneOnesMarked() {
        runBlocking {
            db.actDao().plan(today.minusDays(1), "Run", "Read")
            db.actDao().toggleDone(db.actDao().getDay(today.minusDays(1)).first().id)
            db.actDao().plan(today.minusDays(3), "Swim")
            db.actDao().plan(today, "Today's thing")
        }
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor(formatDay(today.minusDays(1)))
        compose.onNodeWithText("1 of 2 done").assertIsDisplayed()
        compose.onNodeWithContentDescription("Run, done").assertIsDisplayed()
        compose.onNodeWithContentDescription("Read, not done").assertIsDisplayed()
        compose.onNodeWithText(formatDay(today.minusDays(3))).assertIsDisplayed()
        // Today belongs to Home, not the history.
        compose.onAllNodesWithText("Today's thing").assertCountEquals(0)

        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Today's thing")
    }

    @Test
    fun settings_newDayStartHour_movesTheDayBoundary() {
        // 2 AM on the 29th: with the default 4 AM start it is still the 28th.
        setClock(evening.plusHours(5))
        waitFor(formatDay(today))

        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("New day starts at").performClick()
        // Midnight as the phone shows times: "12:00 am" (12-hour) or "00:00" (24-hour, e.g. en-GB).
        val midnight = formatHour(0, DateFormat.is24HourFormat(app))
        compose.onNode(hasText(midnight) and hasClickAction()).performClick()
        waitUntil { runBlocking { db.appSettingsDao().observe().first()?.dayStartHour } == 0 }

        compose.onNodeWithContentDescription("Back").performClick()
        // With a midnight start, 2 AM is already the 29th.
        waitFor(formatDay(tomorrow))
    }

    @Test
    fun settings_cloudBackup_offersSignIn_andNothingSyncsUntilThen() {
        compose.onNodeWithContentDescription("Settings").performClick()
        waitFor("Back up and sync")
        compose.onNodeWithText("Back up and sync").performClick()

        // The dialog: nothing to send until both boxes are filled in.
        waitFor("Password")
        val signIn = compose.onNode(hasText("Sign in") and hasClickAction() and hasAnyAncestor(isDialog()))
        signIn.assertIsNotEnabled()
        compose.onNode(hasText("Email") and hasSetTextAction()).performTextInput("me@example.com")
        compose.onNode(hasText("Password") and hasSetTextAction()).performTextInput("secret-pass")
        signIn.assertIsEnabled()

        // Or create an account instead.
        compose.onNodeWithText("New here? Create an account").performClick()
        compose.onNodeWithText("Create an account").assertIsDisplayed()
        compose.onNodeWithText("At least 8 characters").assertIsDisplayed()
        compose.onNodeWithText("I already have an account").performClick()

        compose.onNodeWithText("Cancel").performClick()
        compose.onAllNodesWithText("Password").assertCountEquals(0)
        compose.onNodeWithText("Back up and sync").assertIsDisplayed()
        assertEquals(false, app.cloud.signedIn)
    }
}
