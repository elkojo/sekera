package io.github.elkojo.sekera

import java.time.Instant
import java.time.ZoneId

actual fun localDay(time: Long): String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString()
