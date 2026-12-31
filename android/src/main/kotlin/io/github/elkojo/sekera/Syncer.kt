package io.github.elkojo.sekera

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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
import sekera.core.Change
import sekera.sync.NostrEvent
import sekera.sync.RelayConnection
import sekera.sync.RelayException
import sekera.sync.RelayRefused
import sekera.sync.WebRelay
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
    private val now: () -> Long = System::currentTimeMillis,
    private val connect: (String) -> RelayConnection = WebRelay::open,
) {
    private val running = Mutex()
    private val latest = MutableStateFlow<Map<String, SyncStatus>>(emptyMap())
    val status: StateFlow<Map<String, SyncStatus>> = latest.asStateFlow()

    private fun shared() = groups.all.value.orEmpty().values.filter { it.shared && !it.lostAccess }

    /** Syncs [only] these groups, or all. False if some group reached no relay at all. */
    suspend fun sync(only: Set<String>? = null): Boolean = running.withLock {
        groups.all.filterNotNull().first()
        var ids = shared().map { it.id }.filter { only == null || it in only }.toSet()
        val wanted = ids
        // Again for groups with a new key, or where this phone introduced itself.
        repeat(3) {
            if (ids.isEmpty()) return@repeat
            exchange(ids)
            ids = ids.filterTo(mutableSetOf()) { id ->
                val moved = groups.followKeyChange(id)
                val group = groups.all.value?.get(id)
                val newPhone = group != null && group.currency != null && group.device !in group.state.devices
                if (newPhone) groups.announcePhone(id)
                moved || newPhone
            }
        }
        wanted.all { latest.value[it]?.working?.isNotEmpty() == true }
    }

    private suspend fun exchange(ids: Set<String>) {
        val byRelay = shared().filter { it.id in ids }.flatMap { group -> group.relays.map { it to group } }.groupBy({ it.first }, { it.second })
        val results = MutableStateFlow<Map<Pair<String, String>, Boolean>>(emptyMap())
        coroutineScope {
            for ((address, members) in byRelay) launch {
                for (group in members) results.update { it + ((group.id to address) to false) }
                try {
                    connect(address).use { relay ->
                        for (group in members) {
                            try {
                                syncWithRelay(group.id, group.key, relay, groups, now() / 1000)
                                results.update { it + ((group.id to address) to true) }
                            } catch (_: RelayRefused) {
                                // The other groups may still work.
                            }
                        }
                    }
                } catch (_: RelayException) {
                    // Shown in the status. The next sync tries again.
                }
            }
        }
        val time = now()
        latest.update { old ->
            old + ids.associateWith { id ->
                val own = results.value.filterKeys { it.first == id }
                SyncStatus(time, own.filterValues { it }.keys.map { it.second }.toSet(), own.filterValues { !it }.keys.map { it.second }.toSet())
            }
        }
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
