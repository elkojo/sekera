package io.github.elkojo.sekera

import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import kotlinx.coroutines.await
import kotlin.js.Promise

/** The cryptography that is built into browsers. */
private val crypto: dynamic get() = js("globalThis.crypto")

internal actual fun randomBytes(size: Int): ByteArray = ByteArray(size).also { crypto.getRandomValues(it) }

internal actual suspend fun encrypt(content: ByteArray, password: String, salt: ByteArray, nonce: ByteArray, start: ByteArray): ByteArray {
    val result = crypto.subtle.encrypt(settings(nonce, start), key(password, salt), content)
    return bytes(result)
}

internal actual suspend fun decrypt(content: ByteArray, password: String, salt: ByteArray, nonce: ByteArray, start: ByteArray): ByteArray? {
    val key = key(password, salt)
    return try {
        bytes(crypto.subtle.decrypt(settings(nonce, start), key, content))
    } catch (_: Throwable) {
        null
    }
}

private suspend fun bytes(result: dynamic): ByteArray = Int8Array(result.unsafeCast<Promise<ArrayBuffer>>().await()).unsafeCast<ByteArray>()

private fun settings(nonce: ByteArray, start: ByteArray): dynamic = js("({ name: 'AES-GCM', iv: nonce, additionalData: start })")

private suspend fun key(password: String, salt: ByteArray): dynamic {
    val text = password.encodeToByteArray()
    val typed = (crypto.subtle.importKey("raw", text, "PBKDF2", false, arrayOf("deriveKey"))).unsafeCast<Promise<Any>>().await()
    val rounds = PASSWORD_ROUNDS
    val derivation = js("({ name: 'PBKDF2', hash: 'SHA-256', salt: salt, iterations: rounds })")
    val use = js("({ name: 'AES-GCM', length: 256 })")
    return crypto.subtle.deriveKey(derivation, typed, use, false, arrayOf("encrypt", "decrypt")).unsafeCast<Promise<Any>>().await()
}
