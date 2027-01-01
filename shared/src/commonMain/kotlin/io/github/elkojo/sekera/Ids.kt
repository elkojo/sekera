package io.github.elkojo.sekera

import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** 32 hex digits that nobody can guess. */
@OptIn(ExperimentalUuidApi::class)
fun randomId(): String = Uuid.random().toHexString()

/** In milliseconds since 1970. */
fun currentTime(): Long = Clock.System.now().toEpochMilliseconds()

/** The day on the calendar of this device, such as "2026-12-31". */
expect fun localDay(time: Long): String

/** Letters and their accents as separate characters. */
expect fun decomposed(text: String): String
