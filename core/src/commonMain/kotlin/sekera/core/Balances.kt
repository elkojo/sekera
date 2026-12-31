package sekera.core

/** Shares are calculated in millionths of the smallest unit, so that rounding cannot add up to anything visible. */
private const val PRECISION = 1_000_000L

/** Suggested payments of this many smallest units or less are not worth making. */
public const val IGNORED_LEFTOVER: Long = 5

/**
 * What each member gets back (positive) or owes (negative), in smallest units of the group's currency.
 * The balances always add up to zero. They are rounded only once, here at the end.
 */
public fun GroupState.balances(): Map<String, Long> {
    val fine = members.keys.sorted().associateWithTo(LinkedHashMap()) { big(0) }

    fun add(total: Big, parts: List<Part>, sign: Long) {
        val sorted = parts.sortedBy { it.member }
        split(total, sorted.map { it.value }).forEachIndexed { index, share ->
            fine[sorted[index].member] = fine.getValue(sorted[index].member) + share * big(sign)
        }
    }

    for (entry in entries.values) {
        val total = big(entry.conversion?.amount ?: entry.amount) * big(PRECISION)
        val sign = if (entry.kind == Kind.INCOME) -1L else 1L
        add(total, entry.paidBy, sign)
        add(total, entry.splitBetween, -sign)
    }

    val exact = fine.values.toList()
    val remainders = exact.map { (it % big(PRECISION) + big(PRECISION)) % big(PRECISION) }
    val roundedDown = exact.mapIndexed { index, value -> (value - remainders[index]) / big(PRECISION) }
    val rounded = roundedDown.giveUnits(big(0) - roundedDown.sum(), remainders)
    return fine.keys.zip(rounded.map { it.toString().toLong() }).toMap()
}

/** [from] should pay [amount] to [to], in smallest units of the group's currency. */
public data class Payment(val from: String, val to: String, val amount: Long)

/**
 * Who should pay whom. The largest debtor pays the largest creditor until everybody is settled,
 * which needs at most one payment fewer than there are members.
 */
public fun suggestPayments(balances: Map<String, Long>): List<Payment> {
    val open = balances.toMutableMap()
    val payments = mutableListOf<Payment>()
    while (open.isNotEmpty()) {
        val debtor = open.keys.minWith(compareBy({ open.getValue(it) }, { it }))
        val creditor = open.keys.minWith(compareBy({ -open.getValue(it) }, { it }))
        val amount = minOf(-open.getValue(debtor), open.getValue(creditor))
        if (amount <= IGNORED_LEFTOVER) break
        payments += Payment(debtor, creditor, amount)
        open[debtor] = open.getValue(debtor) + amount
        open[creditor] = open.getValue(creditor) - amount
    }
    return payments
}
