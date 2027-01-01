package sekera.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CsvTest {
    private var next = 0
    private val newId = { "id${next++}" }
    private val header = "Who paid,Amount,Currency,For whom,Split amounts,Purpose,Category,Date & time,Timezone,Exchange rate,Converted amount,Type,Receipt\n"

    private fun balancesByName(state: GroupState) = state.balances().mapKeys { state.members.getValue(it.key).name }

    private fun CsvImport.state() = groupStateOf(
        listOf(operation(1, Change.SetGroup("G", currency.code))) + members.mapIndexed { i, m -> operation(2L + i, Change.SetMember(m)) } +
            entries.mapIndexed { i, e -> operation(1000L + i, Change.SetEntry(e)) },
    )

    @Test
    fun exportAndImportGiveTheSameGroup() {
        val random = Random(1)
        repeat(50) {
            val entries = List(12) { i ->
                val kind = Kind.entries[random.nextInt(3)]
                val amount = random.nextLong(10, 1_000_000)
                val foreign = random.nextBoolean()
                val people = listOf("a", "b", "c").shuffled(random)
                val first = random.nextLong(1, amount)
                val mode = if (kind == Kind.REPAYMENT) SplitMode.EQUAL else SplitMode.entries[random.nextInt(3)]
                val split = when {
                    kind == Kind.REPAYMENT -> listOf(Part(people[1], 1))
                    mode == SplitMode.EQUAL -> people.map { Part(it, 1) }
                    mode == SplitMode.WEIGHT -> people.map { Part(it, random.nextLong(1, 9)) }
                    else -> listOf(Part(people[0], first), Part(people[1], amount - first))
                }
                val paid = if (kind == Kind.REPAYMENT || random.nextBoolean()) listOf(Part(people[0], amount)) else listOf(Part(people[0], first), Part(people[2], amount - first))
                expense(
                    "e$i", amount, if (foreign) "EUR" else "CZK", paid, mode, split, kind,
                    if (foreign) Conversion("CZK", convert(amount, eur, czk, "24.508")!!, "24.508", "2026-08-01", "manual") else null,
                    listOf("Oběd; \"U lípy\", 2×\nx", "=1+1", "'=2", "-", "").random(random),
                ).copy(time = random.nextLong(0, 4_000_000_000) * 1000)
            }
            val state = groupWith(*entries.toTypedArray())
            val read = importCsv(state.exportCsv(), newId)!!
            assertTrue(read.unreadable.isEmpty())
            assertEquals("CZK", read.currency.code)
            val names = read.members.associate { it.id to it.name }
            fun Entry.plain(name: (String) -> String) = copy(
                id = "", paidBy = paidBy.map { Part(name(it.member), it.value) }.sortedBy { it.member },
                splitBetween = splitBetween.map { Part(name(it.member), it.value) }.sortedBy { it.member },
            )
            assertEquals(entries.sortedWith(compareBy({ it.time }, { it.id })).map { e -> e.plain { it } }, read.entries.map { e -> e.plain(names::getValue) })
        }
    }

    @Test
    fun formulasAreNotRunBySpreadsheets() {
        assertTrue("\"'=1+1\"" in groupWith(expense(note = "=1+1")).exportCsv())
    }

    @Test
    fun peopleWithTheSameNameStayApart() {
        val state = groupWith(expense()).let { it.copy(members = it.members.mapValues { (_, m) -> m.copy(name = "Eva") }) }
        assertEquals(listOf("Eva", "Eva (2)"), importCsv(state.exportCsv(), newId)!!.members.map { it.name }.sorted())
    }

    @Test
    fun foreignFormat() {
        val read = importCsv(
            header +
                "\"Anna\",\"100\",\"CZK\",\"Anna;Bob;Cyril\",\"33.33;33.33;33.33\",\"Lunch\",\" \",\"2026-08-10 18:16:47\",\"+02:00\",\"\",\"100\",\"expense\",\"\"\n" +
                "\"Bob\",\"10\",\"EUR\",\"Anna;Bob\",\"6.67;3.33\",\"\",\" \",\"2026-08-11 08:00:00\",\"\",\"CZK:0.0412\",\"242.72\",\"expense\",\"\"\n" +
                "\"Cyril\",\"20\",\"CZK\",\"Anna\",\"20\",\"\",\" \",\"2026-08-12 08:00:00\",\"\",\"\",\"20\",\"transfer\",\"\"\n" +
                "\"Zed\",\"x\",\"CZK\",\"Anna\",\"20\",\"\",\" \",\"2026-08-12 08:00:00\",\"\",\"\",\"20\",\"expense\",\"\"\n",
            newId,
        )!!
        assertEquals("CZK", read.currency.code)
        assertEquals(listOf("Anna", "Bob", "Cyril"), read.members.map { it.name })
        assertEquals(listOf(5), read.unreadable)
        val (lunch, foreign, back) = read.entries
        assertEquals(SplitMode.EQUAL, lunch.splitMode)
        assertEquals(1_786_385_807_000, lunch.time)
        assertEquals(SplitMode.WEIGHT, foreign.splitMode)
        assertEquals(setOf(1L, 2L), foreign.splitBetween.map { it.value }.toSet())
        assertEquals(24272, foreign.conversion!!.amount)
        assertEquals(24272, convert(1000, eur, czk, foreign.conversion.rate))
        assertEquals(Kind.REPAYMENT, back.kind)
        assertEquals(0, balancesByName(read.state()).values.sum())
    }

    @Test
    fun sharesWithoutSimpleWeightsAreKept() {
        val read = importCsv(header + "Anna,100,CZK,Anna;Bob,12.34;87.65,,,2026-08-10 18:16:47,,,100,expense,\n", newId)!!
        assertEquals(SplitMode.EXACT, read.entries.single().splitMode)
        assertEquals(setOf(1234L, 8766L), read.entries.single().splitBetween.map { it.value }.toSet())
        assertNull(importCsv(header + "Anna,100,CZK,Anna;Bob,12.34;50,,,2026-08-10 18:16:47,,,100,expense,\n", newId), "shares far from the total")
    }

    @Test
    fun otherFilesAreRefused() {
        for (text in listOf("", "hello", "a,b\n1,2\n", header, "\"" + header)) assertNull(importCsv(text, newId), text)
    }

    @Test
    fun times() {
        for (text in listOf("1970-01-01 00:00:00", "2000-02-29 23:59:59", "2026-12-31 12:00:01", "2100-03-01 00:00:00")) {
            assertEquals(text, formatTime(assertNotNull(parseTime(text))))
        }
        assertEquals(0, parseTime("1970-01-01"))
        for (text in listOf("2026-02-30", "2026-13-01", "01.02.2026", "")) assertNull(parseTime(text), text)
    }
}
