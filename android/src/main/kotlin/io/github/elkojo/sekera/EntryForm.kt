package io.github.elkojo.sekera

import sekera.core.Conversion
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.Kind
import sekera.core.Part
import sekera.core.Payment
import sekera.core.SplitMode
import sekera.core.convert
import sekera.core.formatAmount
import sekera.core.parseAmount
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the user has typed so far. Turns into an [Entry] when it is complete. */
data class EntryForm(
    val id: String,
    /** The latest version when editing began, or null for a new entry. */
    val basedOn: String?,
    val groupCurrency: Currency,
    val kind: Kind,
    val note: String,
    val amount: String,
    val currency: Currency,
    val rate: String,
    /** "manual", or the service that the rate came from. */
    val rateSource: String,
    /** The day of the rate. Null means the day of the entry. */
    val rateDate: String?,
    val time: Long,
    /** With one payer the amount is taken from [amount]. */
    val severalPayers: Boolean,
    val payer: String?,
    val paid: Map<String, String>,
    val receiver: String?,
    val splitMode: SplitMode,
    val sharing: Set<String>,
    val weights: Map<String, String>,
    val exact: Map<String, String>,
) {
    enum class Problem { AMOUNT, RATE, PAYER, PAID_TOTAL, RECEIVER, NOBODY, WEIGHTS, EXACT_TOTAL }

    val isForeign get() = currency != groupCurrency
    val total: Long? get() = parseAmount(amount, currency)?.takeIf { it > 0 }
    val converted: Long? get() = total?.let { convert(it, currency, groupCurrency, plainRate) }
    val paidTotal: Long get() = paid.values.sumOf { parseAmount(it, currency) ?: 0 }
    val exactTotal: Long get() = sharing.sumOf { parseAmount(exact[it].orEmpty(), currency) ?: 0 }
    val day: LocalDate get() = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
    private val plainRate get() = rate.trim().replace(',', '.')

    val problem: Problem?
        get() = when {
            total == null -> Problem.AMOUNT
            isForeign && converted == null -> Problem.RATE
            kind == Kind.REPAYMENT -> when {
                payer == null -> Problem.PAYER
                receiver == null || receiver == payer -> Problem.RECEIVER
                else -> null
            }
            severalPayers && (paid.values.any { it.isNotBlank() && parseAmount(it, currency) == null } || paidTotal != total) -> Problem.PAID_TOTAL
            !severalPayers && payer == null -> Problem.PAYER
            sharing.isEmpty() -> Problem.NOBODY
            splitMode == SplitMode.WEIGHT && sharing.any { weightOf(it) == null } -> Problem.WEIGHTS
            splitMode == SplitMode.EXACT &&
                (sharing.any { exact[it].orEmpty().isNotBlank() && parseAmount(exact[it].orEmpty(), currency) == null } || exactTotal != total) ->
                Problem.EXACT_TOTAL
            else -> null
        }

    private fun weightOf(member: String) = weights[member]?.trim()?.toLongOrNull()?.takeIf { it in 1..1000 }

    fun withTypedRate(text: String) = copy(rate = text, rateSource = MANUAL, rateDate = null)

    /** Null while there is a [problem]. */
    fun toEntry(): Entry? {
        val total = total
        if (problem != null || total == null) return null
        val repayment = kind == Kind.REPAYMENT
        val paidBy = if (severalPayers && !repayment) {
            paid.mapNotNull { (member, text) -> parseAmount(text, currency)?.takeIf { it > 0 }?.let { Part(member, it) } }
        } else {
            listOf(Part(payer!!, total))
        }
        val split = when {
            repayment -> listOf(Part(receiver!!, 1))
            splitMode == SplitMode.EQUAL -> sharing.map { Part(it, 1) }
            splitMode == SplitMode.WEIGHT -> sharing.map { Part(it, weightOf(it)!!) }
            else -> sharing.mapNotNull { m -> parseAmount(exact[m].orEmpty(), currency)?.takeIf { it > 0 }?.let { Part(m, it) } }
        }
        val conversion = if (isForeign) {
            Conversion(groupCurrency.code, converted!!, plainRate, rateDate ?: day.toString(), rateSource)
        } else {
            null
        }
        return Entry(
            id, kind, total, currency.code, paidBy.sortedBy { it.member }, if (repayment) SplitMode.EQUAL else splitMode,
            split.sortedBy { it.member }, conversion, note.trim(), time,
        ).takeIf { it.isWellFormed() }
    }

    companion object {
        const val MANUAL = "manual"

        fun new(group: Group, now: Long = System.currentTimeMillis()): EntryForm {
            val members = group.activeMembers
            return EntryForm(
                id = randomId(), basedOn = null, groupCurrency = group.currency!!, kind = Kind.EXPENSE, note = "", amount = "",
                currency = group.currency!!, rate = "", rateSource = MANUAL, rateDate = null, time = now, severalPayers = false,
                payer = group.me?.takeIf { me -> members.any { it.id == me } }, paid = emptyMap(), receiver = null,
                splitMode = if (members.all { it.weight == 1L }) SplitMode.EQUAL else SplitMode.WEIGHT,
                sharing = members.map { it.id }.toSet(), weights = defaultWeights(group), exact = emptyMap(),
            )
        }

        fun repayment(group: Group, payment: Payment): EntryForm = new(group).copy(
            kind = Kind.REPAYMENT, payer = payment.from, receiver = payment.to, amount = formatAmount(payment.amount, group.currency!!),
        )

        fun edit(group: Group, entry: Entry): EntryForm {
            val currency = Currency.of(entry.currency)!!
            val between = entry.splitBetween
            return new(group).copy(
                id = entry.id, basedOn = group.state.history[entry.id]?.last()?.operation, kind = entry.kind, note = entry.note,
                amount = formatAmount(entry.amount, currency), currency = currency, rate = entry.conversion?.rate.orEmpty(),
                rateSource = entry.conversion?.source ?: MANUAL, rateDate = entry.conversion?.date, time = entry.time,
                severalPayers = entry.paidBy.size > 1, payer = entry.paidBy.singleOrNull()?.member,
                paid = entry.paidBy.associate { it.member to formatAmount(it.value, currency) },
                receiver = between.first().member.takeIf { entry.kind == Kind.REPAYMENT },
                splitMode = entry.splitMode, sharing = between.map { it.member }.toSet(),
                weights = defaultWeights(group) +
                    if (entry.splitMode == SplitMode.WEIGHT) between.associate { it.member to "${it.value}" } else emptyMap(),
                exact = if (entry.splitMode == SplitMode.EXACT) between.associate { it.member to formatAmount(it.value, currency) } else emptyMap(),
            )
        }

        private fun defaultWeights(group: Group) = group.state.members.values.associate { it.id to "${it.weight}" }

        /** The rate last used for this currency in the group, as a starting point. */
        fun lastRate(group: Group, currency: Currency): String = group.state.entries.values
            .filter { it.currency == currency.code && it.conversion != null }.maxByOrNull { it.time }?.conversion?.rate.orEmpty()
    }
}
