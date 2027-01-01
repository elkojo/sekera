package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.GroupStore
import io.github.elkojo.sekera.StoredGroup
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import sekera.sync.Nostr
import sekera.sync.Progress
import sekera.sync.SignedOperation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class StorageException(message: String) : Exception(message)

/** One group as it is stored, as JSON. New fields need a default value, so that old data stays readable. */
@Serializable
private data class Record(
    val id: String, val me: String?, val key: String, val name: String, val relays: List<String>, val muted: Boolean = false,
    val operations: List<SignedOperation> = emptyList(),
    val delivered: Map<String, Set<String>> = emptyMap(),
    /** When each relay was read, and when it was compared completely. */
    val progress: Map<String, Pair<Long, Long>> = emptyMap(),
)

/**
 * Groups in the browser's database. Everything is in memory as well, and [flush] writes what changed.
 * Only one tab may use it at a time, see [whenAlone].
 */
class WebStore private constructor(private val db: dynamic, override val deviceKey: String, records: List<Record>) : GroupStore {
    private val records = records.associateByTo(LinkedHashMap()) { it.id }
    private val changed = mutableSetOf<String>()

    private fun update(group: String, change: Record.() -> Record) {
        val old = records[group] ?: return
        val new = old.change()
        if (new == old) return
        records[group] = new
        changed += group
    }

    override fun load() = records.values.map { StoredGroup(it.id, it.me, it.key, it.operations, it.name, it.relays, it.muted) }

    override fun add(groups: List<StoredGroup>) {
        for (group in groups) {
            if (group.id !in records) {
                records[group.id] = Record(group.id, group.me, group.key, group.name, group.relays, group.muted)
                changed += group.id
            }
            update(group.id) {
                val known = operations.mapTo(mutableSetOf()) { it.id }
                val new = group.operations.filter { known.add(it.id) }
                if (new.isEmpty()) this else copy(operations = operations + new)
            }
        }
    }

    override fun setMe(group: String, member: String) = update(group) { copy(me = member) }

    override fun setMuted(group: String, muted: Boolean) = update(group) { copy(muted = muted) }

    override fun setAccess(group: String, key: String, relays: List<String>) =
        update(group) { copy(key = key, relays = relays, delivered = emptyMap(), progress = emptyMap()) }

    override fun remove(group: String) {
        records.remove(group)
        changed += group
    }

    override fun delivered(group: String, relay: String?): Set<String> {
        val all = records[group]?.delivered.orEmpty()
        return if (relay == null) all.values.flatten().toSet() else all[relay].orEmpty()
    }

    override fun setDelivered(group: String, relay: String, ids: Set<String>, replace: Boolean) =
        update(group) { copy(delivered = delivered + (relay to if (replace) ids else delivered[relay].orEmpty() + ids)) }

    override fun progress(group: String, relay: String) = records[group]?.progress?.get(relay)?.let { Progress(it.first, it.second) } ?: Progress()

    override fun setProgress(group: String, relay: String, progress: Progress) =
        update(group) { copy(progress = this.progress + (relay to (progress.readUntil to progress.lastFullCheck))) }

    override suspend fun flush() {
        val ids = changed.toList()
        if (ids.isEmpty()) return
        write(db) { groups, _ -> for (id in ids) records[id]?.let { groups.put(Json.encodeToString(it), id) } ?: groups.delete(id) }
        changed -= ids.toSet()
    }

    companion object {
        /** Throws [StorageException] if the browser does not allow it. */
        suspend fun open(): WebStore {
            val factory = js("globalThis.indexedDB") ?: throw StorageException("no database")
            val request = try {
                factory.open("sekera", 1)
            } catch (e: Throwable) {
                throw StorageException("$e")
            }
            request.onupgradeneeded = {
                request.result.createObjectStore("groups")
                request.result.createObjectStore("device")
            }
            val db = result(request)
            val read = db.transaction(arrayOf("groups", "device"), "readonly")
            val texts = result(read.objectStore("groups").getAll()).unsafeCast<Array<String>>()
            val known = result(read.objectStore("device").get("key")) as String?
            val key = known ?: Nostr.newSecretKey().also { write(db) { _, device -> device.put(it, "key") } }
            return WebStore(db, key, texts.map { Json.decodeFromString<Record>(it) })
        }

        private suspend fun result(request: dynamic): dynamic = suspendCancellableCoroutine<dynamic> { next ->
            request.onsuccess = { next.resume(request.result) }
            request.onerror = { next.resumeWithException(StorageException("${request.error}")) }
        }

        /** Returns when the browser has written everything. */
        private suspend fun write(db: dynamic, work: (groups: dynamic, device: dynamic) -> Unit): Unit = suspendCancellableCoroutine { next ->
            try {
                val options = js("({ durability: 'strict' })")
                val transaction = db.transaction(arrayOf("groups", "device"), "readwrite", options)
                transaction.oncomplete = { next.resume(Unit) }
                transaction.onabort = { next.resumeWithException(StorageException("${transaction.error}")) }
                work(transaction.objectStore("groups"), transaction.objectStore("device"))
            } catch (e: Throwable) {
                if (next.isActive) next.resumeWithException(StorageException("$e"))
            }
        }
    }
}

/**
 * Runs [start] in only one tab at a time. Two tabs with the same device key would give their changes the same numbers.
 * [taken] is called if another tab has it, or takes it away later.
 */
fun whenAlone(takeOver: Boolean, taken: () -> Unit, start: () -> Unit) {
    val locks = js("globalThis.navigator.locks")
    if (locks == null) {
        start()
        return
    }
    val options = if (takeOver) js("({ steal: true })") else js("({ ifAvailable: true })")
    locks.request("sekera", options) { lock: dynamic ->
        if (lock == null) {
            taken()
            null
        } else {
            start()
            js("new Promise(function () {})") // held until the tab is closed
        }
    }.catch { _: dynamic -> taken() }
}
