package sekera.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64

/** Everything that somebody needs to join a group. Whoever has it can read and change the group. */
@Serializable
public data class Invite(
    @SerialName("g") val group: String,
    @SerialName("k") val key: String,
    @SerialName("r") val relays: List<String>,
    @SerialName("n") val name: String,
) {
    /** Browsers never send the part after # to the web server. */
    public fun link(page: String): String = page + "#" + base64.encode(json.encodeToString(this).encodeToByteArray())

    public companion object {
        private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

        /** Finds an invite in a link, or in a message that contains one. */
        public fun read(text: String): Invite? {
            val data = Regex("#([A-Za-z0-9_-]{40,8000})").find(text)?.groupValues?.get(1) ?: return null
            val decoded = try {
                base64.decode(data).decodeToString()
            } catch (_: IllegalArgumentException) {
                return null
            }
            return decodeOrNull<Invite>(decoded)?.takeIf { it.isValid() }
        }
    }

    private fun isValid(): Boolean = Regex("[0-9a-f]{32}").matches(group) && Regex("[0-9a-f]{64}").matches(key) &&
        relays.size in 1..20 && relays.all(::isRelayAddress) && runCatching { Nostr.publicKey(key) }.isSuccess
}

/** Only encrypted connections, and nothing that could be mistaken for part of a longer address. */
public fun isRelayAddress(text: String): Boolean = Regex("wss://[A-Za-z0-9.-]+(:[0-9]{1,5})?(/[A-Za-z0-9._/-]*)?").matches(text) && text.length <= 200
