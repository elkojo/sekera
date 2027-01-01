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
import sekera.core.operationText
import sekera.sync.Nostr
import sekera.sync.SignedOperation
import sekera.sync.hasGaps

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
        assertEquals(5, new.all.value!!.getValue("g").operations.size)
        new.change("g", listOf(entry("2")))
        val added = new.all.value!!.getValue("g").operations.maxBy { it.clock }
        assertEquals("a", new.all.value!!.getValue("g").state.devices[added.device])
        assertEquals(2L, added.sequence) // after the one that says whose phone it is
        assertEquals(7L, added.clock)
        assertNotEquals(expected.operations.first().device, added.device)
    }

    /** Same file as in BackupTest. Android has its own cryptography, so it is tried here too. */
    @Test
    fun passwordsWithAccentsWorkOnPhones() = runBlocking {
        val file = java.util.Base64.getDecoder().decode("U0VLRVJBMgod7868PmqI7sPQUYecS9/cRV8SfZdXp1gMkdW39G5ojPK+mUoO0Aj6prOZcFgpKNhnrjvQZ4nCqc8DFhPWe19XwgoP3RzrFRjcOllqlIPeqv4e7hIAVBu5GV5+W6AdKbuwsgQG0Vw/XkDK+f8X1t6+V5r2YnFa72XONZiMmDcPN09XsUCGt5haMpNjfAeWeJQ2hSq6MGH0VSuPTLpCUBhPf3lSZFZMxccOto8ts5ikQcItrocq")
        assertEquals("g", (Backup.read(file, "Heslo ř 🪓").single() as BackupGroup.Signed).group.id)
    }

    @Test
    fun damagedOperationsAreNotImported() = runBlocking {
        val groups = Groups(open(names[0])).apply { load() }
        val changed = BackupGroup.Signed(StoredGroup("g", null, Nostr.newSecretKey(), listOf(SignedOperation("{}", "0".repeat(128)))))
        assertThrows(IllegalArgumentException::class.java) { runBlocking { groups.import(listOf(changed)) } }
        assertTrue(groups.all.value!!.isEmpty())
    }

    @Test
    fun groupsOfTheFirstVersionAreConverted() = runBlocking {
        val changes = listOf(Change.SetGroup("Trip", "CZK"), Change.SetMember(Member("a", "Anna")), Change.SetMember(Member("b", "Bob")), entry("1"), entry("2"))
        val old = changes.mapIndexed { i, change -> operationText("g", "random", i + 1L, i + 1L, 1000L + i, change) }.toMutableList()
        old += operationText("g", "random", 6, 6, 2000, Change.SetEntry(entry("1").entry.copy(amount = 300, paidBy = listOf(Part("a", 300))), basedOn = Nostr.hash(old[3])))
        old += operationText("g", "random", 7, 7, 2001, Change.DeleteEntry("2", basedOn = Nostr.hash(old[4])))
        context.openOrCreateDatabase(names[0], 0, null).use { db ->
            db.execSQL("CREATE TABLE phone (device TEXT NOT NULL)")
            db.execSQL("CREATE TABLE groups (id TEXT PRIMARY KEY, me TEXT)")
            db.execSQL("CREATE TABLE operations (id TEXT PRIMARY KEY, group_id TEXT NOT NULL REFERENCES groups(id) ON DELETE CASCADE, text TEXT NOT NULL)")
            db.execSQL("INSERT INTO phone VALUES ('random')")
            db.execSQL("INSERT INTO groups VALUES ('g', 'a')")
            for (text in old) db.execSQL("INSERT INTO operations VALUES (?, 'g', ?)", arrayOf(Nostr.hash(text), text))
            db.version = 1
        }
        val store = open(names[0])
        val groups = Groups(store).apply { load() }
        val group = groups.all.value!!.getValue("g")
        assertEquals("Trip", group.name)
        assertEquals("a", group.me)
        assertEquals(mapOf("a" to 150L, "b" to -150L), group.balances)
        assertEquals(setOf("1"), group.state.entries.keys)
        assertTrue(group.state.history.values.flatten().none { it.conflict })
        assertEquals(1000L, group.operations.minOf { it.time })
        assertTrue(store.load().single().operations.all { it.verified("g") != null })
        assertTrue(!hasGaps(group.operations))

        // An old backup of the same group changes nothing here, and works on another phone.
        val backup = listOf(BackupGroup.Unsigned("g", "a", old.associateBy { Nostr.hash(it) }))
        groups.import(backup)
        assertEquals(7, groups.all.value!!.getValue("g").operations.size)
        val other = Groups(open(names[1])).apply { load(); import(backup) }
        assertEquals(group.balances, other.all.value!!.getValue("g").balances)
    }

    @Test
    fun everythingIsStillThereAfterARestart() = runBlocking {
        val before = Groups(open(names[0])).apply { load(); createTrip(); change("g", listOf(entry("2"))) }.all.value!!.getValue("g")
        val after = Groups(open(names[0])).apply { load() }.all.value!!.getValue("g")
        assertEquals(before.operations.toSet(), after.operations.toSet())
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), after.operations.map { it.sequence }.sorted())
    }
}
