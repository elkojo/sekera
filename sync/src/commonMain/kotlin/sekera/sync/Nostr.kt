package sekera.sync

/** NIP-78: data of an app that is not meant for other apps. */
public const val APP_DATA: Int = 78

/** An event as relays store it. */
public data class NostrEvent(
    val id: String,
    val pubkey: String,
    val createdAt: Long,
    val kind: Int,
    val content: String,
    /** The exact JSON object to send. */
    val json: String,
)

/** The cryptography, all of it from an established library. Keys, hashes and signatures are lower-case hex. */
public expect object Nostr {
    public fun newSecretKey(): String

    /** Throws [IllegalArgumentException] if [secretKey] is not a valid key. */
    public fun publicKey(secretKey: String): String

    public fun hash(text: String): String

    public fun sign(hash: String, secretKey: String): String

    public fun verify(signature: String, hash: String, publicKey: String): Boolean

    /** NIP-44 encryption between two key pairs. */
    public fun encrypt(text: String, secretKey: String, publicKey: String): String

    /** Null if the message is damaged or was not made for these keys. */
    public fun decrypt(message: String, secretKey: String, publicKey: String): String?

    public fun event(content: String, secretKey: String, createdAt: Long): NostrEvent

    /** Null unless [json] is an event with a correct ID and signature. */
    public fun readEvent(json: String): NostrEvent?
}
