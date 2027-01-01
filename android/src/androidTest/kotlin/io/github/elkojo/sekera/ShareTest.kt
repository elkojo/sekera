package io.github.elkojo.sekera

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import sekera.core.Change
import sekera.core.Entry
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Part
import sekera.core.SplitMode
import sekera.sync.NostrEvent
import sekera.sync.RelayConnection
import sekera.sync.RelayException
import java.util.concurrent.CopyOnWriteArrayList

/** Several phones with their own databases, connected by relays in memory. */
@RunWith(AndroidJUnit4::class)
class ShareTest {
    private class World {
        var online = true
        val events = mutableMapOf<String, CopyOnWriteArrayList<NostrEvent>>()
        private val listeners = CopyOnWriteArrayList<Channel<NostrEvent>>()

        fun connect(name: String) = object : RelayConnection {
            override val address = name
            private val own get() = synchronized(events) { events.getOrPut(name) { CopyOnWriteArrayList() } }
            private fun check() { if (!online) throw RelayException("offline") }
            override suspend fun fetch(author: String, since: Long, until: Long): List<NostrEvent> {
                check()
                return own.filter { it.pubkey == author && it.createdAt in since..until }
            }
            override suspend fun publish(event: NostrEvent): Boolean {
                check()
                if (own.none { it.id == event.id }) own += event
                listeners.forEach { it.trySend(event) }
                return true
            }
            override suspend fun listen(authors: Collection<String>, since: Long, onEvent: suspend (NostrEvent) -> Unit): Nothing {
                check()
                val channel = Channel<NostrEvent>(Channel.UNLIMITED).also { listeners += it }
                while (true) channel.receive().let { if (it.pubkey in authors) onEvent(it) }
            }
            override fun close() = Unit
        }
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.Default)
    private val world = World()
    private val id = "0123456789abcdef0123456789abcdef"

    private inner class Phone(val name: String) {
        val groups = Groups(Store(context, "$name.db"))
        val syncer = Syncer(groups, scope, connect = world::connect)
        val news = CopyOnWriteArrayList<News>()
        val group get() = groups.all.value!!.getValue(id)
        init {
            groups.onNews = { _, new -> news += new }
            runBlocking { groups.load() }
        }
    }

    private val phones = listOf("anna", "bob", "eve")

    @After
    fun cleanUp() {
        scope.cancel()
        phones.forEach { context.deleteDatabase("$it.db") }
    }

    private fun dinner(entry: String, vararg people: String, kind: Kind = Kind.EXPENSE, amount: Long = 300) =
        Entry(entry, kind, amount, "CZK", listOf(Part(people[0], amount)), SplitMode.EQUAL, people.drop(if (kind == Kind.REPAYMENT) 1 else 0).map { Part(it, 1) })

    private suspend fun Phone.joinAs(invite: sekera.sync.Invite, me: String?) {
        groups.join(invite)
        assertTrue(syncer.sync())
        if (me != null) groups.setMe(id, me)
        syncer.sync()
    }

    private suspend fun threePhones(): List<Phone> {
        val (anna, bob, eve) = phones.map { Phone(it) }
        val members = listOf("a" to "Anna", "b" to "Bob", "e" to "Eve").map { Change.SetMember(Member(it.first, it.second)) }
        anna.groups.change(id, listOf(Change.SetGroup("Trip", "CZK")) + members + Change.SetEntry(dinner("1", "a", "b", "e")), me = "a")
        assertFalse(anna.group.shared)
        anna.groups.change(id, listOf(Change.SetRelays(listOf("wss://r1", "wss://r2"))))
        assertTrue(anna.syncer.sync())
        bob.joinAs(anna.group.invite(), "b")
        eve.joinAs(anna.group.invite(), null)
        anna.syncer.sync()
        return listOf(anna, bob, eve)
    }

