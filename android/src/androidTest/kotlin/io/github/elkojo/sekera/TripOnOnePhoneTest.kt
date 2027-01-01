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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sekera.core.Change
import sekera.core.Member
import sekera.core.Part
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
    fun reset() = runBlocking {
        val app = ui.activity.application as SekeraApp
        app.settings.automaticRates = false
        for (group in app.groups.all.value!!.values.filter { it.name.startsWith(trip) }) app.groups.remove(group.id)
    }

    private val trip = "Trip ${System.currentTimeMillis()}"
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

    @Test
    fun quickerEntries() {
        val app = ui.activity.application as SekeraApp
        val people = listOf("a" to "Anna", "b" to "Bob", "c" to "Cyril").map { Change.SetMember(Member(it.first, it.second)) }
        val id = randomId()
        runBlocking { app.groups.change(id, listOf(Change.SetGroup(trip, "CZK")) + people, me = "a") }
        fun entries() = app.groups.all.value!!.getValue(id).state.entries.values

        // A sum, typed with the extra buttons
        tap(trip)
        tap("Add entry")
        waitFor("Paid by")
        type("Amount", "100")
        ui.onNode(hasText("Amount") and hasSetTextAction()).performClick()
        ui.onNodeWithContentDescription("plus").performClick()
        ui.onNode(hasText("Amount") and hasSetTextAction()).performTextInput("50")
        waitFor("= 150.00${nbsp}CZK")
        type("What for", "Dinner")

        // Nobody, then everything left to one person
        ui.onNodeWithText("Exact amounts").performScrollTo().performClick()
        ui.onNodeWithText("None").performScrollTo().performClick()
        waitFor("150.00${nbsp}CZK left")
        ui.onAllNodesWithText("Cyril").onLast().performScrollTo().performClick()
        waitFor("150.00${nbsp}CZK of 150.00${nbsp}CZK")
        tap("Save")
        ui.waitUntil(5000) { entries().size == 1 }
        assertEquals(listOf(Part("c", 15000)), entries().single().splitBetween)

        // A copy is a second entry
        tap("Dinner")
        waitFor("Edit entry")
        ui.onNodeWithText("Copy").performScrollTo().performClick()
        waitFor("New entry")
        tap("Save")
        ui.waitUntil(5000) { entries().size == 2 }

        // The same people in a new group
        waitFor("Entries")
        ui.onNodeWithContentDescription("More").performClick()
        tap("New group with the same people")
        waitFor("Group name")
        type("Group name", "$trip again")
        tap("Save")
        waitFor("No entries yet.")
        val again = app.groups.all.value!!.values.single { it.name == "$trip again" }
        assertEquals(listOf("Anna", "Bob", "Cyril"), again.activeMembers.map { it.name })
        assertEquals("Anna", again.nameOf(again.me!!))
    }
}
