package io.github.elkojo.sekera

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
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
import sekera.core.readOperation
import sekera.sync.Access
import sekera.sync.Invite
import sekera.sync.Nostr
import sekera.sync.Progress
import sekera.sync.SignedOperation
import sekera.sync.SyncStore
import sekera.sync.UpdateFile
import sekera.sync.accessAfter
import sekera.sync.changeKey
import sekera.sync.isRelayAddress
import sekera.sync.unpack

private const val MAX_RELAYS = 20

class Group(stored: StoredGroup, val device: String) {
    val id = stored.id
    val me = stored.me
    val key = stored.key
    val muted = stored.muted
    val publicKey: String by lazy { Nostr.publicKey(key) }
    val operations: List<Operation> = stored.operations.mapNotNull { readOperation(it.id, it.text, id) }
    val state: GroupState = groupStateOf(operations)
    val name = state.name.ifEmpty { stored.name }
    val balances: Map<String, Long> = state.balances()
    val currency get() = state.currency
    val activeMembers = state.members.values.filter { it.active }.sortedBy { it.name.lowercase() }
    val lastChange = operations.maxOfOrNull { it.time } ?: 0

    /** Where to send and fetch. Empty if the group is not shared. */
    val relays: List<String> = (state.relays + state.formerRelays).ifEmpty { stored.relays }.filter(::isRelayAddress).distinct().take(MAX_RELAYS)
    val shared get() = relays.isNotEmpty()

    /** Somebody removed this phone from the group. It keeps what it has, but gets nothing new. */
    val lostAccess = operations.any { it.change.let { c -> c is Change.ChangeKey && c.previous == publicKey && device !in c.secrets } } &&
        operations.none { it.change.let { c -> c is Change.ChangeKey && c.previous == publicKey && device in c.secrets } }

    /** The user of this phone has to say who they are before changing anything. Otherwise the others would not know who it was. */
    val mustSayWho get() = shared && !lostAccess && currency != null && me == null

    fun nameOf(member: String) = state.members[member]?.name ?: "?"

    /** Null if the user of that phone has not said who they are. */
    fun authorOf(device: String): String? = state.devices[device]?.let { state.members[it]?.name }

    fun invite() = Invite(id, key, state.relays.filter(::isRelayAddress).take(MAX_RELAYS).ifEmpty { relays }, name)
}

/** All groups on this device. The only place that changes them. */
class Groups(private val store: GroupStore, private val io: CoroutineDispatcher = Dispatchers.Default) : SyncStore {
    private val writing = Mutex()
    private val current = MutableStateFlow<Map<String, Group>?>(null)

    /** Null until loaded. */
    val all: StateFlow<Map<String, Group>?> = current.asStateFlow()

    /** Called after this phone changed something that others should get. */
    var onLocalChange: () -> Unit = {}

    /** Called after changes of other people arrived in a group that was already known. */
    var onNews: (Group, List<News>) -> Unit = { _, _ -> }

    suspend fun load() = write { }

    /**
     * Records [changes] as new operations. Creates the group if it does not exist yet. [me] is the member who uses
     * this phone, if that is new. It is recorded together with the changes, so that the others never see them without a name.
     */
    suspend fun change(group: String, changes: List<Change>, me: String? = null) {
        write {
            if (me != null) store.setMe(group, me)
            record(group, me) { changes }
        }
        onLocalChange()
    }

    private fun record(id: String, me: String? = null, announce: Boolean = false, changes: (Group?) -> List<Change>) {
        val group = current.value?.get(id)
        val user = me ?: group?.me
        // Tell the others whose phone this is, once the members exist.
        val phone = listOf(Change.SetPhone(user)).filter { announce || user != group?.state?.devices?.get(group.device) }
        val operations = SignedOperation.create(id, group?.operations.orEmpty(), changes(group) + phone, store.deviceKey, currentTime())
        store.add(listOf(StoredGroup(id, user, group?.key ?: Nostr.newSecretKey(), operations)))
    }

    suspend fun setMe(group: String, member: String) = change(group, emptyList(), member)

    suspend fun setMuted(group: String, muted: Boolean) = write { store.setMuted(group, muted) }

    suspend fun remove(group: String) = write { store.remove(group) }

    /** Adds the group of an [invite]. Its content follows with the next sync. */
    suspend fun join(invite: Invite) {
        write {
            val existing = current.value?.get(invite.group)
            when {
                existing == null -> store.add(listOf(StoredGroup(invite.group, null, invite.key, emptyList(), invite.name, invite.relays)))
                // A working key is never replaced: the invite could be old, or a trick of somebody who was removed.
                existing.lostAccess || !existing.shared -> store.setAccess(invite.group, invite.key, invite.relays)
            }
        }
        onLocalChange()
    }

