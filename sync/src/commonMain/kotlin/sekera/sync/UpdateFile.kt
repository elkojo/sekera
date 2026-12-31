package sekera.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * A file with the same encrypted events that go to relays. It can travel through any messenger, and
 * only members of the group can read it.
 */
public object UpdateFile {
    @Serializable
    private data class Content(val sekera: Int, val events: List<JsonObject>)

    public fun write(operations: List<SignedOperation>, groupKey: String, createdAt: Long): String =
        json.encodeToString(Content(1, pack(operations, groupKey, createdAt).map { json.decodeFromString<JsonObject>(it.json) }))

    /** The events in the file, or null if it is not an update file. */
    public fun read(text: String): List<NostrEvent>? =
        decodeOrNull<Content>(text)?.takeIf { it.sekera == 1 }?.events?.mapNotNull { Nostr.readEvent(it.toString()) }
}
