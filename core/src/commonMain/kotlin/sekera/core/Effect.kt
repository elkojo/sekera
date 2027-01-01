package sekera.core

/**
 * How this entry changes the balance of [member], in smallest units of the group's currency. Null if [member] has no
 * part in it. Rounded, so for display only: balances do not use it.
 */
public fun Entry.effectOn(member: String): Long? {
    val total = big(conversion?.amount ?: amount)
    fun part(parts: List<Part>): Long? {
        val sorted = parts.sortedBy { it.member }
        val index = sorted.indexOfFirst { it.member == member }
        return if (index < 0) null else split(total, sorted.map { it.value })[index].toString().toLong()
    }
    val paid = part(paidBy)
    val share = part(splitBetween)
    if (paid == null && share == null) return null
    return ((paid ?: 0) - (share ?: 0)) * if (kind == Kind.INCOME) -1 else 1
}

/** What the group has spent: expenses minus incomes, in smallest units of its currency. Repayments do not count. */
public fun GroupState.totalSpent(): Long = entries.values.totalSpent()

public fun Iterable<Entry>.totalSpent(): Long = sumOf {
    val amount = it.conversion?.amount ?: it.amount
    when (it.kind) {
        Kind.EXPENSE -> amount
        Kind.INCOME -> -amount
        Kind.REPAYMENT -> 0
    }
}

/** Where the balance of a member comes from: [paid] - [share] + [repaid] is always exactly the [balance]. */
public data class Statement(
    /** Paid for the group, minus incomes received for it. */
    val paid: Long,
    /** The member's part of what the group spent. */
    val share: Long,
    /** Repayments made, minus repayments received. */
    val repaid: Long,
    val balance: Long,
)

public fun GroupState.statement(member: String): Statement {
    var paid = big(0)
    var repaid = 0L
    // In millionths, like the balances.
    val precision = big(1_000_000)
    for (entry in entries.values) {
        if (entry.kind == Kind.REPAYMENT) {
            repaid += entry.effectOn(member) ?: 0
            continue
        }
        val sorted = entry.paidBy.sortedBy { it.member }
        val index = sorted.indexOfFirst { it.member == member }
        if (index < 0) continue
        val part = split(big(entry.conversion?.amount ?: entry.amount) * precision, sorted.map { it.value })[index]
        paid = if (entry.kind == Kind.INCOME) paid - part else paid + part
    }
    val half = precision / big(2)
    val rounded = ((if (paid < big(0)) paid - half else paid + half) / precision).toString().toLong()
    val balance = balances()[member] ?: 0
    // Calculated from the rest, so that the numbers on the screen always add up.
    return Statement(rounded, rounded + repaid - balance, repaid, balance)
}
