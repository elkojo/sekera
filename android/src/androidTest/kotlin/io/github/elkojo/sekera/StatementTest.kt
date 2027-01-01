package io.github.elkojo.sekera

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sekera.core.Change
import sekera.core.Entry
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Part
import sekera.core.SplitMode

/** Months with sums, and the explanation of a balance. Expects a phone set to English. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class StatementTest {
    @get:Rule
    val ui = createAndroidComposeRule<MainActivity>()

    private val name = "Months ${System.currentTimeMillis()}"
    private val nbsp = "\u00A0"
    private val app get() = ui.activity.application as SekeraApp

    @After
    fun remove() = runBlocking { for (group in app.groups.all.value!!.values.filter { it.name == name }) app.groups.remove(group.id) }

    private fun entry(id: String, kind: Kind, amount: Long, month: Int, from: String, to: List<String>) = Change.SetEntry(
        Entry(
            id, kind, amount, "CZK", listOf(Part(from, amount)), SplitMode.EQUAL, to.map { Part(it, 1) }, note = id,
            time = LocalDate.of(2026, month, 5).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        ),
    )

    private fun waitFor(text: String) = ui.waitUntilAtLeastOneExists(hasText(text, substring = true), 5000)

    @Test
    fun explainsABalance() {
        runBlocking {
            app.groups.change(
                randomId(),
                listOf(
                    Change.SetGroup(name, "CZK"), Change.SetMember(Member("a", "Anna")), Change.SetMember(Member("b", "Bob")),
                    entry("Hotel", Kind.EXPENSE, 100_000, 7, "a", listOf("a", "b")),
                    entry("Lunch", Kind.EXPENSE, 20_000, 8, "b", listOf("a", "b")),
                    entry("Back", Kind.REPAYMENT, 10_000, 8, "b", listOf("a")),
                ),
                "a",
            )
        }
        waitFor(name)
        ui.onNodeWithText(name).performClick()
        waitFor("August 2026")
        // A repayment is not spent money.
        ui.onAllNodesWithText("200.00${nbsp}CZK").onFirst().assertExists()
        ui.onNodeWithText("July 2026").assertExists()

        ui.onNodeWithText("Balances").performClick()
        waitFor("Remind")
        ui.onAllNodesWithText("Bob").onFirst().performClick()
        waitFor("Own share")
        // 200 paid, 600 used, 100 paid back
        for (text in listOf("+200.00", "-600.00", "+100.00", "-300.00")) {
            val shown = listOf(text, text.replace('-', '\u2212')).any { ui.onAllNodesWithText("$it${nbsp}CZK").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(text, shown)
        }
        ui.onNodeWithText("Hotel").performClick()
        waitFor("Edit entry")
    }
}
