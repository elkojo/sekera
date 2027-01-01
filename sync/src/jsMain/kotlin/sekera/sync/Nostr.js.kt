package sekera.sync

import kotlinx.serialization.Serializable
import org.khronos.webgl.Int8Array
import org.khronos.webgl.Uint8Array
import sekera.sync.libraries.Curves
import sekera.sync.libraries.Hashes
import sekera.sync.nip44.v2

private fun ByteArray.js(): Uint8Array = unsafeCast<Int8Array>().let { Uint8Array(it.buffer, it.byteOffset, it.length) }
private fun Uint8Array.hex(): String = Int8Array(buffer, byteOffset, length).unsafeCast<ByteArray>().toHexString()
private fun String.bytes(): Uint8Array = hexToByteArray().js()

public actual object Nostr {
    public actual fun newSecretKey(): String = (Curves.schnorr.keygen().secretKey as Uint8Array).hex()

    public actual fun publicKey(secretKey: String): String {
        require(secretKey.length == 64)
        return try {
            Curves.schnorr.getPublicKey(secretKey.bytes()).hex()
        } catch (e: Throwable) {
            throw IllegalArgumentException("Not a valid key", e)
        }
    }

    public actual fun hash(text: String): String = Hashes.sha256(text.encodeToByteArray().js()).hex()

    public actual fun sign(hash: String, secretKey: String): String = Curves.schnorr.sign(hash.bytes(), secretKey.bytes()).hex()

    public actual fun verify(signature: String, hash: String, publicKey: String): Boolean =
        signature.length == 128 && hash.length == 64 && publicKey.length == 64 &&
            runCatching { Curves.schnorr.verify(signature.bytes(), hash.bytes(), publicKey.bytes()) }.getOrDefault(false)

    public actual fun encrypt(text: String, secretKey: String, publicKey: String): String =
        v2.encrypt(text, v2.utils.getConversationKey(secretKey.bytes(), publicKey))

    public actual fun decrypt(message: String, secretKey: String, publicKey: String): String? =
        runCatching { v2.decrypt(message, v2.utils.getConversationKey(secretKey.bytes(), publicKey)) }.getOrNull()

    @Serializable
    private data class Raw(
        val id: String, val pubkey: String, val created_at: Long, val kind: Int, val tags: List<List<String>>, val content: String, val sig: String,
    )

    private fun idOf(pubkey: String, createdAt: Long, kind: Int, tags: List<List<String>>, content: String): String {
        val jsTags = tags.map { it.toTypedArray() }.toTypedArray()
        return hash(JSON.stringify(arrayOf<dynamic>(0, pubkey, createdAt.toDouble(), kind, jsTags, content)))
    }

    public actual fun event(content: String, secretKey: String, createdAt: Long): NostrEvent {
        val pubkey = publicKey(secretKey)
        val id = idOf(pubkey, createdAt, APP_DATA, emptyList(), content)
        return NostrEvent(id, pubkey, createdAt, APP_DATA, content, json.encodeToString(Raw(id, pubkey, createdAt, APP_DATA, emptyList(), content, sign(id, secretKey))))
    }

    public actual fun readEvent(json: String): NostrEvent? {
        val raw = decodeOrNull<Raw>(json) ?: return null
        val valid = idOf(raw.pubkey, raw.created_at, raw.kind, raw.tags, raw.content) == raw.id && verify(raw.sig, raw.id, raw.pubkey)
        return if (valid) NostrEvent(raw.id, raw.pubkey, raw.created_at, raw.kind, raw.content, json) else null
    }
}
