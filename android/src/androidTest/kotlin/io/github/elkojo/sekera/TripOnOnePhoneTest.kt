package io.github.elkojo.sekera

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/** Tracks a short trip through the real interface. Expects a phone set to English. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TripOnOnePhoneTest {
    @get:Rule
    val ui = createAndroidComposeRule<MainActivity>()

    private var online = true
    private var asked = 0

    @Before
    fun replaceTheRateService() {
        val app = ui.activity.application as SekeraApp
        app.settings.automaticRates = false
        app.rates = Rates {
            asked++
            if (!online) throw IOException("offline")
            """[{"date":"2026-12-30","base":"EUR","quote":"CZK","rate":24.511}]"""
        }
        ui.activityRule.scenario.recreate()
    }

    @After
    fun reset() {
        (ui.activity.application as SekeraApp).settings.automaticRates = false
    }

    private val nbsp = "\u00A0"

    private fun waitFor(text: String) = ui.waitUntilAtLeastOneExists(hasText(text, substring = true), 5000)

    private fun tap(text: String) {
        waitFor(text)
        ui.onAllNodesWithText(text).onFirst().performClick()
    }

    private fun type(label: String, text: String, last: Boolean = false) {
        val fields = ui.onAllNodes(hasText(label) and hasSetTextAction())
        (if (last) fields.onLast() else fields.onFirst()).performScrollTo().performTextReplacement(text)
    }

    private fun chooseCurrency(from: String, code: String) {
        tap(from)
        ui.onNode(hasText("Search currency") and hasSetTextAction()).performTextReplacement(code)
        ui.onNodeWithText("$code  ", substring = true).performClick()
    }

    @Test
    fun wholeTrip() {
        val trip = "Trip ${System.currentTimeMillis()}"
        tap("New group")
        waitFor("Group name")
        type("Group name", trip)
        chooseCurrency("EUR", "CZK")
        type("Name", "Anna")
        type("Name", "Bob", last = true)
        tap("Add member")
        type("Name", "Cyril", last = true)
        tap("Save")

        // An expense in the group's currency, split equally
        tap("Add entry")
        waitFor("Paid by")
        type("Amount", "300")
        type("What for", "Dinner")
        tap("Save")
        waitFor("Dinner")

        // An expense in euros, paid by somebody else
        tap("Add entry")
        waitFor("Paid by")
        type("Amount", "10")
        type("What for", "Coffee")
        chooseCurrency("CZK", "EUR")
        tap("Save")
        ui.onNodeWithText("Enter the exchange rate.").assertExists()
        type("CZK for 1 EUR", "24")
        ui.onNodeWithText("= 240.00${nbsp}CZK").assertExists()

        // Automatic rates are off at first. A typed rate wins over them, and a failure keeps the rate.
        assertEquals(0, asked)
        ui.onNodeWithText("Get exchange rates automatically").performScrollTo().performClick()
        waitFor("Daily rate of Dec 30, 2026")
        ui.onNodeWithText("= 245.11${nbsp}CZK").assertExists()
        type("CZK for 1 EUR", "24")
        ui.onNodeWithText("Rate typed by hand.").assertExists()
        online = false
        chooseCurrency("EUR", "PLN")
        waitFor("No rate could be fetched")
        chooseCurrency("PLN", "EUR")
        waitFor("No rate could be fetched")
        type("CZK for 1 EUR", "24")
        assertEquals(3, asked)
        ui.onAllNodesWithText("Bob").onFirst().performScrollTo().performClick()
        tap("Save")
        waitFor("Coffee")

        // Anna 300 - 180, Bob 240 - 180, Cyril -180
        tap("Balances")
        waitFor("+120.00${nbsp}CZK")
        ui.onNodeWithText("+60.00${nbsp}CZK").assertIsDisplayed()
        ui.onNodeWithText("-180.00${nbsp}CZK").assertIsDisplayed()

        // Turning the phone must not lose what was typed
        tap("Mark as paid")
        waitFor("New entry")
        ui.onNodeWithText("120.00").assertExists()
        type("What for", "Cash")
        ui.activityRule.scenario.recreate()
        waitFor("Cash")
        tap("Save")
        waitFor("Cyril pays Bob")
        ui.onNodeWithText("Cyril pays Anna").assertDoesNotExist()

        // Delete an entry, then bring it back
        tap("Entries")
        tap("Dinner")
        waitFor("Edit entry")
        ui.onNodeWithText("Delete").performScrollTo().performClick()
        waitFor("Coffee")
        ui.onNodeWithText("Dinner").assertDoesNotExist()
        ui.onNodeWithContentDescription("More").performClick()
        tap("Deleted entries")
        tap("Dinner")
        tap("Restore this version")
        waitFor("Changed")
        repeat(2) { ui.onNodeWithContentDescription("Back").performClick(); ui.waitForIdle() }
        waitFor("Dinner")

        ui.onNodeWithContentDescription("Back").performClick()
        waitFor(trip)
        ui.onNodeWithText("All settled").assertExists()
    }
}
