package sekera.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Far more changes than any group can have. Without a limit, one bad clock could block all later changes. */
private const val MAX_CLOCK = 1_000_000_000_000

/** Raise this when older versions of the app would misunderstand new operations. */
private const val FORMAT = 1

@Serializable
private data class Header(val format: Int, val group: String, val device: String, val sequence: Long, val clock: Long, val time: Long)

@Serializable
private data class Body(val change: Change)

@Serializable
private data class Content(
    val format: Int, val group: String, val device: String, val sequence: Long, val clock: Long, val time: Long, val change: Change,
)

private val json = Json { ignoreUnknownKeys = true }

/**
 * The text form of an operation. The operation's ID is the hash of exactly this text, so the text
 * itself is what gets stored and sent. Never write it again from a decoded operation.
 */
public fun operationText(group: String, device: String, sequence: Long, clock: Long, time: Long, change: Change): String =
    json.encodeToString(Content(FORMAT, group, device, sequence, clock, time, change))

/**
 * Reads an operation of [group]. Null if the text is damaged or belongs to another group.
 * A change that this version cannot read becomes [Change.Unknown].
 */
public fun readOperation(id: String, text: String, group: String): Operation? {
    val header = decodeOrNull<Header>(text) ?: return null
    if (header.group != group || header.sequence !in 1..MAX_CLOCK || header.clock !in 1..MAX_CLOCK) return null
    val change = if (header.format == FORMAT) decodeOrNull<Body>(text)?.change else null
    return Operation(id, header.device, header.sequence, header.clock, header.time, change ?: Change.Unknown("format ${header.format}"))
}

private inline fun <reified T> decodeOrNull(text: String): T? =
    try {
        json.decodeFromString<T>(text)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
