package io.github.elkojo.sekera

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import sekera.core.Change
import sekera.core.GroupState
import sekera.core.Operation
import sekera.core.balances
import sekera.core.groupStateOf
import sekera.core.operationText
import sekera.core.readOperation

class Group(val id: String, val me: String?, val operations: List<Operation>) {
    val state: GroupState = groupStateOf(operations)
    val balances: Map<String, Long> = state.balances()
    val currency get() = state.currency
    val activeMembers = state.members.values.filter { it.active }.sortedBy { it.name.lowercase() }
    val lastChange = operations.maxOfOrNull { it.time } ?: 0

    fun nameOf(member: String) = state.members[member]?.name ?: "?"
}

/** All groups on this phone. The only place that changes them. */
class Groups(private val store: Store, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val writing = Mutex()
    private val current = MutableStateFlow<Map<String, Group>?>(null)

    /** Null until loaded. */
    val all: StateFlow<Map<String, Group>?> = current.asStateFlow()

    suspend fun load() = write { }

    /** Records [changes] as new operations. Creates the group if it does not exist yet. */
    suspend fun change(group: String, changes: List<Change>, me: String? = null) = write {
        val known = current.value?.get(group)?.operations.orEmpty()
        val clock = known.maxOfOrNull { it.clock } ?: 0
        val sequence = known.filter { it.device == store.device }.maxOfOrNull { it.sequence } ?: 0
        val now = System.currentTimeMillis()
        val operations = changes.mapIndexed { index, change ->
            val text = operationText(group, store.device, sequence + index + 1, clock + index + 1, now, change)
            StoredOperation(hashOf(text), text)
        }
        store.add(listOf(StoredGroup(group, me, operations)))
    }

    suspend fun setMe(group: String, member: String?) = write { store.setMe(group, member) }

    suspend fun remove(group: String) = write { store.remove(group) }

    suspend fun export(): List<StoredGroup> = withContext(io) { store.load() }

    /** Adds groups from a backup to what is already here. Throws if anything in it is damaged. */
    suspend fun import(groups: List<StoredGroup>) = write {
        for (group in groups) {
            for (operation in group.operations) {
                require(hashOf(operation.text) == operation.id && readOperation(operation.id, operation.text, group.id) != null)
            }
        }
        store.add(groups)
    }

    private suspend fun write(work: () -> Unit) = withContext(io) {
        writing.withLock {
            work()
            current.value = store.load().associate { group ->
                group.id to Group(group.id, group.me, group.operations.mapNotNull { readOperation(it.id, it.text, group.id) })
            }
        }
    }
}
