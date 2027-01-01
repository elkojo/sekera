package io.github.elkojo.sekera

import kotlinx.coroutines.test.runTest
import sekera.core.Currency
import sekera.core.convert
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RatesTest {
    private val day = "2026-12-31"
    private val eur = Currency.of("EUR")!!
    private val czk = Currency.of("CZK")!!
    private val sat = Currency.of("SAT")!!
    private var asked = ""

    private suspend fun get(from: Currency, to: Currency, answer: String) = Rates { asked = it; answer }.get(from, to, day)

    private fun answer(base: String, quote: String, rate: String, date: String = "2026-12-30") =
        """[{"date":"$date","base":"$base","quote":"$quote","rate":$rate}]"""

    @Test
    fun readsARateWithItsDate() = runTest {
        assertEquals(DailyRate("24.511", "2026-12-30"), get(eur, czk, answer("EUR", "CZK", "24.511")))
        assertEquals("https://api.frankfurter.dev/v2/rates?base=EUR&quotes=CZK&date=2026-12-31", asked)
        assertEquals("0.000051006", get(eur, czk, answer("EUR", "CZK", "5.1006e-5")).rate)
    }

    @Test
    fun convertsSatoshiThroughBitcoin() = runTest {
        val satToCzk = get(sat, czk, answer("BTC", "CZK", "1130568")).rate
        assertEquals("0.01130568", satToCzk)
        assertEquals(10000, convert(8845, sat, czk, satToCzk))
        assertEquals("0.011305", get(sat, czk, answer("BTC", "CZK", "1130500")).rate)
        val czkToSat = get(czk, sat, answer("BTC", "CZK", "1130568")).rate
        assertEquals("88.4511148379", czkToSat)
        assertEquals(8845, convert(10000, czk, sat, czkToSat))
        assertEquals("0.5", get(czk, sat, answer("BTC", "CZK", "2e8")).rate)
    }

    @Test
    fun rejectsUnexpectedAnswers() = runTest {
        val bad = listOf(
            "", "[]", "{}", "<html>", answer("EUR", "CZK", "0"), answer("EUR", "CZK", "-1"), answer("EUR", "CZK", "null"),
            answer("EUR", "CZK", "1e999999"), answer("USD", "CZK", "20"), answer("EUR", "CZK", "24", date = "soon"),
        )
        for (text in bad) assertFailsWith<RateException>(text) { get(eur, czk, text) }
    }
}