    @Test
    fun phonesAgreeAfterOfflineChangesAndLostData() = runBlocking {
        val (anna, bob, eve) = threePhones()
        assertEquals("Trip", bob.group.name)
        assertEquals(anna.group.balances, bob.group.balances)
        assertEquals(setOf("Anna", "Bob", null), anna.group.state.devices.keys.map { anna.group.authorOf(it) }.toSet())
        assertTrue("joining is no news", bob.news.isEmpty())

        world.online = false
        anna.groups.change(id, listOf(Change.SetEntry(dinner("2", "a", "b"))))
        bob.groups.change(id, listOf(Change.SetEntry(dinner("3", "b", "e"))))
        assertFalse(anna.syncer.sync())
        world.online = true
        world.events.getValue("wss://r1").clear() // a relay loses everything
        for (phone in listOf(anna, bob, eve, anna)) assertTrue(phone.syncer.sync())
        assertEquals(anna.group.state, bob.group.state)
        assertEquals(anna.group.state, eve.group.state)
        assertEquals(3, anna.group.state.entries.size)

        // Everybody hears of every change by others, also without a part in it. Nobody hears of own changes.
        assertEquals(listOf<News>(News.Added("Anna", dinner("2", "a", "b"))), bob.news.toList())
        assertEquals(listOf<News>(News.Added("Bob", dinner("3", "b", "e"))), anna.news.toList())
        anna.news.clear()
        bob.groups.change(id, listOf(Change.SetEntry(dinner("4", "b", "a", kind = Kind.REPAYMENT)), Change.DeleteEntry("1", "?")))
        bob.syncer.sync(); anna.syncer.sync()
        assertEquals(setOf(News.Added("Bob", dinner("4", "b", "a", kind = Kind.REPAYMENT)), News.Deleted("Bob", dinner("1", "a", "b", "e"))), anna.news.toSet())
    }

    @Test
    fun removedPhonesGetNothingNewUntilInvitedAgain() = runBlocking {
        val (anna, bob, eve) = threePhones()
        val oldInvite = anna.group.invite()
        world.online = false
        assertFalse(anna.syncer.removeAccess(id, setOf(eve.group.device)))
        assertEquals(oldInvite.key, anna.group.key)
        world.online = true
        assertTrue(anna.syncer.removeAccess(id, setOf(eve.group.device)))
        assertNotEquals(oldInvite.key, anna.group.key)
        anna.groups.change(id, listOf(Change.SetEntry(dinner("secret", "a", "b"))))
        for (phone in listOf(anna, bob, eve, eve)) phone.syncer.sync()
        assertEquals(anna.group.key, bob.group.key)
        assertEquals(anna.group.state, bob.group.state)
        assertTrue(eve.group.lostAccess)
        assertFalse("secret" in eve.group.state.entries)

        // Nobody with a working key can be moved to another one by an invite.
        bob.groups.join(oldInvite)
        assertEquals(anna.group.key, bob.group.key)

        eve.groups.join(bob.group.invite())
        eve.syncer.sync()
        assertFalse(eve.group.lostAccess)
        assertTrue("secret" in eve.group.state.entries)
    }

    @Test
    fun updateFilesWorkWithoutAnyRelay() = runBlocking {
        val (anna, bob, eve) = threePhones()
        world.online = false
        anna.groups.change(id, listOf(Change.SetEntry(dinner("2", "a", "b"))))
        val file = anna.groups.updateFile(id)
        repeat(2) { assertEquals(1, bob.groups.readUpdateFile(file).size) }
        assertEquals(anna.group.state, bob.group.state)
        eve.groups.remove(id)
        assertTrue(eve.groups.readUpdateFile(file).isEmpty())
        assertTrue(bob.groups.readUpdateFile("hello").isEmpty())
    }

    /** Android can stop a sync at any moment. The next one already knows the change, so nobody would hear of it. */
    @Test
    fun aStoppedSyncStillAnnouncesWhatItStored() = runBlocking {
        val (anna, bob) = threePhones()
        anna.groups.change(id, listOf(Change.SetEntry(dinner("2", "a", "b"))))
        anna.syncer.sync()
        val sync = scope.launch(start = CoroutineStart.LAZY) { bob.syncer.sync() }
        // Runs in the middle of storing.
        val stop = scope.launch(Dispatchers.Unconfined) { bob.groups.all.first { "2" in it!!.getValue(id).state.entries }; sync.cancel() }
        sync.start()
        joinAll(sync, stop)
        assertTrue(sync.isCancelled)
        bob.syncer.sync()
        assertEquals(listOf<News>(News.Added("Anna", dinner("2", "a", "b"))), bob.news.toList())
    }

    @Test
    fun changesArriveAtOnceWhileListening() = runBlocking {
        val (anna, bob) = threePhones()
        val listening = scope.launch { bob.syncer.live.collect {} }
        delay(500)
        anna.groups.change(id, listOf(Change.SetEntry(dinner("2", "a", "b"))))
        anna.syncer.sync()
        withTimeout(5000) { while ("2" !in bob.group.state.entries) delay(20) }
        delay(200)
        assertEquals("one message although two relays sent it", 1, bob.news.size)
        listening.cancel()
    }
}
