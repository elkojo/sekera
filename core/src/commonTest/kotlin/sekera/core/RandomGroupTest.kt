package sekera.core

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Checks rules that must hold for every group, on many random ones. The seeds are fixed, so failures repeat. */
class RandomGroupTest {
    private val rates = mapOf("CZK" to "24.508", "EUR" to "1.0612", "JPY" to "0.0062", "KWD" to "3.2571", "SAT" to "0.00046130")

    private fun Random.part(members: List<String>, value: () -> Long) =
        members.shuffled(this).take(nextInt(1, members.size + 1)).map { Part(it, value()) }

    private fun Random.entry(id: String, members: List<String>, groupCurrency: String): Entry {
        val kind = Kind.entries.random(this)
        val currency = rates.keys.random(this)
        val conversionRate = rates.getValue(currency)
        val largest = listOf(10L, 1_000L, 1_000_000L, 100_000_000L).random(this)
        val mode = SplitMode.entries.random(this)
        if (kind == Kind.REPAYMENT) {
            val (from, to) = members.shuffled(this)
            val amount = nextLong(1, largest)
            return Entry(id, kind, amount, currency, listOf(Part(from, amount)), SplitMode.EQUAL, listOf(Part(to, 1)),
                conversion(amount, currency, groupCurrency, conversionRate))
        }
        val shares = part(members) { if (mode == SplitMode.EQUAL) 1 else nextLong(1, largest) }
        val exactTotal = shares.sumOf { it.value }
        val paidBy = if (mode == SplitMode.EXACT) {
            listOf(Part(members.random(this), exactTotal))
        } else {
            part(members) { nextLong(1, largest) }
        }
        val amount = paidBy.sumOf { it.value }
        return Entry(id, kind, amount, currency, paidBy, mode, shares, conversion(amount, currency, groupCurrency, conversionRate))
    }

    private fun conversion(amount: Long, from: String, to: String, rate: String): Conversion? {
        if (from == to) return null
        return Conversion(to, convert(amount, Currency.of(from)!!, Currency.of(to)!!, rate)!!, rate, "", "test")
    }

    private fun Random.operations(entries: Int): List<Operation> {
        val currency = rates.keys.random(this)
        val members = (1..nextInt(2, 13)).map { "m$it" }
        val changes = mutableListOf<Change>(Change.SetGroup("Group", currency))
        members.forEach { changes += Change.SetMember(Member(it, it)) }
        repeat(entries) {
            val id = "entry${nextInt(entries)}" // some entries are edited several times
            val seen = "op${nextInt(entries)}"
            changes += if (nextInt(8) == 0) Change.DeleteEntry(id, seen) else Change.SetEntry(entry(id, members, currency), seen)
        }
        // Repeated clock values stand for phones that worked at the same time.
        return changes.mapIndexed { index, change ->
            Operation("op$index", "phone${nextInt(3)}", index.toLong(), (index / 3).toLong(), 0, change)
        }
    }

    private fun forRandomGroups(check: Random.(List<Operation>, GroupState) -> Unit) {
        for (seed in 1..300) {
            val random = Random(seed)
            val operations = random.operations(entries = random.nextInt(0, 60))
            random.check(operations, groupStateOf(operations))
        }
    }

    @Test
    fun orderAndDuplicatesDoNotMatter() = forRandomGroups { operations, state ->
        repeat(3) {
            val received = (operations + operations.filter { nextBoolean() }).shuffled(this)
            assertEquals(state, groupStateOf(received))
            assertEquals(state.balances(), groupStateOf(received).balances())
        }
    }

    @Test
    fun balancesAddUpToZero() = forRandomGroups { _, state ->
        assertEquals(0, state.balances().values.sum())
        assertEquals(state.members.keys, state.balances().keys)
    }

    /** A second, simple calculation with floating point must give the same result, up to rounding. */
    @Test
    fun balancesMatchASimpleCalculation() = forRandomGroups { _, state ->
        val expected = state.members.keys.associateWithTo(mutableMapOf()) { 0.0 }
        for (entry in state.entries.values) {
            val total = (entry.conversion?.amount ?: entry.amount).toDouble() * (if (entry.kind == Kind.INCOME) -1 else 1)
            for (p in entry.paidBy) expected[p.member] = expected.getValue(p.member) + total * p.value / entry.amount
            val weights = entry.splitBetween.sumOf { it.value }
            for (p in entry.splitBetween) expected[p.member] = expected.getValue(p.member) - total * p.value / weights
        }
        for ((member, balance) in state.balances()) {
            assertTrue(abs(balance - expected.getValue(member)) < 1.01, "$member: $balance, expected ${expected[member]}")
        }
    }

    @Test
    fun displayedSharesAddUpToTheAmount() = forRandomGroups { _, state ->
        for (entry in state.entries.values) assertEquals(entry.amount, entry.shares().sumOf { it.value })
    }

    @Test
    fun suggestedPaymentsSettleTheGroup() = forRandomGroups { _, state ->
        val left = state.balances().toMutableMap()
        val payments = suggestPayments(left)
        assertTrue(payments.size <= state.members.size - 1)
        for ((from, to, amount) in payments) {
            assertTrue(from != to && amount > IGNORED_LEFTOVER)
            left[from] = left.getValue(from) + amount
            left[to] = left.getValue(to) - amount
        }
        assertEquals(0, left.values.sum())
        assertTrue(minOf(left.values.max(), -left.values.min()) <= IGNORED_LEFTOVER, "$left")
    }
}
