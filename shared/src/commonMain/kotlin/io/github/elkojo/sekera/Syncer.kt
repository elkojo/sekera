package io.github.elkojo.sekera

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import sekera.core.Change
import sekera.sync.NostrEvent
import sekera.sync.RelayConnection
import sekera.sync.RelayException
import sekera.sync.RelayRefused
import sekera.sync.openRelay
import sekera.sync.syncWithRelay
import sekera.sync.unpack

/** Well-behaved in the relay test, see docs/Relay_Test_R00.md. */
val DEFAULT_RELAYS = listOf("wss://nos.lol", "wss://relay.primal.net", "wss://offchain.pub", "wss://nostr.mom")

/** The result of the last sync of a group. */
data class SyncStatus(val time: Long, val working: Set<String>, val failed: Set<String>)

/** Exchanges changes with the relays. */
class Syncer(
    private val groups: Groups,
    scope: CoroutineScope,
    /** Something that identifies the current network, or null while there is none. */
    network: Flow<Any?> = flowOf(Unit),
    private val now: () -> Long = ::currentTime,
    private val connect: (String) -> RelayConnection = ::openRelay,
) {
    /** Guards [inUse] and [queues]. */
    private val keys = Mutex()
    /** How many syncs use the key of a group right now. */
    private val inUse = mutableMapOf<String, Int>()
    private val queues = mutableMapOf<String, Queue>()
    private val latest = MutableStateFlow<Map<String, SyncStatus>>(emptyMap())
    val status: StateFlow<Map<String, SyncStatus>> = latest.asStateFlow()

    private fun shared() = groups.all.value.orEmpty().values.filter { it.shared && !it.lostAccess }

    /** Syncs [only] these groups, or all. False if some group reached no relay at all. */
    suspend fun sync(only: Set<String>? = null): Boolean {
        groups.all.filterNotNull().first()
        var ids = shared().map { it.id }.filter { only == null || it in only }.toSet()
        val wanted = ids
        val reached = mutableSetOf<String>()
        // Again for groups with a new key, or where this phone introduced itself.
        repeat(3) {
            if (ids.isEmpty()) return@repeat
            reached -= ids
            val moved = keepingKeys(ids) { reached += exchange(ids) }
            ids = ids.filterTo(mutableSetOf()) { id ->
                val group = groups.all.value?.get(id)
                val newPhone = group != null && group.currency != null && group.device !in group.state.devices
                if (newPhone) groups.announcePhone(id)
                id in moved || newPhone
            }
        }
        return reached.containsAll(wanted)
    }

    /**
     * No group gets a new key while [work] runs, otherwise something sent with the old key would count as sent with
     * the new one. Syncs can overlap, so the last one to finish moves the group. Returns the groups that it moved.
     */
    private suspend fun keepingKeys(ids: Set<String>, work: suspend () -> Unit): Set<String> {
        keys.withLock { for (id in ids) inUse[id] = (inUse[id] ?: 0) + 1 }
        var finished = false
        val moved = mutableSetOf<String>()
        try {
            work()
            finished = true
        } finally {
            withContext(NonCancellable) {
                keys.withLock {
                    for (id in ids) {
                        val others = inUse.getValue(id) - 1
                        if (others > 0) inUse[id] = others else inUse -= id
                        if (finished && others == 0 && groups.followKeyChange(id)) moved += id
                    }
                }
            }
        }
        return moved
    }

    /** Syncs with the same relay wait for each other. Each relay has its own queue, so that one that hangs delays no other. */
    private class Queue {
        val running = Mutex()
        val started = MutableStateFlow(0)
        var last: Attempt? = null
    }

    /** What came out for each group. */
    private class Attempt(val number: Int, val worked: Map<String, Boolean>)

    private suspend fun queue(address: String) = keys.withLock { queues.getOrPut(address) { Queue() } }

    private suspend fun exchange(address: String, ids: Set<String>): Map<String, Boolean> {
        val queue = queue(address)
        val before = queue.started.value
        return queue.running.withLock {
            // An attempt that began while this one waited has sent everything already, or found out that the relay does not answer.
            queue.last?.takeIf { it.number > before && it.worked.keys.containsAll(ids) }?.let { return@withLock it.worked.filterKeys(ids::contains) }
            val number = ++queue.started.value
            val worked = ids.associateWithTo(mutableMapOf()) { false }
            try {
                connect(address).use { relay ->
                    for (group in shared().filter { it.id in ids }) {
                        try {
                            syncWithRelay(group.id, group.key, relay, groups, now() / 1000)
                            worked[group.id] = true
                        } catch (_: RelayRefused) {
                            // The other groups may still work.
                        }
                    }
                }
            } catch (_: RelayException) {
                // Shown in the status. The next sync tries again.
            }
            queue.last = Attempt(number, worked)
            worked
        }
    }

    /** Returns the groups that reached a relay. */
    private suspend fun exchange(ids: Set<String>): Set<String> {
        val byRelay = shared().filter { it.id in ids }.flatMap { group -> group.relays.map { it to group.id } }.groupBy({ it.first }, { it.second })
        val results = coroutineScope {
            byRelay.map { (address, members) -> async { exchange(address, members.toSet()).map { (id, worked) -> Triple(id, address, worked) } } }.awaitAll().flatten()
        }
        val time = now()
        latest.update { old ->
            old + ids.associateWith { id ->
                val (working, failed) = results.filter { it.first == id }.partition { it.third }
                SyncStatus(time, working.map { it.second }.toSet(), failed.map { it.second }.toSet())
            }
        }
        return results.filter { it.third }.map { it.first }.toSet()
    }

    /** While somebody collects this, changes arrive within seconds. It never emits anything. */
    val live: Flow<Unit> = flow<Unit> {
        val connections = groups.all.filterNotNull()
            .map { shared().flatMap { group -> group.relays.map { it to group.publicKey } }.groupBy({ it.first }, { it.second }) }
        combine(connections, network.distinctUntilChanged(), ::Pair)
            .distinctUntilChanged()
            .collectLatest { (byRelay, network) ->
                if (network != null) coroutineScope {
                    // Fetches what came while nobody listened.
                    launch { sync() }
                    for ((address, authors) in byRelay) launch { listen(address, authors) }
                }
            }
    }.shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000))

    private suspend fun listen(address: String, authors: List<String>) {
        var pause = 2_000L
        while (true) {
            val start = now()
            try {
                // Some overlap covers the time between the last sync and now.
                connect(address).use { it.listen(authors, start / 1000 - 600) { event -> receive(address, event) } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: RelayException) {
                if (now() - start > 60_000) pause = 2_000
            }
            delay(pause)
            pause = minOf(pause * 2, 120_000)
        }
    }

    private suspend fun receive(address: String, event: NostrEvent) {
        val group = shared().find { it.publicKey == event.pubkey } ?: return
        val known = group.operations.mapTo(mutableSetOf()) { it.id }
        val seen = unpack(event, group.key).filter { it.id in known || it.verified(group.id) != null }
        val new = seen.filter { it.id !in known }
        groups.receive(group.id, new)
        groups.setDelivered(group.id, address, seen.mapTo(mutableSetOf()) { it.id }, replace = false)
        if (new.any { it.verified(group.id)?.change is Change.ChangeKey }) sync(setOf(group.id))
    }

    /** Takes the access of [devices] away. Needs a connection, so that everybody hears of it. False if there was none. */
    suspend fun removeAccess(group: String, devices: Set<String>): Boolean {
        if (!sync(setOf(group))) return false
        groups.removeAccess(group, devices)
        return sync(setOf(group))
    }
}
