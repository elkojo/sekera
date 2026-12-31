package io.github.elkojo.sekera

import io.github.elkojo.sekera.EntryForm.Problem
import sekera.core.Change
import sekera.core.Currency
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Part
import sekera.core.Payment
import sekera.core.SplitMode
import sekera.core.operationText
import sekera.sync.SignedOperation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EntryFormTest {
    private fun group(vararg extra: Change, weightOfB: Long = 1): Group {
        val changes = listOf(
            Change.SetGroup("Group", "CZK"), Change.SetMember(Member("a", "Anna")),
            Change.SetMember(Member("b", "Bob", weightOfB)), Change.SetMember(Member("c", "Cyril")),
        ) + extra
        val operations = changes.mapIndexed { i, change -> SignedOperation(operationText("g", "phone", i + 1L, i + 1L, 0, change), "") }
        return Group(StoredGroup("g", "a", "1".repeat(64), operations), "phone")
    }

    private val eur = Currency.of("EUR")!!

    @Test
    fun simpleExpense() {
        val form = EntryForm.new(group())
        assertEquals(Problem.AMOUNT, form.problem)
        val entry = form.copy(amount = "90,50", note = " Lunch ").toEntry()!!
        assertEquals(9050, entry.amount)
        assertEquals("Lunch", entry.note)
        assertEquals(listOf(Part("a", 9050)), entry.paidBy)
        assertEquals(listOf(Part("a", 1), Part("b", 1), Part("c", 1)), entry.splitBetween)
    }

    @Test
    fun foreignCurrencyNeedsARate() {
        val form = EntryForm.new(group()).copy(amount = "10", currency = eur)
        assertEquals(Problem.RATE, form.problem)
        assertEquals(24508, form.copy(rate = "24,508").toEntry()!!.conversion!!.amount)
    }

    @Test
    fun severalPayersMustPayTheWholeAmount() {
        val form = EntryForm.new(group()).copy(amount = "100", severalPayers = true, paid = mapOf("a" to "60", "b" to "30", "c" to ""))
        assertEquals(Problem.PAID_TOTAL, form.problem)
        assertEquals(listOf(Part("a", 6000), Part("b", 4000)), form.copy(paid = form.paid + ("b" to "40")).toEntry()!!.paidBy)
    }

    @Test
    fun weightsAndExactAmounts() {
        val byWeight = EntryForm.new(group(weightOfB = 2)).copy(amount = "100")
        assertEquals(SplitMode.WEIGHT, byWeight.splitMode)
        assertEquals(listOf(1L, 2L, 1L), byWeight.toEntry()!!.splitBetween.map { it.value })
        assertEquals(Problem.WEIGHTS, byWeight.copy(weights = mapOf("a" to "0")).problem)

        val exact = byWeight.copy(splitMode = SplitMode.EXACT, exact = mapOf("a" to "70", "b" to "20"))
        assertEquals(Problem.EXACT_TOTAL, exact.problem)
        assertEquals(listOf(Part("a", 7000), Part("b", 3000)), exact.copy(exact = mapOf("a" to "70", "b" to "30")).toEntry()!!.splitBetween)
        assertEquals(Problem.NOBODY, exact.copy(sharing = emptySet()).problem)
    }

    @Test
    fun repaymentFromASuggestion() {
        val form = EntryForm.repayment(group(), Payment("b", "a", 3000))
        val entry = form.toEntry()!!
        assertEquals(Kind.REPAYMENT, entry.kind)
        assertEquals(3000, entry.amount)
        assertEquals(Problem.RECEIVER, form.copy(receiver = "b").problem)
    }

    @Test
    fun editingWithoutChangesGivesTheSameEntry() {
        val start = EntryForm.new(group()).copy(amount = "100")
        val forms = listOf(
            start,
            start.copy(currency = eur, rate = "24.5"),
            start.copy(kind = Kind.INCOME, severalPayers = true, paid = mapOf("a" to "60", "b" to "40")),
            start.copy(splitMode = SplitMode.WEIGHT, weights = mapOf("a" to "3", "b" to "1", "c" to "2")),
            start.copy(splitMode = SplitMode.EXACT, exact = mapOf("a" to "99.99", "c" to "0.01")),
            EntryForm.repayment(group(), Payment("b", "a", 3000)),
        )
        for (form in forms) {
            val entry = form.toEntry()!!
            val group = group(Change.SetEntry(entry))
            val edited = EntryForm.edit(group, entry)
            assertEquals(entry, edited.toEntry())
            assertEquals(group.operations.last().id, edited.basedOn)
        }
        assertNull(start.basedOn)
    }
}
