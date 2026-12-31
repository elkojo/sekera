package sekera.sync

import sekera.core.Change
import sekera.core.GroupState
import sekera.core.Operation
import sekera.core.groupStateOf
import kotlin.random.Random

internal const val GROUP = "0123456789abcdef0123456789abcdef"

/** A relay in memory that can misbehave. */
internal class FakeRelay(override val address: String, private val random: Random = Random(1), private val pageSize: Int = 5) : Relay {
    val events = mutableListOf<NostrEvent>()
    var online = true
    var loseConnection = 0.0

    private fun connect() {
        if (!online || random.nextDouble() < loseConnection) throw RelayException("offline")
    }

    override suspend fun fetch(author: String, since: Long, until: Long): List<NostrEvent> {
        connect()
        val found = events.filter { it.pubkey == author && it.createdAt in since..until }.sortedByDescending { it.createdAt }.take(pageSize)
        return (found + found.filter { random.nextBoolean() }).shuffled(random)
    }

    override suspend fun publish(event: NostrEvent): Boolean {
        connect()
        if (events.none { it.id == event.id }) events += event
        connect() // the event may be stored although the answer is lost
        return true
    }

    fun lose(share: Double) = events.removeAll { random.nextDouble() < share }
}

/** One phone in the group, with its own memory. */
internal class Phone(var groupKey: String) : SyncStore {
    val deviceKey = Nostr.newSecretKey()
    val device = Nostr.publicKey(deviceKey)
    val stored = LinkedHashMap<String, SignedOperation>()
    private val deliveredTo = mutableMapOf<String, Set<String>>()
    private val progresses = mutableMapOf<String, Progress>()

    val operations: List<Operation> get() = stored.values.map { it.verified(GROUP)!! }
    val state: GroupState get() = groupStateOf(operations)

    fun change(vararg changes: Change) =
        SignedOperation.create(GROUP, operations, changes.toList(), deviceKey, 0).forEach { stored[it.id] = it }

    suspend fun sync(relays: List<Relay>, now: Long) {
        for (relay in relays) {
            try {
                syncWithRelay(GROUP, groupKey, relay, this, now)
            } catch (_: RelayException) {
                // the next attempt continues
            }
        }
        val access = accessAfter(operations, groupKey, deviceKey)
        if (access is Access.Moved && deliveredTo.values.any { access.operation in it }) {
            groupKey = access.key
            deliveredTo.clear()
            progresses.clear()
            sync(relays, now)
        }
    }

    override suspend fun operations(group: String) = stored.values.toList()
    override suspend fun receive(group: String, operations: List<SignedOperation>) = operations.forEach { stored[it.id] = it }
    override suspend fun delivered(group: String, relay: String) = deliveredTo[relay].orEmpty()
    override suspend fun setDelivered(group: String, relay: String, ids: Set<String>, replace: Boolean) {
        deliveredTo[relay] = if (replace) ids else deliveredTo[relay].orEmpty() + ids
    }
    override suspend fun progress(group: String, relay: String) = progresses[relay] ?: Progress()
    override suspend fun setProgress(group: String, relay: String, progress: Progress) { progresses[relay] = progress }
}
