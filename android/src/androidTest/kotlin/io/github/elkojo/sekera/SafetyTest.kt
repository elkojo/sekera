package io.github.elkojo.sekera

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sekera.core.Change
import sekera.core.Member
import sekera.core.suggestPayments

/** Nothing that was typed or deleted gets lost by accident. Expects a phone set to English. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SafetyTest {
    @get:Rule
    val ui = createAndroidComposeRule<MainActivity>()

    private val id = randomId()
    private val name = "Safety ${System.currentTimeMillis()}"
    private val app get() = ui.activity.application as SekeraApp
    private val group get() = app.groups.all.value!!.getValue(id)

    @After
    fun cleanUp() = runBlocking { app.groups.remove(id) }

    private fun waitFor(text: String) = ui.waitUntilAtLeastOneExists(hasText(text, substring = true), 5000)

    private fun tap(text: String) {
        waitFor(text)
        ui.onAllNodesWithText(text).onLast().performClick()
    }

    private fun gone(text: String) = ui.waitUntilDoesNotExist(hasText(text), 5000)

    private fun type(label: String, text: String) = ui.onAllNodes(hasText(label) and hasSetTextAction()).onFirst().performScrollTo().performTextReplacement(text)

    private fun back() {
        ui.waitForIdle()
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun open() {
        val members = listOf("a" to "Anna", "b" to "Bob", "c" to "Cyril").map { Change.SetMember(Member(it.first, it.second)) }
        runBlocking { app.groups.change(id, listOf(Change.SetGroup(name, "CZK")) + members, me = "a") }
        tap(name)
    }

    private fun add(amount: String, note: String) {
        tap("Add entry")
        waitFor("Paid by")
        type("Amount", amount)
        type("What for", note)
        tap("Save")
    }

    @Test
    fun asksBeforeThrowingAwayAndCanUndo() {
        open()
        tap("Add entry")
        waitFor("Paid by")
        back() // nothing typed, nothing to ask
        gone("Paid by")

        tap("Add entry")
        waitFor("Paid by")
        type("What for", "Dinner")
        back()
        tap("Keep editing")
        type("Amount", "300")
        tap("Save")
        gone("Paid by")
        waitFor("Dinner")

        add("300", "Food")
        waitFor("Already entered?")
        tap("Cancel")
        back()
        tap("Throw away")
        gone("Paid by")
        assertEquals(1, group.state.entries.size)

        tap("Dinner")
        waitFor("Edit entry")
        ui.onAllNodesWithText("Delete").onLast().performScrollTo().performClick()
        waitFor("Entry deleted.")
        assertTrue(group.state.entries.isEmpty())
        tap("Undo")
        waitFor("Dinner")
        ui.waitUntil(5000) { group.state.entries.size == 1 }
    }

    @Test
    fun marksEverythingAsPaid() {
        open()
        add("300", "Hotel")
        waitFor("Hotel")
        tap("Balances")
        tap("Mark everything as paid")
        waitFor("Adds these repayments")
        tap("Mark as paid")
        ui.waitUntil(5000) { group.state.entries.size == 3 }
        assertTrue(suggestPayments(group.balances).isEmpty())
        waitFor("All settled")
    }

    @Test
    fun filters() {
        open()
        for (i in 1..9) add("$i", "Snack $i")
        tap("Add entry")
        waitFor("Paid by")
        type("Amount", "50")
        type("What for", "Gift")
        ui.onAllNodesWithText("Bob").onFirst().performScrollTo().performClick()
        ui.onAllNodesWithText("Anna").onLast().performScrollTo().performClick()
        tap("Save")
        waitFor("Gift")
        tap("Only mine")
        gone("Gift")
        waitFor("Snack 9")
        tap("Only mine")
        waitFor("Gift")
    }
}