    /** Lets the others see that this phone takes part. Without that it would lose access when the key changes. */
    suspend fun announcePhone(group: String) = write {
        val known = current.value?.get(group)
        if (known != null && known.currency != null && known.device !in known.state.devices) record(group, announce = true) { emptyList() }
    }

    /** Gives a new key to all phones except [devices]. */
    suspend fun removeAccess(group: String, devices: Set<String>) {
        write { record(group) { listOf(changeKey(it!!.key, store.deviceKey, it.state.devices.keys - devices)) } }
        onLocalChange()
    }

    /** Moves to the new key if somebody changed it and a relay already knows. True if there is a new key. */
    suspend fun followKeyChange(group: String): Boolean {
        var moved = false
        write {
            val known = current.value?.get(group) ?: return@write
            val access = accessAfter(known.operations, known.key, store.deviceKey)
            if (access is Access.Moved && access.operation in store.delivered(group)) {
                store.setAccess(group, access.key, known.relays)
                moved = true
            }
        }
        return moved
    }

    suspend fun updateFile(group: String): String = withContext(io) {
        val stored = store.load().single { it.id == group }
        UpdateFile.write(stored.operations, stored.key, currentTime() / 1000)
    }

    /** Adds what is new in an update file. Returns the groups it belongs to: none if this phone cannot read it. */
    suspend fun readUpdateFile(text: String): List<Group> {
        val events = withContext(io) { UpdateFile.read(text) }.orEmpty()
        val groups = current.value.orEmpty().values.filter { group -> events.any { it.pubkey == group.publicKey } }
        for (group in groups) {
            receive(group.id, withContext(io) { events.flatMap { unpack(it, group.key) }.filter { it.verified(group.id) != null } })
        }
        if (groups.isNotEmpty()) onLocalChange()
        return groups
    }

    suspend fun export(): List<StoredGroup> = withContext(io) { store.load() }

    /** Adds groups from a backup to what is already here. Throws if anything in it is damaged. */
    suspend fun import(groups: List<BackupGroup>) {
        write {
            val new = groups.mapNotNull { group ->
                when (group) {
                    is BackupGroup.Signed -> group.group.also { g ->
                        Nostr.publicKey(g.key) // throws if it is not a key
                        require(g.operations.all { it.verified(g.id) != null })
                    }
                    is BackupGroup.Unsigned -> {
                        require(group.texts.all { (id, text) -> Nostr.hash(text) == id && readOperation(id, text, group.id) != null })
                        // If the group is here, it was converted already and contains everything.
                        if (group.id in current.value.orEmpty()) null
                        else StoredGroup(group.id, group.me, Nostr.newSecretKey(), signAgain(group.id, group.texts, store.deviceKey))
                    }
                }
            }
            store.add(new)
        }
        onLocalChange()
    }

    private suspend fun write(work: () -> Unit) = withContext(io) {
        writing.withLock {
            work()
            store.flush()
            val device = Nostr.publicKey(store.deviceKey)
            current.value = store.load().associate { it.id to Group(it, device) }
        }
    }

    // What the sync needs

    override suspend fun operations(group: String) = withContext(io) { store.load().find { it.id == group }?.operations.orEmpty() }

    /** Cannot be interrupted: what is stored but not announced would never be announced, because the next sync knows it already. */
    override suspend fun receive(group: String, operations: List<SignedOperation>): Unit = withContext(NonCancellable) {
        if (operations.isEmpty()) return@withContext
        var before: Group? = null
        write {
            before = current.value?.get(group)
            // The user may have removed the group in the meantime.
            before?.let { store.add(listOf(StoredGroup(group, it.me, it.key, operations))) }
        }
        val old = before ?: return@withContext
        val new = current.value?.get(group) ?: return@withContext
        if (old.currency == null) return@withContext // just joined
        val news = newsBetween(old, new)
        if (news.isNotEmpty() && !new.muted) onNews(new, news)
    }

    override suspend fun delivered(group: String, relay: String) = withContext(io) { store.delivered(group, relay) }

    override suspend fun setDelivered(group: String, relay: String, ids: Set<String>, replace: Boolean) =
        ifStillHere(group) { store.setDelivered(group, relay, ids, replace) }

    override suspend fun progress(group: String, relay: String) = withContext(io) { store.progress(group, relay) }

    override suspend fun setProgress(group: String, relay: String, progress: Progress) =
        ifStillHere(group) { store.setProgress(group, relay, progress) }

    private suspend fun ifStillHere(group: String, work: () -> Unit) = withContext(io) {
        writing.withLock {
            if (group in current.value.orEmpty()) {
                work()
                store.flush()
            }
        }
    }
}
