package sekera.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GroupStateTest {
    @Test
    fun expenseIncomeAndRepayment() {
        assertEquals(mapOf("a" to 50L, "b" to -50L, "c" to 0L), groupWith(expense()).balances())
        assertEquals(mapOf("a" to -50L, "b" to 50L, "c" to 0L), groupWith(expense(kind = Kind.INCOME)).balances())
        val repayment = expense(
            id = "r", kind = Kind.REPAYMENT, amount = 50,
            paidBy = listOf(Part("b", 50)), splitBetween = listOf(Part("a", 1)),
        )
        assertEquals(setOf(0L), groupWith(expense(), repayment).balances().values.toSet())
    }

    @Test
    fun severalPayersWeightsAndForeignCurrency() {
        val entry = expense(
            amount = 1000, currency = "EUR",
            paidBy = listOf(Part("a", 750), Part("b", 250)),
            splitMode = SplitMode.WEIGHT, splitBetween = listOf(Part("a", 1), Part("c", 3)),
            conversion = Conversion("CZK", 24000, "24", "2026-12-31", "manual"),
        )
        assertEquals(mapOf("a" to 12000L, "b" to 6000L, "c" to -18000L), groupWith(entry).balances())
    }

    @Test
    fun badEntriesAreIgnored() {
        val a = Part("a", 100)
        val bad = listOf(
            expense(amount = 0),
            expense(amount = -100),
            expense(amount = MAX_AMOUNT + 1),
            expense(currency = "???"),
            expense(paidBy = emptyList()),
            expense(paidBy = listOf(Part("a", 99))),
            expense(paidBy = listOf(Part("a", 200), Part("b", -100))),
            expense(paidBy = listOf(Part("a", 50), Part("a", 50))),
            expense(splitBetween = emptyList()),
            expense(splitBetween = listOf(Part("a", 2), Part("b", 1))),
            expense(splitBetween = listOf(Part("a", 0), Part("b", 1)), splitMode = SplitMode.WEIGHT),
            expense(splitBetween = listOf(Part("a", 60), Part("b", 41)), splitMode = SplitMode.EXACT),
            expense(kind = Kind.REPAYMENT),
            expense(kind = Kind.REPAYMENT, paidBy = listOf(a), splitBetween = listOf(Part("a", 1))),
            expense(conversion = Conversion("CZK", 100, "1", "", "")),
            expense(currency = "EUR", conversion = Conversion("CZK", 2400, "0", "", "")),
            expense(currency = "EUR", conversion = Conversion("CZK", -1, "24", "", "")),
        )
        for (entry in bad) {
            val state = groupWith(entry)
            assertTrue(state.history.isEmpty() && state.entries.isEmpty(), entry.toString())
        }
    }

    @Test
    fun entriesThatDoNotFitAreKeptButNotCounted() {
        val unknownMember = expense(id = "1", splitBetween = listOf(Part("a", 1), Part("z", 1)))
        val noRate = expense(id = "2", currency = "EUR")
        val otherCurrency = expense(id = "3", currency = "EUR", conversion = Conversion("PLN", 400, "4", "", ""))
        val state = groupWith(unknownMember, noRate, otherCurrency)
        assertEquals(setOf("1", "2", "3"), state.incomplete.keys)
        assertEquals(setOf(0L), state.balances().values.toSet())
    }

    @Test
    fun groupCurrencyIsFixedFromTheFirstEntryOn() {
        val before = listOf(operation(1, Change.SetGroup("Old", "EUR")), operation(2, Change.SetGroup("New", "CZK")))
        assertEquals("CZK", groupStateOf(before).currency?.code)
        val after = before + operation(3, Change.SetEntry(expense())) + operation(4, Change.SetGroup("Newer", "EUR"))
        assertEquals("CZK", groupStateOf(after).currency?.code)
        assertEquals("Newer", groupStateOf(after).name)
    }

    @Test
    fun historyKeepsEditsDeletesAndRestores() {
        val first = expense(note = "first")
        val second = expense(note = "second", amount = 300)
        val operations = listOf(
            operation(1, Change.SetEntry(first)),
            operation(2, Change.SetEntry(second, basedOn = "op1")),
            operation(3, Change.DeleteEntry("e", basedOn = "op2")),
        )
        assertTrue(groupStateOf(operations).let { it.entries.isEmpty() && it.incomplete.isEmpty() })
        val versions = groupStateOf(operations + operation(4, Change.SetEntry(first, basedOn = "op3"))).history.getValue("e")
        assertEquals(listOf(first, second, null, first), versions.map { it.entry })
        assertTrue(versions.none { it.conflict })
    }

    @Test
    fun simultaneousEditsAreMarked() {
        val state = groupStateOf(
            listOf(
                operation(1, Change.SetEntry(expense())),
                operation(2, Change.SetEntry(expense(note = "mine"), basedOn = "op1"), id = "x", device = "phone 1"),
                operation(2, Change.SetEntry(expense(note = "yours"), basedOn = "op1"), id = "y", device = "phone 2"),
            ),
        )
        val versions = state.history.getValue("e")
        assertEquals("yours", versions.last().entry?.note)
        assertEquals(listOf(false, false, true), versions.map { it.conflict })
    }

    @Test
    fun remembersPhonesAndRelays() {
        val state = groupStateOf(
            listOf(
                operation(1, Change.SetPhone("a"), device = "phone 1"),
                operation(2, Change.SetRelays(listOf("x")), device = "phone 2"),
                operation(3, Change.SetRelays(listOf("y")), device = "phone 2"),
                operation(4, Change.SetRelays(listOf("y")), device = "phone 1"),
                operation(5, Change.SetPhone("b"), device = "phone 1"),
            ),
        )
        assertEquals(mapOf("phone 1" to "b", "phone 2" to null), state.devices)
        assertEquals(listOf("y"), state.relays)
        assertEquals(listOf("x"), state.formerRelays)
    }

    @Test
    fun changesFromNewerVersionsAskForAnUpdate() {
        assertFalse(groupWith(expense()).needsUpdate)
        assertTrue(groupStateOf(listOf(operation(1, Change.Unknown("photo")))).needsUpdate)
    }
}
