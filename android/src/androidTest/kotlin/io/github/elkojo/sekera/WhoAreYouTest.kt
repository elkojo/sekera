package io.github.elkojo.sekera

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import sekera.core.Change
import sekera.core.Member

/** Without an answer to "Who are you?" the others would read "Somebody added: ...". */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class WhoAreYouTest {
    @get:Rule
    val ui = createAndroidComposeRule<MainActivity>()

    private val id = randomId()
    private val name = "Joined ${System.currentTimeMillis()}"
    private val app get() = ui.activity.application as SekeraApp
    private val group get() = app.groups.all.value!!.getValue(id)

    @After
    fun cleanUp() = runBlocking { app.groups.remove(id) }

    private fun tap(text: String) {
        ui.waitUntilAtLeastOneExists(hasText(text), 5000)
        ui.onAllNodes(hasText(text)).onLast().performClick()
    }

    /** A shared group on a phone whose user has not said who they are. */
    private fun open() {
        val members = listOf("a" to "Anna", "b" to "Bob").map { Change.SetMember(Member(it.first, it.second)) }
        runBlocking { app.groups.change(id, listOf(Change.SetGroup(name, "CZK"), Change.SetRelays(listOf("wss://relay.invalid"))) + members) }
        tap(name)
        ui.waitUntilAtLeastOneExists(hasText("Entries"), 5000)
    }

    @Test
    fun isAskedRightAfterJoining() {
        open()
        ui.waitUntilAtLeastOneExists(hasText("Later"), 5000)
        tap("Bob")
        ui.waitUntil(5000) { group.me == "b" }
        ui.waitUntilDoesNotExist(hasText("I am not in the list"), 5000)
    }

    @Test
    fun whoJoinedMustChooseBeforeAddingAnEntry() {
        open()
        tap("Later")
        tap("Add entry")
        ui.onNode(hasText("New entry")).assertDoesNotExist()
        tap("Bob")
        ui.waitUntilAtLeastOneExists(hasText("New entry"), 5000)
        assertEquals("b", group.me)
        assertEquals("Bob", group.authorOf(group.device))
    }

    @Test
    fun whoIsNotInTheListCanBeAdded() {
        open()
        tap("Later")
        tap("Add entry")
        tap("I am not in the list")
        ui.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Cyril")
        tap("OK")
        ui.waitUntilAtLeastOneExists(hasText("New entry"), 5000)
        assertEquals("Cyril", group.authorOf(group.device))
        assertEquals(3, group.activeMembers.size)
    }
}
