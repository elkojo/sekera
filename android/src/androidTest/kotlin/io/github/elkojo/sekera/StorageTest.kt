package io.github.elkojo.sekera

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import sekera.core.Change
import sekera.core.Entry
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Part
import sekera.core.SplitMode

@RunWith(AndroidJUnit4::class)
class StorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val names = listOf("old-phone.db", "new-phone.db")
    private fun open(name: String) = Store(context, name)

    @After
    fun deleteDatabases() = names.forEach { context.deleteDatabase(it) }

    private fun entry(id: String) = Change.SetEntry(
        Entry(id, Kind.EXPENSE, 100, "CZK", listOf(Part("a", 100)), SplitMode.EQUAL, listOf(Part("a", 1), Part("b", 1))),
    )

    private suspend fun Groups.createTrip() = change(
        "g", listOf(Change.SetGroup("Trip", "CZK"), Change.SetMember(Member("a", "Anna")), Change.SetMember(Member("b", "Bob")), entry("1")), me = "a",
    )

    @Test
    fun backupMovesEverythingToANewPhone() = runBlocking {
        val old = Groups(open(names[0])).apply { load(); createTrip() }
        val file = Backup.write(old.export(), "correct horse")

        val new = Groups(open(names[1])).apply { load(); import(Backup.read(file, "correct horse")) }
        val expected = old.all.value!!.getValue("g")
        val restored = new.all.value!!.getValue("g")
        assertEquals(expected.state, restored.state)
        assertEquals("a", restored.me)

        // Restoring twice changes nothing, and the new phone counts its own operations from 1.
        new.import(Backup.read(file, "correct horse"))
        assertEquals(4, new.all.value!!.getValue("g").operations.size)
        new.change("g", listOf(entry("2")))
        val added = new.all.value!!.getValue("g").operations.maxBy { it.clock }
        assertEquals(1L, added.sequence)
        assertEquals(5L, added.clock)
        assertNotEquals(expected.operations.first().device, added.device)
    }

    @Test
    fun damagedOperationsAreNotImported() = runBlocking {
        val groups = Groups(open(names[0])).apply { load() }
        val changed = StoredGroup("g", null, listOf(StoredOperation("0".repeat(64), "{}")))
        assertThrows(IllegalArgumentException::class.java) { runBlocking { groups.import(listOf(changed)) } }
        assertTrue(groups.all.value!!.isEmpty())
    }

    @Test
    fun everythingIsStillThereAfterARestart() = runBlocking {
        val before = Groups(open(names[0])).apply { load(); createTrip(); change("g", listOf(entry("2"))) }.all.value!!.getValue("g")
        val after = Groups(open(names[0])).apply { load() }.all.value!!.getValue("g")
        assertEquals(before.operations.toSet(), after.operations.toSet())
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), after.operations.map { it.sequence }.sorted())
    }
}
