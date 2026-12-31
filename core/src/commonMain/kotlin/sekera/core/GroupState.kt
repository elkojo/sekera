package sekera.core

/** One step in the history of an entry. */
public data class Version(
    val operation: String,
    val device: String,
    val time: Long,
    /** Null if this step deleted the entry. */
    val entry: Entry?,
    /** The author had not seen the previous version. Its changes may have been overwritten. */
    val conflict: Boolean,
)

public data class GroupState(
    val name: String,
    /** Null until the operation that creates the group has arrived. */
    val currency: Currency?,
    val members: Map<String, Member>,
    /** Entries that count towards the balances. */
    val entries: Map<String, Entry>,
    /** Entries that cannot be counted yet, because a member or the group's currency does not match. */
    val incomplete: Map<String, Entry>,
    /** All versions of every entry, oldest first. Includes deleted entries. */
    val history: Map<String, List<Version>>,
    /** Every device that ever changed something, with the member it belongs to, if known. */
    val devices: Map<String, String?>,
    /** Empty until somebody shares the group. */
    val relays: List<String>,
    /** The list before [relays]. Members who have not heard of the new list still use it. */
    val formerRelays: List<String>,
    /** Some changes were made by a newer version of the app. */
    val needsUpdate: Boolean,
)

/**
 * Calculates the state of a group. The result depends only on the set of operations: their order
 * and duplicates make no difference, so all phones with the same operations agree.
 */
public fun groupStateOf(operations: Iterable<Operation>): GroupState {
    var name = ""
    var currency: Currency? = null
    var needsUpdate = false
    var relays = emptyList<String>()
    var formerRelays = emptyList<String>()
    val devices = mutableMapOf<String, String?>()
    val members = mutableMapOf<String, Member>()
    val history = mutableMapOf<String, MutableList<Version>>()

    fun addVersion(operation: Operation, entryId: String, entry: Entry?, basedOn: String?) {
        val versions = history.getOrPut(entryId) { mutableListOf() }
        val conflict = basedOn != versions.lastOrNull()?.operation
        versions += Version(operation.id, operation.device, operation.time, entry, conflict)
    }

    for (operation in operations.distinctBy { it.id }.sortedWith(compareBy({ it.clock }, { it.id }))) {
        if (operation.device !in devices) devices[operation.device] = null
        when (val change = operation.change) {
            is Change.SetGroup -> {
                name = change.name
                // Entries store amounts in the group's currency, so it is fixed from the first entry on.
                if (history.isEmpty()) currency = Currency.of(change.currency) ?: currency
            }
            is Change.SetMember -> if (change.member.weight in 1..MAX_AMOUNT) members[change.member.id] = change.member
            is Change.SetEntry ->
                if (change.entry.isWellFormed()) addVersion(operation, change.entry.id, change.entry, change.basedOn)
            is Change.DeleteEntry -> addVersion(operation, change.entryId, null, change.basedOn)
            is Change.SetPhone -> devices[operation.device] = change.member
            is Change.SetRelays -> if (change.relays != relays) {
                formerRelays = relays
                relays = change.relays
            }
            is Change.ChangeKey -> Unit // handled by the sync layer
            is Change.Unknown -> needsUpdate = true
        }
    }

    val current = history.mapNotNull { (id, versions) -> versions.last().entry?.let { id to it } }
    val (complete, incomplete) = current.partition { (_, entry) ->
        val valueIn = entry.conversion?.to ?: entry.currency
        valueIn == currency?.code && (entry.paidBy + entry.splitBetween).all { it.member in members }
    }
    return GroupState(name, currency, members, complete.toMap(), incomplete.toMap(), history, devices, relays, formerRelays, needsUpdate)
}
