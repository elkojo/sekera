package sekera.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One change to a group. Operations are never changed or removed, and the group's state is
 * calculated from all of them.
 *
 * The sync layer checks the signature, and that [id] is the hash of the content, before an
 * operation gets here. Two operations with the same ID are therefore identical.
 */
public data class Operation(
    val id: String,
    /** Public key of the device that made the change. */
    val device: String,
    /** Counts the operations of this device: 1, 2, 3. A gap means that something is missing. */
    val sequence: Long,
    /** Lamport clock: one more than the highest clock the device had seen. */
    val clock: Long,
    /** When it happened according to the device, in milliseconds since 1970. For display only. */
    val time: Long,
    val change: Change,
)

@Serializable
public sealed interface Change {
    @Serializable
    @SerialName("setGroup")
    public data class SetGroup(val name: String, val currency: String) : Change

    @Serializable
    @SerialName("setMember")
    public data class SetMember(val member: Member) : Change

    /** Creates, edits or restores an entry. [basedOn] is the operation that the author saw as the latest. */
    @Serializable
    @SerialName("setEntry")
    public data class SetEntry(val entry: Entry, val basedOn: String? = null) : Change

    @Serializable
    @SerialName("deleteEntry")
    public data class DeleteEntry(val entryId: String, val basedOn: String) : Change

    /** The device that made this operation belongs to [member]. Null if its user has not said who they are. */
    @Serializable
    @SerialName("setPhone")
    public data class SetPhone(val member: String?) : Change

    /** The relays through which the group is shared from now on. */
    @Serializable
    @SerialName("setRelays")
    public data class SetRelays(val relays: List<String>) : Change

    /**
     * Moves the group from the key pair with public key [previous] to a new one. Devices that are not
     * in [secrets] lose access to everything that comes later.
     */
    @Serializable
    @SerialName("changeKey")
    public data class ChangeKey(
        val previous: String,
        val next: String,
        /** The new secret key for each remaining device, encrypted for that device by the author. */
        val secrets: Map<String, String>,
    ) : Change

    /** Made by a newer version of the app. Kept, but not understood. */
    @Serializable
    @SerialName("unknown")
    public data class Unknown(val type: String) : Change
}
