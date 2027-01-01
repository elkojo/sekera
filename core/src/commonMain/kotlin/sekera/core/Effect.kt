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
public fun GroupState.totalSpent(): Long = entries.values.sumOf {
    val amount = it.conversion?.amount ?: it.amount
    when (it.kind) {
        Kind.EXPENSE -> amount
        Kind.INCOME -> -amount
        Kind.REPAYMENT -> 0
    }
}
