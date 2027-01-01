package sekera.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
    fun statementExplainsTheBalance() {
        val random = Random(7)
        repeat(100) {
            val people = listOf("a", "b", "c")
            val state = groupWith(*Array(20) { i ->
                val amount = random.nextLong(2, 100_000)
                val kind = Kind.entries[random.nextInt(3)]
                val (x, y) = people.shuffled(random)
                val first = random.nextLong(1, amount)
                val one = kind == Kind.REPAYMENT
                expense(
                    "$i", amount, "EUR", if (one) listOf(Part(x, amount)) else listOf(Part(x, first), Part(y, amount - first)),
                    splitBetween = if (one) listOf(Part(y, 1)) else people.map { Part(it, 1) }, kind = kind,
                    conversion = Conversion("CZK", convert(amount, eur, czk, "24.51")!!, "24.51", "2026-08-01", "manual"),
                )
            })
            var shares = 0L
            for (person in people) {
                val s = state.statement(person)
                assertEquals(state.balances()[person], s.paid - s.share + s.repaid)
                // The share is the same as adding up the entries, except for rounding each of them.
                val added = state.entries.values.sumOf { it.effectOn(person) ?: 0 }
                assertTrue(added - s.balance in -20..20)
                shares += s.share
            }
            assertTrue(shares - state.totalSpent() in -3..3)
        }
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
