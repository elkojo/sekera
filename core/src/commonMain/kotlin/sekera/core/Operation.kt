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

    /** Made by a newer version of the app. Kept, but not understood. */
    @Serializable
    @SerialName("unknown")
    public data class Unknown(val type: String) : Change
}
