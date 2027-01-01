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
    fun amountCanBeASum() {
        val form = EntryForm.new(group()).copy(amount = "12,50 + 3 × 4")
        assertEquals(true, form.isSum)
        assertEquals(2450, form.toEntry()!!.amount)
        assertEquals(false, form.copy(amount = "12").isSum)
        assertEquals(Problem.AMOUNT, form.copy(amount = "12 + ").problem)
    }

    @Test
    fun whatTheBankChargedReplacesTheRate() {
        val form = EntryForm.new(group()).copy(amount = "10", currency = eur, rate = "24").withCharged("251,37")
        val entry = form.toEntry()!!
        assertEquals(25137, entry.conversion!!.amount)
        assertEquals("25.137", entry.conversion!!.rate)
        assertEquals(entry, EntryForm.edit(group(Change.SetEntry(entry)), entry).toEntry())
        assertEquals(Problem.RATE, form.withCharged("x").problem)
        assertEquals(24000, form.withTypedRate("24").converted)
    }

    @Test
    fun restGoesToOnePerson() {
        val form = EntryForm.new(group()).copy(amount = "100", splitMode = SplitMode.EXACT, sharing = setOf("a", "b"), exact = mapOf("a" to "30", "b" to "50", "c" to "7"))
        assertEquals(2000, form.left)
        assertEquals(listOf(Part("a", 5000), Part("b", 5000)), form.withRestFor("a").toEntry()!!.splitBetween)
        assertEquals(listOf(3000L, 5000L, 2000L), form.withRestFor("c").toEntry()!!.splitBetween.map { it.value })
    }

    @Test
    fun extrasComeOnTopOfAnEqualSplit() {
        val form = EntryForm.new(group()).copy(amount = "100", extras = mapOf("a" to "10", "c" to ""))
        val entry = form.toEntry()!!
        assertEquals(SplitMode.EXACT, entry.splitMode)
        assertEquals(listOf(Part("a", 4000), Part("b", 3000), Part("c", 3000)), entry.splitBetween)
        // Cents that cannot be divided
        assertEquals(10000, form.copy(extras = mapOf("b" to "0,01")).toEntry()!!.splitBetween.sumOf { it.value })
        // Extras of somebody who does not take part do not count, and no extras is a normal equal split.
        assertEquals(listOf(Part("b", 5000), Part("c", 5000)), form.copy(sharing = setOf("b", "c")).toEntry()!!.splitBetween.map { it.copy(value = 5000) })
        assertEquals(SplitMode.EQUAL, form.copy(sharing = setOf("b", "c")).toEntry()!!.splitMode)
        assertEquals(SplitMode.EQUAL, form.copy(extras = emptyMap()).toEntry()!!.splitMode)
        // Everything can be extras, but not more than that.
        assertEquals(listOf(Part("a", 10000)), form.copy(extras = mapOf("a" to "100")).toEntry()!!.splitBetween)
        assertEquals(Problem.EXTRAS, form.copy(extras = mapOf("a" to "100,01")).problem)
        assertEquals(Problem.EXTRAS, form.copy(extras = mapOf("a" to "x")).problem)
    }

    @Test
    fun sameAmountOnTheSameDayIsNoticed() {
        val first = EntryForm.new(group(), now = 1_000_000).copy(amount = "90").toEntry()!!
        val group = group(Change.SetEntry(first))
        val form = EntryForm.new(group, now = 1_060_000).copy(amount = "90")
        assertEquals(first, form.similarIn(group))
        assertNull(form.copy(amount = "91").similarIn(group))
        assertNull(form.copy(time = form.time + 3 * 86_400_000L).similarIn(group))
        assertNull(form.copy(kind = Kind.INCOME).similarIn(group))
        assertNull(EntryForm.edit(group, first).similarIn(group))
    }

    @Test
    fun everythingCanBePaidAtOnce() {
        val dinner = EntryForm.new(group()).copy(amount = "100").toEntry()!!
        val repayments = EntryForm.repayAll(group(Change.SetEntry(dinner)))
        assertEquals(2, repayments.size)
        val after = group(*(listOf(dinner) + repayments).map { Change.SetEntry(it) }.toTypedArray())
        assertEquals(emptyList(), EntryForm.repayAll(after))
    }

    @Test
    fun copyIsANewEntry() {
        val entry = EntryForm.new(group()).copy(amount = "10", currency = eur, rate = "24.5", note = "Beer").toEntry()!!
        val copy = EntryForm.copyOf(group(Change.SetEntry(entry)), entry, now = 5)
        assertNull(copy.basedOn)
        assertEquals(entry.copy(id = copy.id, time = 5), copy.toEntry()!!)
        assertEquals(false, copy.id == entry.id)
    }

    @Test
    fun samePeopleInANewGroup() {
        val start = NewGroup.like(group(Change.SetMember(Member("c", "Cyril", active = false)), weightOfB = 2))
        assertEquals(listOf("Anna" to 1L, "Bob" to 2L), start.members.map { it.name to it.weight })
        assertEquals("Anna", start.members.single { it.id == start.me }.name)
        assertEquals(true, start.members.none { it.id in setOf("a", "b") })
    }

    @Test
    fun tablesInAnyEncoding() {
        for (charset in listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE)) {
            assertEquals("Oběd", decodeText("\uFEFFOběd".toByteArray(charset)).removePrefix("\uFEFF"))
        }
        assertEquals("", decodeText(ByteArray(0)))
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
