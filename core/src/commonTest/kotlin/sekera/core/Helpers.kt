package sekera.core

internal val czk = Currency.of("CZK")!!
internal val eur = Currency.of("EUR")!!
internal val jpy = Currency.of("JPY")!!
internal val sat = Currency.of("SAT")!!

internal fun expense(
    id: String = "e",
    amount: Long = 100,
    currency: String = "CZK",
    paidBy: List<Part> = listOf(Part("a", amount)),
    splitMode: SplitMode = SplitMode.EQUAL,
    splitBetween: List<Part> = listOf(Part("a", 1), Part("b", 1)),
    kind: Kind = Kind.EXPENSE,
    conversion: Conversion? = null,
    note: String = "",
) = Entry(id, kind, amount, currency, paidBy, splitMode, splitBetween, conversion, note)

internal fun operation(clock: Long, change: Change, id: String = "op$clock", device: String = "phone") =
    Operation(id, device, clock, clock, 0, change)

/** A CZK group with members a, b, c and the given entries. */
internal fun groupWith(vararg entries: Entry): GroupState = groupStateOf(
    listOf(operation(1, Change.SetGroup("Group", "CZK"))) +
        listOf("a", "b", "c").mapIndexed { i, id -> operation(2L + i, Change.SetMember(Member(id, id))) } +
        entries.mapIndexed { i, entry -> operation(5L + i, Change.SetEntry(entry)) },
)
