package io.github.elkojo.sekera

import java.security.SecureRandom

private val random = SecureRandom()

fun randomId(): String = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) }
