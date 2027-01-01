package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.EntryForm
import io.github.elkojo.sekera.EntryForm.Problem
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.RateException
import io.github.elkojo.sekera.Rates
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import sekera.core.Change
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Payment
import sekera.core.SplitMode
import sekera.core.formatAmount
import kotlin.js.Date

/**
 * The form for one entry. All rules are in [EntryForm], which the Android app uses as well.
 * Typing only updates the calculated texts. Everything is drawn again only when other fields are needed.
 */
class EntryScreen(private val app: App, private val group: Group, private val root: HTMLElement, id: String?, query: String) {
    private val existing = group.state.entries[id] ?: group.state.incomplete[id]
    private val start = when {
        existing != null -> EntryForm.edit(group, existing)
        query.startsWith("copy&") -> group.state.entries[query.removePrefix("copy&")]?.let { EntryForm.copyOf(group, it) } ?: EntryForm.new(group)
        query.isNotEmpty() -> query.split('&').let { EntryForm.repayment(group, Payment(it[0], it.getOrElse(1) { "" }, it.getOrElse(2) { "" }.toLongOrNull() ?: 0)) }
        else -> EntryForm.new(group)
    }
    private var form = start
    private var tried = false
    private var request: Job? = null
    private var rateFailed = false
    private val parent = "/g/${group.id}"

    // Somebody inactive stays visible in entries that already include them.
    private val members = (start.sharing + start.paid.keys + setOfNotNull(start.payer, start.receiver))
        .let { involved -> group.state.members.values.filter { it.active || it.id in involved }.sortedBy { it.name.lowercase() } }

    /** Write calculated texts into what is on the screen. */
    private val updates = mutableListOf<() -> Unit>()

    init {
        app.unsaved = { form != start }
        draw()
    }

    private fun set(change: EntryForm.() -> EntryForm) {
        form = form.change()
        updates.forEach { it() }
    }

    private fun setAndDraw(change: EntryForm.() -> EntryForm) {
        form = form.change()
        draw()
    }

    private fun HTMLElement.calculated(classes: String = "", tag: String = "p", text: () -> String?) {
        val element = add(tag, classes)
        val update = {
            val new = text()
            element.textContent = new.orEmpty()
            if (tag == "p") element.hidden = new == null
        }
        update()
        updates += update
    }

    private fun draw() {
        updates.clear()
        root.textContent = ""
        root.top(app, t(if (existing == null) "new_entry" else "edit_entry"), parent) { button(t("save"), "main") { save() } }
        root.add("main") {
            choices(t("new_entry"), Kind.entries.map { it to t(kindName(it)) }, form.kind) { setAndDraw { copy(kind = it) } }
            calculated("bad") { form.problem?.takeIf { tried }?.let { t(textOf(it)) } }
            amount()
            if (form.isForeign) rate()
            input(t("note"), form.note) { set { copy(note = it.take(500)) } }.maxLength = 500
            input(t("date"), localText(form.time), "datetime-local") { text ->
                // An emptied field gives no time. The old one stays.
                val time = Date(text).getTime()
                if (!time.isNaN()) {
                    val day = form.day
                    set { copy(time = time.toLong()) }
                    // A rate that somebody typed stays as it is.
                    if (form.day != day && form.rateSource != EntryForm.MANUAL) fetchRate()
                }
            }
            if (form.kind == Kind.REPAYMENT) {
                people("from", form.payer) { setAndDraw { copy(payer = it) } }
                people("to", form.receiver) { setAndDraw { copy(receiver = it) } }
            } else {
                payers()
                shares()
            }
            if (existing != null) {
                button(t("history"), "wide") { app.leave { app.open("$parent/history/${existing.id}") } }
                if (existing.id in group.state.entries) button(t("copy"), "wide") { app.leave { app.asMember(group) { app.replace("/g/${group.id}/new?copy&${existing.id}") } } }
                button(t("delete"), "bad wide") { delete(existing) }
            }
        }
    }

    private fun localText(time: Long): String {
        val shifted = Date(time.toDouble() - Date(time.toDouble()).getTimezoneOffset() * 60_000.0)
        return shifted.toISOString().take(16)
    }

