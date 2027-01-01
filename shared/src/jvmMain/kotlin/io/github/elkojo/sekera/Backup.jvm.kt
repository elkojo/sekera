package io.github.elkojo.sekera

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal actual fun randomBytes(size: Int): ByteArray = ByteArray(size).also(SecureRandom()::nextBytes)

internal actual suspend fun encrypt(content: ByteArray, password: String, salt: ByteArray, nonce: ByteArray, start: ByteArray): ByteArray =
    cipher(Cipher.ENCRYPT_MODE, password, salt, nonce, start).doFinal(content)

internal actual suspend fun decrypt(content: ByteArray, password: String, salt: ByteArray, nonce: ByteArray, start: ByteArray): ByteArray? = try {
    cipher(Cipher.DECRYPT_MODE, password, salt, nonce, start).doFinal(content)
} catch (_: GeneralSecurityException) {
    null
}

private fun cipher(mode: Int, password: String, salt: ByteArray, nonce: ByteArray, start: ByteArray): Cipher {
    val spec = PBEKeySpec(password.toCharArray(), salt, PASSWORD_ROUNDS, 256)
    val key = SecretKeyFactory.getInstance("PBKDF2withHmacSHA256").generateSecret(spec).encoded
    return Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        updateAAD(start)
    }
}
