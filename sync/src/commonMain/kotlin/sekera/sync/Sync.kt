package sekera.sync

import sekera.core.Operation
import sekera.core.readOperation

/** A failed connection, or an answer that makes no sense. */
public open class RelayException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The relay works, but does not want this event. */
public class RelayRefused(message: String) : RelayException(message)

public interface Relay {
    public val address: String

    /** Events of [author], newest first, created in the given range of seconds. A relay may return fewer than exist. */
    public suspend fun fetch(author: String, since: Long, until: Long): List<NostrEvent>

    /** True if the relay stored the event or already had it. */
    public suspend fun publish(event: NostrEvent): Boolean
}

/** One connection to a relay. Close it after use. */
public interface RelayConnection : Relay, AutoCloseable {
    /** Calls [onEvent] whenever one of [authors] publishes something. Returns only by failing. */
    public suspend fun listen(authors: Collection<String>, since: Long, onEvent: suspend (NostrEvent) -> Unit): Nothing
}

/** Connects in the background. Problems show up as [RelayException] on first use. */
public expect fun openRelay(address: String): RelayConnection

/** How far this phone has read on a relay. Times are in seconds. */
public data class Progress(val readUntil: Long = 0, val lastFullCheck: Long = 0)

/** What the sync needs to know about one group. */
public interface SyncStore {
    public suspend fun operations(group: String): List<SignedOperation>

    /** Stores verified operations. Those already known must have no effect. */
    public suspend fun receive(group: String, operations: List<SignedOperation>)

    /** IDs of operations that this relay is known to have. */
    public suspend fun delivered(group: String, relay: String): Set<String>

    /** Replaces everything known about this relay if [replace] is set. */
    public suspend fun setDelivered(group: String, relay: String, ids: Set<String>, replace: Boolean)

    public suspend fun progress(group: String, relay: String): Progress

    public suspend fun setProgress(group: String, relay: String, progress: Progress)
}

private const val HOUR = 3600L
private const val DAY = 24 * HOUR

/** Phones with a wrong clock and slow relays: always read this much again. */
private const val OVERLAP = 2 * DAY

/** How often to compare everything, in case a relay lost something. */
private const val FULL_CHECK = 7 * DAY

/**
 * Brings this phone and one relay to the same state: fetches what is new, then sends what the relay
 * does not have. That includes operations of other people that the relay has lost.
 */
public suspend fun syncWithRelay(group: String, groupKey: String, relay: Relay, store: SyncStore, now: Long) {
    val progress = store.progress(group, relay.address)
    val hasGaps = hasGaps(store.operations(group).mapNotNull { it.stored(group) })
    val age = now - progress.lastFullCheck
    val full = age !in 0..FULL_CHECK || (hasGaps && age > HOUR)
    val since = if (full) 0 else progress.readUntil - OVERLAP

    val events = fetchAll(relay, Nostr.publicKey(groupKey), since, now + DAY)
    val received = events.flatMap { unpack(it, groupKey) }.distinct()
    val known = store.operations(group).mapTo(mutableSetOf()) { it.id }
    val seen = received.filter { it.id in known || it.verified(group) != null }
    store.receive(group, seen.filter { it.id !in known })
    store.setDelivered(group, relay.address, seen.mapTo(mutableSetOf()) { it.id }, replace = full)

    val delivered = store.delivered(group, relay.address)
    val missing = store.operations(group).filter { it.id !in delivered }
    // One parcel at a time, so that an interruption loses little.
    for (event in pack(missing, groupKey, now)) {
        if (!relay.publish(event)) throw RelayRefused("${relay.address} refused an event")
        store.setDelivered(group, relay.address, unpack(event, groupKey).mapTo(mutableSetOf()) { it.id }, replace = false)
    }
    val newest = events.maxOfOrNull { it.createdAt } ?: 0
    store.setProgress(group, relay.address, Progress(maxOf(progress.readUntil, minOf(newest, now)), if (full) now else progress.lastFullCheck))
}

/** Relays limit the size of an answer, so ask again for older events until nothing new comes. */
private suspend fun fetchAll(relay: Relay, author: String, since: Long, until: Long): List<NostrEvent> {
    val all = mutableMapOf<String, NostrEvent>()
    var end = until
    while (true) {
        val page = relay.fetch(author, since, end).filter { it.id !in all }
        if (page.isEmpty()) return all.values.toList()
        page.associateByTo(all) { it.id }
        end = page.minOf { it.createdAt }
    }
}

/** True if some device's operations are not numbered 1, 2, 3 without a hole. */
public fun hasGaps(operations: List<Operation>): Boolean =
    operations.groupBy { it.device }.values.any { own -> own.maxOf { it.sequence } != own.size.toLong() }

/** Stored operations were verified when they arrived, so reading the text is enough. */
private fun SignedOperation.stored(group: String): Operation? = readOperation(id, text, group)
