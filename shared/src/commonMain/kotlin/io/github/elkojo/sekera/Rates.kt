package io.github.elkojo.sekera

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import sekera.core.Currency
import sekera.core.plainRate
import sekera.core.rateFromSat
import sekera.core.rateToSat

/** [rate] is plain decimal text. [date] is the day the rate is from, which can be earlier than the day asked for. */
data class DailyRate(val rate: String, val date: String)

/** The rate could not be found out. */
class RateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Daily exchange rates from frankfurter.dev, which collects them from central banks and other official
 * sources. It learns the IP address, the two currencies and the day, but no amounts.
 * [download] gets an address and returns the text there, or throws a [RateException].
 */
class Rates(private val download: suspend (String) -> String) {

    /** How many units of [to] one unit of [from] was worth on [day], such as "2026-12-31". Throws [RateException]. */
    suspend fun get(from: Currency, to: Currency, day: String): DailyRate = when {
        from.code == Currency.SAT -> ask("BTC", to.code, day).let { it.copy(rate = rateFromSat(it.rate)) }
        // The service knows bitcoin only as a whole, so ask for its price and turn the result around.
        to.code == Currency.SAT -> ask("BTC", from.code, day).let { it.copy(rate = rateToSat(it.rate)) }
        else -> ask(from.code, to.code, day)
    }

    private suspend fun ask(base: String, quote: String, day: String): DailyRate {
        val text = download("https://api.frankfurter.dev/v2/rates?base=$base&quotes=$quote&date=$day")
        try {
            val answer = json.decodeFromString<List<Answer>>(text).single { it.base == base && it.quote == quote }
            require(calendarDay.matches(answer.date))
            return DailyRate(requireNotNull(plainRate(answer.rate.content)), answer.date)
        } catch (e: RuntimeException) {
            throw RateException("Unexpected answer from the rate service", e)
        }
    }

    @Serializable
    private data class Answer(val date: String, val base: String, val quote: String, val rate: JsonPrimitive)

    companion object {
        const val SOURCE = "frankfurter"
        private val calendarDay = Regex("""\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])""")
        private val json = Json { ignoreUnknownKeys = true }
    }
}
