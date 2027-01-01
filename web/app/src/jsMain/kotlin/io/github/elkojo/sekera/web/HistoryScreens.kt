package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.Group
import kotlinx.browser.window
import org.w3c.dom.HTMLElement
import sekera.core.Change
import sekera.core.Entry
import sekera.core.IGNORED_LEFTOVER
import sekera.core.effectOn
import sekera.core.statement

/** Every version of an entry, the newest first. */
fun HTMLElement.historyScreen(app: App, group: Group, id: String) {
    val currency = group.currency
    val versions = group.state.history[id].orEmpty()
    top(app, t("history"), "/g/${group.id}")
    if (currency == null) return
    for (version in versions.reversed()) add("section", "version") {
        val entry = version.entry
        val what = if (entry == null) "was_deleted" else if (version === versions.first()) "was_created" else "was_changed"
        add("h2", text = listOfNotNull(t(what), group.authorOf(version.device), displayDateTime(version.time)).joinToString(" · "))
        if (version.conflict) add("p", "bad small", t("conflict"))
        if (entry == null) return@add
        entryRow(group, entry, currency)
        if (entry != versions.last().entry) button(t("restore"), "plain") {
            app.asMember(group) {
                app.change(group.id, listOf(Change.SetEntry(entry, basedOn = versions.last().operation))) { window.scrollTo(0.0, 0.0) }
            }
        }
    }
}

/** Entries that are gone, as they were before, the last one deleted first. */
fun deletedEntries(group: Group): List<Entry> = group.state.history.values.filter { it.last().entry == null }
    .sortedByDescending { it.last().time }.mapNotNull { versions -> versions.lastOrNull { it.entry != null }?.entry }

fun HTMLElement.deletedScreen(app: App, group: Group) {
    top(app, t("deleted_entries"), "/g/${group.id}")
    val currency = group.currency ?: return
    val deleted = deletedEntries(group)
    if (deleted.isEmpty()) add("main") { add("p", text = t("no_deleted")) }
    for (entry in deleted) entryRow(group, entry, currency) { app.open("/g/${group.id}/history/${entry.id}") }
}

/** Where the balance of [member] comes from. */
fun HTMLElement.statementScreen(app: App, group: Group, member: String) {
    top(app, group.nameOf(member), "/g/${group.id}/balances", t("why_balance"))
    val currency = group.currency ?: return
    val statement = group.state.statement(member)
    add("main") {
        fun sum(text: String, amount: Long, classes: String = "") = add("p", "sum $classes") {
            add("span", text = t(text))
            add("span", text = signed(amount, currency))
        }
        sum("paid_for_group", statement.paid)
        sum("own_share", -statement.share)
        if (statement.repaid != 0L) sum("repayments", statement.repaid)
        sum("balance", statement.balance, "total " + tone(statement.balance))
        add("p", text = t(if (statement.balance > IGNORED_LEFTOVER) "balance_positive" else if (statement.balance < -IGNORED_LEFTOVER) "balance_negative" else "settled"))
        add("p", "soft small", t("few_payments"))
    }
    val entries = group.state.entries.values.filter { it.effectOn(member) != null }.sortedWith(compareByDescending<Entry> { it.time }.thenBy { it.id })
    months(app, group, entries, currency, member)
}
