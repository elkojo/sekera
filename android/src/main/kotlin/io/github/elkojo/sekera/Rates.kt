package io.github.elkojo.sekera

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import sekera.core.Currency
import java.io.IOException
import java.math.BigDecimal
import java.math.MathContext
import java.net.URL
import java.time.LocalDate
import javax.net.ssl.HttpsURLConnection

/** [rate] is plain decimal text. [date] is the day the rate is from, which can be earlier than the day asked for. */
data class DailyRate(val rate: String, val date: String)

/**
 * Daily exchange rates from frankfurter.dev, which collects them from central banks and other official
 * sources. It learns the phone's IP address, the two currencies and the day, but no amounts.
 */
class Rates(private val download: suspend (String) -> String = ::downloadText) {

    /** How many units of [to] one unit of [from] was worth on [day]. Throws [IOException] if that cannot be found out. */
    suspend fun get(from: Currency, to: Currency, day: LocalDate): DailyRate = when {
        from.code == Currency.SAT -> ask("BTC", to.code, day).let { (rate, date) -> DailyRate((rate / SAT_PER_BTC).toPlainString(), date) }
        // The service knows bitcoin only as a whole, so ask for its price and turn the result around.
        to.code == Currency.SAT -> ask("BTC", from.code, day).let { (price, date) ->
            DailyRate(SAT_PER_BTC.divide(price, MathContext(12)).toPlainString(), date)
        }
        else -> ask(from.code, to.code, day).let { (rate, date) -> DailyRate(rate.toPlainString(), date) }
    }

    private suspend fun ask(base: String, quote: String, day: LocalDate): Pair<BigDecimal, String> {
        val text = download("https://api.frankfurter.dev/v2/rates?base=$base&quotes=$quote&date=$day")
        try {
            val answer = json.decodeFromString<List<Answer>>(text).single { it.base == base && it.quote == quote }
            val rate = BigDecimal(answer.rate.content)
            require(rate.signum() > 0 && rate.scale() in -20..20 && rate.precision() <= 20)
            return rate to LocalDate.parse(answer.date).toString()
        } catch (e: RuntimeException) {
            throw IOException("Unexpected answer from the rate service", e)
        }
    }

    @Serializable
    private data class Answer(val date: String, val base: String, val quote: String, val rate: JsonPrimitive)

    companion object {
        const val SOURCE = "frankfurter"
        private val SAT_PER_BTC = BigDecimal(100_000_000)
        private val json = Json { ignoreUnknownKeys = true }
    }
}

/** Exact, because a division by 100,000,000 only moves the decimal point. */
private operator fun BigDecimal.div(other: BigDecimal): BigDecimal = divide(other)

private suspend fun downloadText(url: String): String = withContext(Dispatchers.IO) {
    val connection = URL(url).openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", "Sekera") // the default would name the phone's model
        if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
        val buffer = ByteArray(10_000)
        var size = 0
        connection.inputStream.use { input ->
            while (size < buffer.size) {
                val count = input.read(buffer, size, buffer.size - size)
                if (count < 0) break
                size += count
            }
        }
        buffer.decodeToString(0, size)
    } finally {
        connection.disconnect()
    }
}
