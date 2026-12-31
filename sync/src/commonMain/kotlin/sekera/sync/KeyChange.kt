package sekera.sync

import sekera.core.Change
import sekera.core.Operation

public sealed interface Access {
    /** Nothing has changed. */
    public data object Same : Access

    /** The group moved on to [key]. [operation] announced it. */
    public data class Moved(val key: String, val operation: String) : Access

    /** The group moved on without this device. */
    public data object Lost : Access
}

/** Creates the change that gives a new key to [remaining] devices only. */
public fun changeKey(groupKey: String, deviceKey: String, remaining: Set<String>): Change.ChangeKey {
    val next = Nostr.newSecretKey()
    val devices = remaining + Nostr.publicKey(deviceKey)
    return Change.ChangeKey(Nostr.publicKey(groupKey), Nostr.publicKey(next), devices.associateWith { Nostr.encrypt(next, deviceKey, it) })
}

/** Looks for a change of the current [groupKey]. If several people changed it at once, all devices choose the same one. */
public fun accessAfter(operations: List<Operation>, groupKey: String, deviceKey: String): Access {
    val current = Nostr.publicKey(groupKey)
    val device = Nostr.publicKey(deviceKey)
    val changes = operations.filter { (it.change as? Change.ChangeKey)?.previous == current }.sortedBy { it.id }
    for (operation in changes) {
        val change = operation.change as Change.ChangeKey
        val key = change.secrets[device]?.let { Nostr.decrypt(it, deviceKey, operation.device) } ?: continue
        if (runCatching { Nostr.publicKey(key) }.getOrNull() == change.next) return Access.Moved(key, operation.id)
    }
    return if (changes.isEmpty()) Access.Same else Access.Lost
}
