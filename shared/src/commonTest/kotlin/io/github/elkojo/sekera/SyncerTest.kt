package io.github.elkojo.sekera

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime as virtualTime
import kotlinx.coroutines.test.runTest
import sekera.core.Change
import sekera.core.Entry
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Part
import sekera.core.SplitMode
import sekera.sync.Nostr
import sekera.sync.NostrEvent
import sekera.sync.Progress
import sekera.sync.RelayConnection
import sekera.sync.RelayException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val GOOD = "wss://good.example"
private const val SLOW = "wss://slow.example"
private const val TIMEOUT = 20_000L

/** Keeps groups in memory. */
private class MemoryStore(override val deviceKey: String = Nostr.newSecretKey()) : GroupStore {
    private val groups = mutableMapOf<String, StoredGroup>()
    private val delivered = mutableMapOf<Pair<String, String>, Set<String>>()
    private val progress = mutableMapOf<Pair<String, String>, Progress>()

    override fun load() = groups.values.toList()
    override fun add(groups: List<StoredGroup>) = groups.forEach { new ->
        val old = this.groups[new.id]
        this.groups[new.id] = old?.copy(operations = (old.operations + new.operations).distinctBy { it.id }) ?: new
    }
    override fun setMe(group: String, member: String) { groups[group]?.let { groups[group] = it.copy(me = member) } }
    override fun setMuted(group: String, muted: Boolean) { groups[group]?.let { groups[group] = it.copy(muted = muted) } }
    override fun setAccess(group: String, key: String, relays: List<String>) {
        groups[group]?.let { groups[group] = it.copy(key = key, relays = relays) }
        delivered.keys.removeAll { it.first == group }
        progress.keys.removeAll { it.first == group }
    }
    override fun remove(group: String) { groups.remove(group) }
    override fun delivered(group: String, relay: String?) =
        delivered.filterKeys { it.first == group && (relay == null || it.second == relay) }.values.flatten().toSet()
    override fun setDelivered(group: String, relay: String, ids: Set<String>, replace: Boolean) {
        delivered[group to relay] = if (replace) ids else delivered[group to relay].orEmpty() + ids
    }
    override fun progress(group: String, relay: String) = progress[group to relay] ?: Progress()
    override fun setProgress(group: String, relay: String, progress: Progress) { this.progress[group to relay] = progress }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SyncerTest {
    /** Two relays. The slow one can hang: it never answers, and the connection gives up after [TIMEOUT]. */
    private class World {
        var hangs = true
        /** How long the slow relay takes for an answer when it works. */
        var pause = 0L
        val attempts = mutableListOf<String>()
        val events = mapOf(GOOD to mutableListOf<NostrEvent>(), SLOW to mutableListOf())

        fun connect(name: String) = object : RelayConnection {
            override val address = name
            init { attempts += name }
            private suspend fun answer() {
                if (name != SLOW) return
                if (hangs) { delay(TIMEOUT); throw RelayException("no answer") }
                delay(pause)
            }
            override suspend fun fetch(author: String, since: Long, until: Long): List<NostrEvent> {
                answer()
                return events.getValue(name).filter { it.pubkey == author && it.createdAt in since..until }
            }
            override suspend fun publish(event: NostrEvent): Boolean {
                answer()
                events.getValue(name) += event
                return true
            }
            override suspend fun listen(authors: Collection<String>, since: Long, onEvent: suspend (NostrEvent) -> Unit): Nothing = awaitCancellation()
            override fun close() = Unit
        }
    }

    private val id = "0123456789abcdef0123456789abcdef"

    private inner class Phone(test: TestScope, world: World, scope: CoroutineScope = test.backgroundScope) {
        val store = MemoryStore()
        val groups = Groups(store, StandardTestDispatcher(test.testScheduler))
        val syncer = Syncer(groups, scope, connect = world::connect)
        val group get() = groups.all.value!!.getValue(id)
    }

    private suspend fun Phone.start() {
        groups.load()
        groups.change(id, listOf(Change.SetGroup("Trip", "CZK"), Change.SetRelays(listOf(GOOD, SLOW)), Change.SetMember(Member("a", "Anna")), Change.SetMember(Member("b", "Bob"))), "a")
    }

    private suspend fun Phone.dinner(entry: String) =
        groups.change(id, listOf(Change.SetEntry(Entry(entry, Kind.EXPENSE, 300, "CZK", listOf(Part("a", 300)), SplitMode.EQUAL, listOf(Part("a", 1), Part("b", 1))))))

    private fun Phone.sentTo(relay: String) = store.delivered(id, relay).size == group.operations.size

    @Test
    fun relayThatHangsDoesNotDelayTheOthers() = runTest {
        val world = World()
        val anna = Phone(this, world)
        anna.start()
        launch { anna.syncer.sync() }
        advanceTimeBy(1_000)
        assertTrue(anna.sentTo(GOOD))
        anna.dinner("e1")
        launch { anna.syncer.sync() }
        advanceTimeBy(1_000)
        assertTrue(anna.sentTo(GOOD), "the new entry waits for the relay that hangs")
    }

    @Test
    fun manyChangesDoNotAddUpTheWaiting() = runTest {
        val world = World()
        val anna = Phone(this, world)
        anna.start()
        val syncs = (1..10).map { anna.dinner("e$it"); launch { assertTrue(anna.syncer.sync()) }.also { advanceTimeBy(10) } }
        syncs.forEach { it.join() }
        assertTrue(virtualTime <= 2 * TIMEOUT + 1_000, "took $virtualTime ms")
        assertEquals(2, world.attempts.count { it == SLOW })
        assertEquals(setOf(SLOW), anna.syncer.status.value.getValue(id).failed)
        assertTrue(anna.sentTo(GOOD))
    }

    @Test
    fun whatWasAddedWhileWaitingIsSentOnceTheRelayAnswers() = runTest {
        val world = World()
        val anna = Phone(this, world)
        anna.start()
        launch { anna.syncer.sync() }
        advanceTimeBy(1_000)
        anna.dinner("e1")
        val second = launch { anna.syncer.sync() }
        advanceTimeBy(1_000)
        world.hangs = false // the attempt that hangs already stays lost
        second.join()
        assertTrue(anna.sentTo(SLOW))
        assertEquals(emptySet(), anna.syncer.status.value.getValue(id).failed)
    }

    @Test
    fun stoppedSyncLetsTheNextOneStart() = runTest {
        val world = World()
        val anna = Phone(this, world)
        anna.start()
        val first = launch { anna.syncer.sync() }
        advanceTimeBy(1_000)
        world.hangs = false
        first.cancel()
        assertTrue(anna.syncer.sync())
        assertTrue(anna.sentTo(SLOW))
        assertTrue(virtualTime < TIMEOUT)
    }

    /** A sync that still uses the old secret must not mark anything as sent under the new one. */
    @Test
    fun newSecretWhileARelayIsSlow() = runTest {
        for (pause in listOf(0L, 300, 700, 1_500, 4_000)) {
            val world = World().apply { hangs = false; this.pause = pause }
            val anna = Phone(this, world)
            val bob = Phone(this, world)
            anna.start()
            assertTrue(anna.syncer.sync())
            bob.groups.load()
            bob.groups.join(anna.group.invite())
            assertTrue(bob.syncer.sync())
            bob.groups.setMe(id, "b")
            bob.syncer.sync(); anna.syncer.sync()
            val old = anna.group.key

            // As in the apps: every change starts a sync by itself, also the removal.
            anna.groups.onLocalChange = { backgroundScope.launch { anna.syncer.sync() } }
            anna.dinner("e1")
            delay(500)
            assertTrue(anna.syncer.removeAccess(id, setOf(bob.group.device)))
            anna.dinner("e2")
            delay(60_000)
            anna.syncer.sync(); bob.syncer.sync(); bob.syncer.sync()

            assertNotEquals(old, anna.group.key)
            assertTrue(bob.group.lostAccess, "pause $pause")
            assertFalse(anna.group.lostAccess)
            for (relay in listOf(GOOD, SLOW)) {
                assertTrue(anna.sentTo(relay))
                // Somebody new gets everything from each relay alone.
                val cyril = Phone(this, World().apply { hangs = false; events.getValue(relay) += world.events.getValue(relay) })
                cyril.groups.load()
                cyril.groups.join(anna.group.invite())
                cyril.syncer.sync()
                assertTrue(cyril.group.operations.map { it.id }.containsAll(anna.group.operations.map { it.id }), "pause $pause, $relay")
            }
        }
    }
}
