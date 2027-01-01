package sekera.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EffectTest {
    @Test
    fun effects() {
        val dinner = expense(amount = 100)
        assertEquals(50, dinner.effectOn("a"))
        assertEquals(-50, dinner.effectOn("b"))
        assertNull(dinner.effectOn("c"))
        assertEquals(-50, dinner.copy(kind = Kind.INCOME).effectOn("a"))
        val foreign = expense(amount = 100, currency = "EUR", conversion = Conversion("CZK", 2451, "24.51", "2026-08-01", "manual"))
        assertEquals(0, foreign.effectOn("a")!! + foreign.effectOn("b")!!)
        val back = expense(amount = 30, kind = Kind.REPAYMENT, paidBy = listOf(Part("b", 30)), splitBetween = listOf(Part("a", 1)))
        assertEquals(-30, back.effectOn("a"))
        assertEquals(30, back.effectOn("b"))
    }

    @Test
    fun total() {
        val state = groupWith(
            expense("1", 100), expense("2", 30, kind = Kind.INCOME),
            expense("3", 50, kind = Kind.REPAYMENT, splitBetween = listOf(Part("b", 1))),
            expense("4", 100, "EUR", conversion = Conversion("CZK", 2451, "24.51", "2026-08-01", "manual")),
        )
        assertEquals(100 - 30 + 2451, state.totalSpent())
    }
}
