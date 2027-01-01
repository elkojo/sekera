package io.github.elkojo.sekera

import kotlin.js.Date

actual fun localDay(time: Long): String {
    val date = Date(time.toDouble())
    return "${date.getFullYear()}-${"${date.getMonth() + 1}".padStart(2, '0')}-${"${date.getDate()}".padStart(2, '0')}"
}

actual fun decomposed(text: String): String = text.asDynamic().normalize("NFD") as String
