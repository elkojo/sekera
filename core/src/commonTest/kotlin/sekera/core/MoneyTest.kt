package sekera.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoneyTest {
    @Test
    fun readsAmounts() {
        assertEquals(1250, parseAmount("12.5", czk))
        assertEquals(1250, parseAmount(" 12,50 ", czk))
        assertEquals(1200, parseAmount("12", czk))
        assertEquals(12, parseAmount("12", jpy))
        assertEquals(21, parseAmount("21", sat))
        assertEquals(MAX_AMOUNT, parseAmount("10000000000", czk))
    }

    @Test
    fun rejectsBadAmounts() {
        for (text in listOf("", "-5", "+5", "1.005", "1 000", "1.000,50", "12.", ".5", "1e3", "abc", "٣", "10000000000.01")) {
            assertNull(parseAmount(text, czk), text)
        }
        assertNull(parseAmount("1.5", sat))
    }

    @Test
    fun writesAmounts() {
        assertEquals("12.50", formatAmount(1250, czk))
        assertEquals("0.05", formatAmount(5, czk))
        assertEquals("-0.05", formatAmount(-5, czk))
        assertEquals("0.00", formatAmount(0, czk))
        assertEquals("-1234", formatAmount(-1234, sat))
    }

    @Test
    fun convertsBetweenDifferentDecimals() {
        assertEquals(245080, convert(10000, eur, czk, "24.508"))
        // 1 BTC = 1,130,568 CZK
        assertEquals(10000, convert(8845, sat, czk, "0.01130568"))
        assertEquals(1, convert(1, sat, czk, "0.01130568"))
        assertEquals(157, convert(100, eur, jpy, "156.5"))
        assertEquals(63, convert(10000, jpy, eur, "0.00006250"))
    }

    @Test
    fun rejectsBadRatesAndOverflow() {
        for (rate in listOf("", "0", "0.000", "-1", "1,5", "1e5", ".5", "5.", "NaN", "1".repeat(31))) {
            assertNull(convert(100, eur, czk, rate), rate)
        }
        assertNull(convert(MAX_AMOUNT, eur, czk, "24"))
        assertNull(convert(-1, eur, czk, "24"))
    }

    @Test
    fun displayedSharesAddUp() {
        val three = listOf(Part("c", 1), Part("a", 1), Part("b", 1))
        assertEquals(
            listOf(Part("a", 34), Part("b", 33), Part("c", 33)),
            expense(amount = 100, splitBetween = three).shares(),
        )
    }
}
