package io.github.elkojo.sekera

import java.security.MessageDigest
import java.security.SecureRandom

private val random = SecureRandom()

fun randomId(): String = ByteArray(16).also(random::nextBytes).toHex()

fun hashOf(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).toHex()

private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
