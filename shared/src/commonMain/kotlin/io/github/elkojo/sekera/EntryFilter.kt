package io.github.elkojo.sekera

import sekera.core.Currency
import sekera.core.Entry
import sekera.core.formatAmount

/** Which entries of a group to show. */
data class EntryFilter(val search: String = "", val person: String? = null, val currency: String? = null) {
    val isActive get() = this != EntryFilter()

    fun matches(group: Group, entry: Entry): Boolean =
        (currency == null || entry.currency == currency) && (person == null || (entry.paidBy + entry.splitBetween).any { it.member == person }) && containsWords(group, entry)

    /** Every word has to appear in the purpose, a name, the amount or the currency. */
    private fun containsWords(group: Group, entry: Entry): Boolean {
        if (search.isBlank()) return true
        val amount = formatAmount(entry.amount, Currency.of(entry.currency)!!)
        val names = (entry.paidBy + entry.splitBetween).map { group.nameOf(it.member) }
        val text = plain((listOf(entry.note, amount, amount.replace('.', ','), entry.currency) + names).joinToString("\n"))
        return search.trim().split(Regex("\\s+")).all { plain(it) in text }
    }

    companion object {
        /** With fewer entries a search field would only be in the way. */
        const val SEARCH_FROM = 10
    }
}

/** So that "obed" finds "Oběd". */
private fun plain(text: String) = decomposed(text).replace(Regex("\\p{Mn}+"), "").lowercase()
