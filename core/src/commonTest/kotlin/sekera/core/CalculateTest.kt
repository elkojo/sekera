package sekera.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CalculateTest {
    @Test
    fun sums() {
        val expected = mapOf(
            "12,5" to 1250L, "12.50 + 3" to 1550L, "100-30-20" to 5000L, "2+3×4" to 1400L, "10 / 4 * 2" to 500L, "100 ÷ 3" to 3333L,
            "200 ÷ 3" to 6667L, "10 − 10" to 0L, "0.005 * 100" to 50L, "1/3+1/3+1/3" to 100L,
        )
        for ((text, amount) in expected) assertEquals(amount, calculate(text, czk), text)
        assertEquals(3, calculate("5/2", sat))
    }

    @Test
    fun incompleteOrWrong() {
        for (text in listOf("", "12+", "+12", "-5", "5-6", "1//2", "1/0", "1.234", "a+1", "1+2)", "1 2", "9999999999999*9999999999999", "1+".repeat(200) + "1")) {
            assertNull(calculate(text, czk), text)
        }
    }
}
