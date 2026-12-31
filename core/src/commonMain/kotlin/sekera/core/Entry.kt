package sekera.core

import kotlinx.serialization.Serializable

/** Somebody in the group, with or without the app. A couple can have weight 2. */
@Serializable
public data class Member(
    val id: String,
    val name: String,
    val weight: Long = 1,
    val active: Boolean = true,
)

public enum class Kind {
    EXPENSE,

    /** Money that came in, such as a returned deposit. Works like a negative expense. */
    INCOME,

    /** One member paid another one back. */
    REPAYMENT,
}

public enum class SplitMode { EQUAL, WEIGHT, EXACT }

/** What one member paid or owes: an amount in smallest units, or a weight. */
@Serializable
public data class Part(val member: String, val value: Long)

/**
 * The value of an entry in the group's currency. It is stored with the entry, so that later changes
 * of the exchange rate never move old balances.
 */
@Serializable
public data class Conversion(
    /** Code of the group's currency. */
    val to: String,
    /** In smallest units of [to]. */
    val amount: Long,
    /** Decimal text: units of [to] for one unit of the entry's currency. */
    val rate: String,
    /** Day of the rate, such as "2026-12-31". */
    val date: String,
    /** Where the rate came from, such as "frankfurter" or "manual". */
    val source: String,
)

@Serializable
public data class Entry(
    val id: String,
    val kind: Kind,
    /** In smallest units of [currency]. Always positive. */
    val amount: Long,
    val currency: String,
    /** Amounts in smallest units. They add up to [amount]. */
    val paidBy: List<Part>,
    val splitMode: SplitMode,
    /** Weights. For [SplitMode.EQUAL] all are 1, for [SplitMode.EXACT] they are amounts that add up to [amount]. */
    val splitBetween: List<Part>,
    /** Needed exactly when [currency] is not the group's currency. */
    val conversion: Conversion? = null,
    val note: String = "",
    /** Milliseconds since 1970, UTC. */
    val time: Long = 0,
) {
    /** The share of each member in the entry's currency, rounded. For display only: balances do not use it. */
    public fun shares(): List<Part> {
        val sorted = splitBetween.sortedBy { it.member }
        return split(big(amount), sorted.map { it.value })
            .mapIndexed { index, share -> Part(sorted[index].member, share.toString().toLong()) }
    }

    /** False for entries that make no sense on their own. Every version of the app must decide the same. */
    public fun isWellFormed(): Boolean {
        if (amount !in 1..MAX_AMOUNT || Currency.of(currency) == null) return false
        if (!paidBy.isWellFormed() || !splitBetween.isWellFormed()) return false
        if (paidBy.sumOf { it.value } != amount) return false
        when (splitMode) {
            SplitMode.EQUAL -> if (splitBetween.any { it.value != 1L }) return false
            SplitMode.EXACT -> if (splitBetween.sumOf { it.value } != amount) return false
            SplitMode.WEIGHT -> Unit
        }
        if (kind == Kind.REPAYMENT) {
            if (paidBy.size != 1 || splitBetween.size != 1) return false
            if (paidBy.single().member == splitBetween.single().member) return false
        }
        return conversion == null || conversion.isWellFormed()
    }

    private fun Conversion.isWellFormed() =
        to != currency && Currency.of(to) != null && amount in 0..MAX_AMOUNT && Rate.parse(rate) != null

    private fun List<Part>.isWellFormed() =
        isNotEmpty() && all { it.value in 1..MAX_AMOUNT } && distinctBy { it.member }.size == size
}
