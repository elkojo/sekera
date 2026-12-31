package sekera.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import sekera.core.Change
import sekera.core.Operation
import sekera.core.operationText
import sekera.core.readOperation

/** An operation in the form that is stored and sent: its exact text, signed by the device that made it. */
@Serializable
public data class SignedOperation(val text: String, val signature: String) {
    public val id: String by lazy { Nostr.hash(text) }

    internal val size: Int by lazy { text.encodeToByteArray().size }

    /** The operation, or null if anything about it is wrong. */
    public fun verified(group: String): Operation? {
        if (size > MAX_SIZE) return null
        val operation = readOperation(id, text, group) ?: return null
        return operation.takeIf { Nostr.verify(signature, id, it.device) }
    }

    public companion object {
        /** In bytes. Keeps every operation below the size limits of encryption and relays. */
        public const val MAX_SIZE: Int = 20_000

        /** Creates operations that follow after [known], the operations of the group so far. */
        public fun create(group: String, known: List<Operation>, changes: List<Change>, deviceKey: String, time: Long): List<SignedOperation> {
            val device = Nostr.publicKey(deviceKey)
            val clock = known.maxOfOrNull { it.clock } ?: 0
            val sequence = known.filter { it.device == device }.maxOfOrNull { it.sequence } ?: 0
            return changes.mapIndexed { index, change ->
                val text = operationText(group, device, sequence + index + 1, clock + index + 1, time, change)
                SignedOperation(text, Nostr.sign(Nostr.hash(text), deviceKey)).also { require(it.size <= MAX_SIZE) { "Too long" } }
            }
        }
    }
}

@Serializable
private data class Parcel(val operations: List<SignedOperation>)

internal val json: Json = Json { ignoreUnknownKeys = true }

/** Encrypts operations with the group's key and packs them into as few events as is reasonable. */
public fun pack(operations: List<SignedOperation>, groupKey: String, createdAt: Long): List<NostrEvent> {
    val parcels = mutableListOf<MutableList<SignedOperation>>()
    var size = 0
    for (operation in operations) {
        if (parcels.isEmpty() || size + operation.size > SignedOperation.MAX_SIZE) {
            parcels += mutableListOf<SignedOperation>()
            size = 0
        }
        parcels.last() += operation
        size += operation.size
    }
    return parcels.map { Nostr.event(Nostr.encrypt(json.encodeToString(Parcel(it)), groupKey, Nostr.publicKey(groupKey)), groupKey, createdAt) }
}

/** The operations in an event, not verified yet. Empty if it is not from this group. */
public fun unpack(event: NostrEvent, groupKey: String): List<SignedOperation> {
    val group = Nostr.publicKey(groupKey)
    if (event.pubkey != group) return emptyList()
    val text = Nostr.decrypt(event.content, groupKey, group) ?: return emptyList()
    return decodeOrNull<Parcel>(text)?.operations.orEmpty()
}

internal inline fun <reified T> decodeOrNull(text: String): T? =
    try {
        json.decodeFromString<T>(text)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
