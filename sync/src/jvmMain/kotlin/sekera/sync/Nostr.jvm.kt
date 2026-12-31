package sekera.sync

import com.vitorpamplona.quartz.nip01Core.crypto.EventHasher
import com.vitorpamplona.quartz.nip01Core.crypto.KeyPair
import com.vitorpamplona.quartz.nip01Core.crypto.Nip01Crypto
import com.vitorpamplona.quartz.nip44Encryption.Nip44v2
import kotlinx.serialization.Serializable
import java.security.MessageDigest

public actual object Nostr {
    private val nip44 = Nip44v2()

    public actual fun newSecretKey(): String = KeyPair().privKey!!.toHexString()

    public actual fun publicKey(secretKey: String): String {
        require(secretKey.length == 64)
        return try {
            KeyPair(privKey = secretKey.hexToByteArray()).pubKey.toHexString()
        } catch (e: Exception) {
            throw IllegalArgumentException("Not a valid key", e)
        }
    }

    public actual fun hash(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).toHexString()

    public actual fun sign(hash: String, secretKey: String): String = Nip01Crypto.sign(hash.hexToByteArray(), secretKey.hexToByteArray()).toHexString()

    public actual fun verify(signature: String, hash: String, publicKey: String): Boolean =
        signature.length == 128 && hash.length == 64 && publicKey.length == 64 &&
            runCatching { Nip01Crypto.verify(signature.hexToByteArray(), hash.hexToByteArray(), publicKey.hexToByteArray()) }.getOrDefault(false)

    public actual fun encrypt(text: String, secretKey: String, publicKey: String): String =
        nip44.encrypt(text, secretKey.hexToByteArray(), publicKey.hexToByteArray()).encodePayload()

    public actual fun decrypt(message: String, secretKey: String, publicKey: String): String? =
        runCatching { nip44.decrypt(message, secretKey.hexToByteArray(), publicKey.hexToByteArray()) }.getOrNull()

    @Serializable
    private data class Raw(
        val id: String, val pubkey: String, val created_at: Long, val kind: Int, val tags: List<List<String>>, val content: String, val sig: String,
    )

    public actual fun event(content: String, secretKey: String, createdAt: Long): NostrEvent {
        val pubkey = publicKey(secretKey)
        val id = EventHasher.hashId(pubkey, createdAt, APP_DATA, emptyArray(), content)
        val text = json.encodeToString(Raw(id, pubkey, createdAt, APP_DATA, emptyList(), content, sign(id, secretKey)))
        return NostrEvent(id, pubkey, createdAt, APP_DATA, content, text)
    }

    public actual fun readEvent(json: String): NostrEvent? {
        val raw = decodeOrNull<Raw>(json) ?: return null
        val tags = raw.tags.map { it.toTypedArray() }.toTypedArray()
        val valid = EventHasher.hashId(raw.pubkey, raw.created_at, raw.kind, tags, raw.content) == raw.id && verify(raw.sig, raw.id, raw.pubkey)
        return if (valid) NostrEvent(raw.id, raw.pubkey, raw.created_at, raw.kind, raw.content, json) else null
    }
}
