package io.github.elkojo.sekera

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId

actual fun localDay(time: Long): String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString()

actual fun decomposed(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
