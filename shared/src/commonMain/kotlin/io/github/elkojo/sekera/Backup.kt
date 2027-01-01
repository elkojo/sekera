package io.github.elkojo.sekera

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import sekera.sync.SignedOperation

/**
 * A backup file with all groups, encrypted if the user wants a password.
 *
 * It holds the keys of the groups, but not the key of this phone: two phones must never sign as the same one.
 *
 * Layout with a password: "SEKERA2\n", 16 bytes salt, 12 bytes nonce, then the data encrypted with AES-256-GCM.
 * The key comes from the password through PBKDF2-HMAC-SHA256. Any password is good enough here, the user decides.
 *
 * Layout without a password: "SEKERA3\n", then the same data as plain text.
 */
object Backup {
    class WrongPasswordOrDamaged : Exception()

    class NeedsPassword : Exception()

    class NotABackup : Exception()

    private const val SALT = 16
    private const val NONCE = 12
    private val header = "SEKERA2\n".encodeToByteArray()
    private val firstHeader = "SEKERA1\n".encodeToByteArray()
    private val plainHeader = "SEKERA3\n".encodeToByteArray()

    @Serializable
    private data class Content(val groups: List<GroupContent>)

    @Serializable
    private data class GroupContent(
        val id: String, val me: String?, val key: String, val name: String, val relays: List<String>, val operations: List<SignedOperation>,
    )

    @Serializable
    private data class FirstContent(val groups: List<FirstGroupContent>)

    @Serializable
    private data class FirstGroupContent(val id: String, val me: String?, val operations: Map<String, String>)

    fun isBackup(text: String): Boolean = listOf(header, firstHeader, plainHeader).any { text.startsWith(it.decodeToString()) }

    /** An empty [password] means no encryption. */
    suspend fun write(groups: List<StoredGroup>, password: String): ByteArray {
        val content = Json.encodeToString(Content(groups.map { g -> GroupContent(g.id, g.me, g.key, g.name, g.relays, g.operations) })).encodeToByteArray()
        if (password.isEmpty()) return plainHeader + content
        val salt = randomBytes(SALT)
        val nonce = randomBytes(NONCE)
        val start = header + salt + nonce
        return start + encrypt(content, password, salt, nonce, start)
    }

    /** [password] is ignored if the file has none. */
    suspend fun read(file: ByteArray, password: String): List<BackupGroup> {
        if (file.startsWith(plainHeader)) return damagedIfUnreadable { groupsIn(file.decodeToString(plainHeader.size)) }
        val startSize = header.size + SALT + NONCE
        val first = file.startsWith(firstHeader)
        if (!first && !file.startsWith(header) || file.size <= startSize) throw NotABackup()
        if (password.isEmpty()) throw NeedsPassword()
        val salt = file.copyOfRange(header.size, header.size + SALT)
        val nonce = file.copyOfRange(header.size + SALT, startSize)
        val content = decrypt(file.copyOfRange(startSize, file.size), password, salt, nonce, file.copyOf(startSize)) ?: throw WrongPasswordOrDamaged()
        val text = content.decodeToString()
        return damagedIfUnreadable {
            if (first) Json.decodeFromString<FirstContent>(text).groups.map { BackupGroup.Unsigned(it.id, it.me, it.operations) } else groupsIn(text)
        }
    }

    private fun ByteArray.startsWith(start: ByteArray) = size >= start.size && copyOf(start.size).contentEquals(start)

    private fun damagedIfUnreadable(read: () -> List<BackupGroup>) = try {
        read()
    } catch (_: SerializationException) {
        throw WrongPasswordOrDamaged()
    }

    private fun groupsIn(text: String) =
        Json.decodeFromString<Content>(text).groups.map { BackupGroup.Signed(StoredGroup(it.id, it.me, it.key, it.operations, it.name, it.relays)) }
}

internal const val PASSWORD_ROUNDS = 600_000

/** From the secure random numbers of the system. */
internal expect fun randomBytes(size: Int): ByteArray

/** AES-256-GCM, with a key from the [password] through PBKDF2. [start] is not encrypted, but protected against changes. */
internal expect suspend fun encrypt(content: ByteArray, password: String, salt: ByteArray, nonce: ByteArray, start: ByteArray): ByteArray

/** Null if the password is wrong or something was changed. */
internal expect suspend fun decrypt(content: ByteArray, password: String, salt: ByteArray, nonce: ByteArray, start: ByteArray): ByteArray?