    private fun HTMLElement.amount() {
        lateinit var field: HTMLInputElement
        add("div", "pair") {
            field = input(t("amount"), form.amount, mode = "decimal") { set { copy(amount = it.take(200)) } }
            val recent = listOf(form.groupCurrency.code) + group.state.entries.values.sortedByDescending { it.time }.map { it.currency } + listOf("CZK", "EUR", "SAT", "USD", "PLN")
            val codes = (listOf(form.currency.code) + recent + Currency.all.map { it.code }.sorted()).distinct()
            select(t("currency"), codes.map { it to if (it == form.currency.code) it else "$it  ${currencyName(it)}" }, form.currency.code) { code ->
                stopRequest()
                setAndDraw { Currency.of(code)!!.let { copy(currency = it).withTypedRate(EntryForm.lastRate(group, it)) } }
                fetchRate()
            }
        }
        calculated("soft") { if (form.isSum) "= " + display(form.total!!, form.currency) else null }
        // The number keyboards of most phones have no such keys.
        add("div", "choices") {
            for ((sign, name) in listOf("+" to "plus", "−" to "minus", "×" to "times", "÷" to "divided")) {
                button(sign, "plain") {
                    if (form.amount.trimEnd().lastOrNull()?.isDigit() == true) {
                        set { copy(amount = amount.trimEnd() + " $sign ") }
                        field.value = form.amount
                    }
                    field.focus()
                }.setAttribute("aria-label", t(name))
            }
        }
    }

    private fun HTMLElement.rate() {
        lateinit var rate: HTMLInputElement
        lateinit var charged: HTMLInputElement
        rate = input(t("rate", form.groupCurrency.code, form.currency.code), form.rate, mode = "decimal") { stopRequest(); set { withTypedRate(it) } }
        calculated("soft") { form.converted?.takeIf { form.charged.isBlank() }?.let { "= " + display(it, form.groupCurrency) } }
        charged = input(t("charged", form.groupCurrency.code), form.charged, mode = "decimal") { stopRequest(); set { withCharged(it) } }
        // Only if it differs, because setting a value can move the cursor.
        updates += {
            if (rate.value != form.rate) rate.value = form.rate
            if (charged.value != form.charged) charged.value = form.charged
        }
        add("p", "soft small", t("charged_help"))
        switch(t("automatic_rates"), Settings.automaticRates) {
            Settings.automaticRates = it
            stopRequest()
            set { this }
            fetchRate()
        }
        val state = add("p", "small")
        state.setAttribute("aria-live", "polite")
        val update = {
            state.className = if (rateFailed) "small bad" else "small soft"
            state.textContent = when {
                !Settings.automaticRates -> t("automatic_rates_help")
                request != null -> t("rate_loading")
                rateFailed -> t("rate_failed")
                form.rateSource == Rates.SOURCE -> t("rate_from", form.rateDate?.let { displayDate(Date("${it}T12:00").getTime().toLong()) }.orEmpty())
                else -> t("rate_typed")
            }
        }
        update()
        updates += update
    }

    private fun stopRequest() {
        request?.cancel()
        request = null
        rateFailed = false
    }

    private fun fetchRate() {
        stopRequest()
        if (!Settings.automaticRates || !form.isForeign) return
        request = app.scope.launch {
            val found = try {
                rates.get(form.currency, form.groupCurrency, form.day)
            } catch (_: RateException) {
                null
            }
            request = null
            rateFailed = found == null
            // An automatic rate of another day must not pass for the right one.
            set { if (found == null) withTypedRate(rate) else copy(rate = found.rate, charged = "", rateDate = found.date, rateSource = Rates.SOURCE) }
        }
        set { this }
    }

    private fun HTMLElement.people(title: String, chosen: String?, extra: Pair<String, () -> Unit>? = null, choose: (String) -> Unit) {
        add("h2", text = t(title))
        choices(t(title), members.map { it.id to it.name } + listOfNotNull(extra?.let { "" to it.first }), chosen) { if (it.isEmpty()) extra!!.second() else choose(it) }
    }

    private fun HTMLElement.payers() {
        val title = if (form.kind == Kind.INCOME) "received_by" else "paid_by"
        if (!form.severalPayers) {
            val several = t("several_people") to {
                setAndDraw { copy(severalPayers = true, paid = listOfNotNull(payer?.let { it to (total?.let { sum -> formatAmount(sum, currency) } ?: "") }).toMap()) }
            }
            people(title, form.payer, several) { setAndDraw { copy(payer = it) } }
            return
        }
        add("h2", text = t(title))
        choices(t(title), listOf(true to t("several_people")), true) { setAndDraw { copy(severalPayers = false) } }
        for (member in members) share {
            add("label", text = member.name)
            amountOf(member, form.paid[member.id], member.name) { set { copy(paid = paid + (member.id to it)) } }
        }
        calculated { t("sum_of", display(form.paidTotal, form.currency), display(form.total ?: 0, form.currency)) }
    }

    private fun HTMLElement.share(build: HTMLElement.() -> Unit) = add("div", "share", build = build)

    private fun HTMLElement.amountOf(member: Member, value: String?, name: String, mode: String = "decimal", change: (String) -> Unit) =
        input(null, value.orEmpty(), mode = mode, change = change).setAttribute("aria-label", if (name == member.name) name else "$name, ${member.name}")

