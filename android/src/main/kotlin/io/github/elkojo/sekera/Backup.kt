package io.github.elkojo.sekera

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A backup file with all groups, encrypted with a password.
 *
 * Layout: "SEKERA1\n", 16 bytes salt, 12 bytes nonce, then the data encrypted with AES-256-GCM.
 * The key comes from the password through PBKDF2-HMAC-SHA256.
 */
object Backup {
    const val MIN_PASSWORD = 8

    class WrongPasswordOrDamaged : Exception()

    class NotABackup : Exception()

    private const val ITERATIONS = 600_000
    private const val SALT = 16
    private const val NONCE = 12
    private val header = "SEKERA1\n".toByteArray()

    @Serializable
    private data class Content(val groups: List<GroupContent>)

    @Serializable
    private data class GroupContent(val id: String, val me: String?, val operations: Map<String, String>)

    fun write(groups: List<StoredGroup>, password: String): ByteArray {
        val content = Content(groups.map { g -> GroupContent(g.id, g.me, g.operations.associate { it.id to it.text }) })
        val random = ByteArray(SALT + NONCE).also(SecureRandom()::nextBytes)
        val start = header + random
        val encrypted = cipher(Cipher.ENCRYPT_MODE, password, start).doFinal(Json.encodeToString(content).toByteArray())
        return start + encrypted
    }

    fun read(file: ByteArray, password: String): List<StoredGroup> {
        val startSize = header.size + SALT + NONCE
        if (file.size <= startSize || !file.copyOf(header.size).contentEquals(header)) throw NotABackup()
        val text = try {
            cipher(Cipher.DECRYPT_MODE, password, file.copyOf(startSize)).doFinal(file, startSize, file.size - startSize).decodeToString()
        } catch (_: GeneralSecurityException) {
            throw WrongPasswordOrDamaged()
        }
        return Json.decodeFromString<Content>(text).groups
            .map { g -> StoredGroup(g.id, g.me, g.operations.map { (id, content) -> StoredOperation(id, content) }) }
    }

    /** [start] is the header, salt and nonce. It is authenticated together with the data. */
    private fun cipher(mode: Int, password: String, start: ByteArray): Cipher {
        val salt = start.copyOfRange(header.size, header.size + SALT)
        val nonce = start.copyOfRange(header.size + SALT, start.size)
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2withHmacSHA256").generateSecret(spec).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(start)
        }
    }
}