    private fun HTMLElement.shares() {
        add("h2", text = t("split"))
        choices(t("split"), listOf(SplitMode.EQUAL to t("equally"), SplitMode.WEIGHT to t("by_weight"), SplitMode.EXACT to t("exactly")), form.splitMode) { setAndDraw { copy(splitMode = it) } }
        if (members.size > 2) {
            button(t("all"), "plain") { setAndDraw { copy(sharing = members.filter { it.active }.map { it.id }.toSet()) } }
            button(t("none"), "plain") { setAndDraw { copy(sharing = emptySet()) } }
        }
        if (form.splitMode == SplitMode.EQUAL && members.size > 1) {
            choices(t("extras"), listOf(true to t("extras")), form.extras != null) { setAndDraw { copy(extras = if (extras == null) emptyMap() else null) } }
            if (form.extras != null) add("p", "soft small", t("extras_help"))
        }
        for (member in members) share {
            val included = member.id in form.sharing
            add("label") {
                val box = input(null, "", "checkbox") {}
                box.checked = included
                box.onchange = { setAndDraw { copy(sharing = if (included) sharing - member.id else sharing + member.id) } }
                add("span", text = member.name)
            }
            if (included) when (form.splitMode) {
                SplitMode.EQUAL -> if (form.extras != null) amountOf(member, form.extras?.get(member.id), t("extra")) { set { copy(extras = extras.orEmpty() + (member.id to it)) } }.also { hint(t("extra")) }
                SplitMode.WEIGHT -> amountOf(member, form.weights[member.id], t("weight"), "numeric") { set { copy(weights = weights + (member.id to it)) } }.also { hint(t("weight")) }
                SplitMode.EXACT -> amountOf(member, form.exact[member.id], member.name) { set { copy(exact = exact + (member.id to it)) } }
            }
            if (form.splitMode != SplitMode.EXACT) calculated(tag = "output") {
                form.toEntry()?.shares()?.find { it.member == member.id }?.let { display(it.value, form.currency) }
            }
        }
        if (form.splitMode != SplitMode.EXACT) return
        calculated { t("sum_of", display(form.exactTotal, form.currency), display(form.total ?: 0, form.currency)) }
        calculated("soft small") { if (form.left > 0) t("give_rest", display(form.left, form.currency)) else null }
        if (form.left > 0) choices(t("give_rest", ""), members.map { it.id to it.name }, null) { setAndDraw { withRestFor(it) } }
    }

    /** Says what the field is for while it is empty. */
    private fun HTMLElement.hint(text: String) = (lastElementChild as HTMLInputElement).let { it.placeholder = text }

    private fun save() {
        tried = true
        updates.forEach { it() }
        val entry = form.toEntry()
        if (entry == null) {
            kotlinx.browser.window.scrollTo(0.0, 0.0)
            return
        }
        val similar = if (existing == null) form.similarIn(group) else null
        if (similar == null) store(entry) else {
            val what = listOf(similar.note, display(similar.amount, form.currency), similar.paidBy.joinToString { group.nameOf(it.member) }, displayDate(similar.time))
            ask(t("duplicate"), t("duplicate_help", what.filter(String::isNotEmpty).joinToString(" · ")), t("save_anyway")) { store(entry) }
        }
    }

    private fun store(entry: Entry) = app.asMember(group) {
        app.change(group.id, listOf(Change.SetEntry(entry, form.basedOn))) { close() }
    }

    private fun close() {
        app.unsaved = { false }
        app.back(parent)
    }

    private fun delete(entry: Entry) = app.asMember(group) {
        val basedOn = form.basedOn ?: return@asMember
        app.change(group.id, listOf(Change.DeleteEntry(entry.id, basedOn))) {
            close()
            toast(t("entry_deleted"), t("undo")) {
                val latest = app.groups.all.value?.get(group.id)?.state?.history?.get(entry.id)?.last()?.operation
                app.change(group.id, listOf(Change.SetEntry(entry, latest)))
            }
        }
    }

    private fun textOf(problem: Problem) = when (problem) {
        Problem.AMOUNT -> "problem_amount"
        Problem.RATE -> "problem_rate"
        Problem.PAYER -> "problem_payer"
        Problem.PAID_TOTAL -> "problem_paid_total"
        Problem.RECEIVER -> "problem_receiver"
        Problem.NOBODY -> "problem_nobody"
        Problem.WEIGHTS -> "problem_weights"
        Problem.EXACT_TOTAL -> "problem_exact_total"
        Problem.EXTRAS -> "problem_extras"
    }
}
