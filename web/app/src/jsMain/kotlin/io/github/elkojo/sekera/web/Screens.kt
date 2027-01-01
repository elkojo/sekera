package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.DEFAULT_RELAYS
import io.github.elkojo.sekera.EntryFilter
import io.github.elkojo.sekera.EntryForm
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.randomId
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLTextAreaElement
import sekera.core.Change
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.IGNORED_LEFTOVER
import sekera.core.Kind
import sekera.core.Member
import sekera.core.effectOn
import sekera.core.suggestPayments
import sekera.core.totalSpent
import sekera.sync.Invite

fun kindName(kind: Kind) = when (kind) {
    Kind.EXPENSE -> "expense"
    Kind.INCOME -> "income"
    Kind.REPAYMENT -> "repayment"
}

fun tone(amount: Long) = if (amount > IGNORED_LEFTOVER) "good" else if (amount < -IGNORED_LEFTOVER) "bad" else ""

private fun myBalance(group: Group): String {
    val balance = group.balances[group.me] ?: return ""
    val currency = group.currency ?: return ""
    return if (balance > IGNORED_LEFTOVER) t("you_get", display(balance, currency)) else if (balance < -IGNORED_LEFTOVER) t("you_owe", display(-balance, currency)) else t("settled")
}

/** Introduces Sekera and explains how to install it. It is in `web/invite`. */
const val HOME_PAGE = "../"

/** True if Sekera runs in its own window and not in a tab. */
fun installed(): Boolean = window.matchMedia("(display-mode: standalone)").matches || window.navigator.asDynamic().standalone == true

fun HTMLElement.top(app: App, title: String, parent: String?, tagline: String? = null, actions: HTMLElement.() -> Unit = {}) = add("header") {
    if (parent != null) iconButton("←", t("back")) { app.back(parent) }
    add("h1", text = title) { if (tagline != null) add("small", text = tagline) }
    actions()
}

fun HTMLElement.listScreen(app: App, groups: Collection<Group>) {
    add("header") {
        add("h1") {
            // In the installed app the home page would open in a second window, so there only the settings lead to it.
            add(if (installed()) "span" else "a", "brand") {
                if (!installed()) setAttribute("href", HOME_PAGE)
                add("img") { setAttribute("src", "icon-192.png"); setAttribute("alt", "") }
                add("span", text = "Sekera") { add("small", text = t("tagline")) }
            }
        }
        button(t("join_group"), "tint") { app.open("/join") }
        iconButton("", t("settings")) { app.open("/settings") }.icon(GEAR)
    }
    if (groups.isEmpty()) add("main") { add("p", text = t("web_no_groups")) }
    button("+  " + t("new_group"), "add") { app.open("/new") }
    fun row(group: Group) = add("button", "row") {
        onclick = { app.open("/g/${group.id}") }
        add("span", "middle", group.name) {
            if (group.mustSayWho) add("small", "bad", t("who_are_you")) else add("small", text = myBalance(group))
        }
    }
    val archived = Settings.archived
    val (old, current) = groups.sortedByDescending { it.lastChange }.partition { it.id in archived }
    current.forEach(::row)
    if (old.isNotEmpty()) {
        button(t("archived", old.size) + if (app.showArchived) "  ▴" else "  ▾", "plain") { app.showArchived = !app.showArchived; app.draw() }
            .setAttribute("aria-expanded", "${app.showArchived}")
        if (app.showArchived) old.forEach(::row)
    }
    add("main") {
        if (groups.any { it.shared && !it.lostAccess }) syncButton(app, null)
        if (groups.isNotEmpty()) add("p", "soft small", t("web_updates") + " " + t("web_storage"))
        add("p", "soft small") {
            add("a", text = "GitHub (GPL-3.0)") { setAttribute("href", "https://github.com/elkojo/sekera") }
            append(" · ")
            add("a", text = "licenses.txt") { setAttribute("href", "licenses.txt") }
        }
    }
}

private fun HTMLElement.syncButton(app: App, group: Group?) = button(t("sync_now"), "plain") {
    app.scope.launch { toast(t(if (if (group == null) app.syncer.sync() else app.syncer.sync(setOf(group.id))) "up_to_date" else "no_connection")) }
}

/** On iPhones an app on the Home Screen has its own storage, apart from Safari. */
fun iosBrowser(): Boolean = appleDevice() && window.navigator.asDynamic().standalone != true

fun androidDevice(): Boolean = window.navigator.userAgent.contains("Android")

/** An iPhone or iPad. */
fun appleDevice(): Boolean = Regex("iPhone|iPad|iPod").containsMatchIn(window.navigator.userAgent) ||
    (window.navigator.platform == "MacIntel" && window.navigator.asDynamic().maxTouchPoints as Int > 1)

/** Browsers may then keep the data when space is short. Not all of them have this. */
fun keepStorage() {
    runCatching { window.navigator.asDynamic().storage.persist() }
}

fun HTMLElement.joinScreen(app: App) {
    top(app, t("join_group"), "")
    add("main") {
        if (iosBrowser()) add("p", "note", t("web_ios"))
        val found = el("div")
        fun show(text: String) {
            app.invite = text
            found.textContent = ""
            if (text.isBlank()) return
            val invite = Invite.read(text)
            if (invite == null) {
                found.add("p", "bad", t("invite_wrong"))
                return
            }
            found.add("p", text = t("join_question", invite.name))
            found.add("p", "soft small", t("join_relays", invite.relays.joinToString { it.removePrefix("wss://") }))
            found.add("p", "soft small", t("web_storage"))
            found.button(t("join"), "main wide") {
                app.scope.launch {
                    app.groups.join(invite)
                    app.invite = null
                    keepStorage()
                    app.replace("/g/${invite.group}")
                }
            }
        }
        if (app.invite == null) {
            if (canScan()) button(t("scan"), "wide") { scanInvite { app.invite = it; app.draw() } }
            add("label", "field") {
                add("span", text = t("web_join_help"))
                val field = add("textarea") as HTMLTextAreaElement
                field.rows = 4
                field.oninput = { show(field.value) }
            }
        }
        appendChild(found)
        app.invite?.let(::show)
    }
}

/** Asks which member uses this browser. [then] runs once that is stored. */
fun whoAreYou(group: Group, app: App, no: String, closed: () -> Unit, then: () -> Unit) = dialog(t("who_are_you"), closed) { close ->
    fun choose(changes: List<Change>, me: String) {
        close()
        app.change(group.id, changes, me, then)
    }
    add("p", "small", t("who_are_you_help"))
    add("div", "choices") { for (member in group.activeMembers) button(member.name) { choose(emptyList(), member.id) } }
    button(t("not_in_list"), "plain") {}.let { more ->
        more.onclick = {
            more.remove()
            var name = ""
            input(t("member_name"), "") { name = it.take(100) }.focus()
            button(t("ok"), "main") {
                if (name.isNotBlank()) {
                    // Somebody who overlooked their name in the list must not appear twice.
                    val known = group.activeMembers.find { it.name.equals(name.trim(), ignoreCase = true) }
                    val member = known ?: Member(randomId(), name.trim())
                    choose(if (known == null) listOf(Change.SetMember(member)) else emptyList(), member.id)
                }
            }
        }
    }
    button(no, "plain") { close() }
}

fun App.whoAreYou(group: Group, no: String, then: () -> Unit) = whoAreYou(group, this, no, {}, then)

fun HTMLElement.groupScreen(app: App, group: Group, balances: Boolean) {
    val currency = group.currency
    top(app, group.name, "") {
        if (group.currency != null) iconButton("", t("edit_group")) { app.open("/g/${group.id}/edit") }.icon(PENCIL)
        if (!group.lostAccess && (group.shared || currency != null)) iconButton("", t("share_group")) { app.open("/g/${group.id}/share") }.icon(SHARE)
        iconButton("", t("more")) { more(app, group) }.icon(MORE)
    }
    add("div", "tabs") {
        setAttribute("role", "tablist")
        for ((isBalances, name, path) in listOf(Triple(false, "entries", ""), Triple(true, "balances", "/balances"))) {
            button(t(name)) { app.replace("/g/${group.id}$path") }.apply { setAttribute("role", "tab"); setAttribute("aria-selected", "${balances == isBalances}") }
        }
    }
    add("main") {
        if (group.lostAccess) add("p", "note bad", t("web_lost_access"))
        if (currency == null) add("p", text = t("waiting_for_data"))
        if (group.mustSayWho) add("div", "note") {
            add("p", text = t("who_are_you_help"))
            button(t("who_are_you"), "main") { app.whoAreYou(group, t("cancel")) {} }
        }
        if (!group.shared) add("div", "note") {
            add("p", text = t("web_only_here"))
            button(t("share_group"), "main") { app.open("/g/${group.id}/share") }
            button(t("backup"), "plain") { app.open("/backup") }
        }
        if (group.state.needsUpdate) add("p", "bad", t("needs_update"))
        if (group.state.incomplete.isNotEmpty()) add("p", "bad", t("incomplete", group.state.incomplete.size))
    }
    if (currency != null) {
        if (balances) balances(app, group, currency) else entries(app, group, currency)
        if (group.activeMembers.size > 1 && !balances) button("+  " + t("add_entry"), "add") { app.asMember(group) { app.open("/g/${group.id}/new") } }
    }
    add("main") {
        if (group.shared) {
            val status = app.syncer.status.value[group.id]
            add("p", "soft small", if (status == null) t("not_synced") else t("synced", displayTime(status.time), status.working.size, status.working.size + status.failed.size))
            syncButton(app, group)
        }
    }
    // Asks as soon as the data is here, which can be a moment after joining.
    if (group.mustSayWho && app.later.add(group.id)) whoAreYou(group, app, t("later"), {}, {})
}

/** What is not needed every day. */
private fun more(app: App, group: Group) = dialog(group.name) { close ->
    fun item(text: String, classes: String = "", action: () -> Unit) = button(text, "plain item $classes") { close(); action() }
    val archived = group.id in Settings.archived
    if (group.currency != null) item(t("deleted_entries")) { app.open("/g/${group.id}/deleted") }
    item(t(if (archived) "unarchive" else "archive")) {
        Settings.archived = if (archived) Settings.archived - group.id else Settings.archived + group.id
        if (archived) app.draw() else app.back("")
    }
    if (group.currency != null) {
        item(t("same_people")) { app.open("/new?like&${group.id}") }
        if (group.state.entries.isNotEmpty()) item(t("export_csv")) { exportTable(app, group) }
    }
    item(t("web_remove"), "bad") {
        ask(null, t(if (group.shared) "web_remove_question" else "web_remove_only_copy"), t("web_remove")) {
            app.scope.launch { app.groups.remove(group.id); Settings.archived -= group.id; app.back("") }
        }
    }
    add("div", "end-buttons") { button(t("cancel"), "plain") { close() } }
}

private fun entriesOf(group: Group) = (group.state.entries + group.state.incomplete).values.sortedWith(compareByDescending<Entry> { it.time }.thenBy { it.id })

private fun HTMLElement.entries(app: App, group: Group, currency: Currency) {
    if (entriesOf(group).isEmpty()) {
        add("main") { add("p", text = t("no_entries")) }
        return
    }
    val summary = add("div", "summary")
    val search = add("main")
    val list = add("div")
    var latest = group

    fun show() {
        val entries = entriesOf(latest)
        summary.textContent = ""
        if (latest.me != null) summary.add("strong", tone(latest.balances[latest.me] ?: 0), myBalance(latest))
        summary.add("span", "soft", t("total_spent", display(latest.state.totalSpent(), currency)) + " · " + Texts.plural("entry_count", entries.size))
        val filter = app.filters[latest.id] ?: EntryFilter()
        list.textContent = ""
        val found = entries.filter { filter.matches(latest, it) }
        if (found.isEmpty()) list.add("main") {
            add("p", text = t("nothing_found"))
            button(t("clear")) { app.filters.remove(latest.id); app.draw() }
        }
        list.months(app, latest, found, currency)
    }

    val entries = entriesOf(group)
    if (entries.size >= EntryFilter.SEARCH_FROM || app.filters[group.id]?.isActive == true) {
        val field = search.filters(app, group, entries, ::show)
        app.update = { new ->
            latest = new
            val searching = document.activeElement == field
            if (searching) show()
            searching
        }
    }
    show()
}

/** Returns the search field. */
private fun HTMLElement.filters(app: App, group: Group, entries: List<Entry>, show: () -> Unit): HTMLElement {
    val filter = app.filters[group.id] ?: EntryFilter()
    fun set(change: EntryFilter.() -> EntryFilter) {
        app.filters[group.id] = (app.filters[group.id] ?: EntryFilter()).change()
    }
    val field = input(t("search"), filter.search, "search") { set { copy(search = it.take(200)) }; show() }
    add("div", "choices filters") {
        if (group.me != null) button(t("only_mine")) { set { copy(person = if (person == group.me) null else group.me) }; app.draw() }.setAttribute("aria-pressed", "${filter.person == group.me}")
        // Shows what it is for until something is chosen.
        fun menu(name: String, any: String, options: List<Pair<String, String>>, chosen: String?, choose: (String?) -> Unit) =
            select(name, listOf("" to if (chosen == null) name else any) + options, chosen.orEmpty()) { choose(it.ifEmpty { null }); app.draw() }
        val people = group.state.members.values.filter { it.id != group.me }.sortedBy { it.name.lowercase() }.map { it.id to it.name }
        menu(t("person"), t("all"), people, filter.person.takeIf { it != group.me }) { set { copy(person = it) } }
        val currencies = (entries.map { it.currency } + listOfNotNull(filter.currency)).distinct().sorted()
        if (currencies.size > 1) menu(t("currency"), t("any_currency"), currencies.map { it to it }, filter.currency) { set { copy(currency = it) } }
    }
    return field
}

/** [entries] are the newest first. Every month starts with its name and what was spent in it. */
fun HTMLElement.months(app: App, group: Group, entries: List<Entry>, currency: Currency, person: String? = group.me) {
    for ((_, month) in entries.groupBy { monthOf(it.time) }) {
        add("h2", "month") {
            add("span", text = displayMonth(month.first().time))
            add("span", text = display(month.filter { it.id in group.state.entries }.totalSpent(), currency))
        }
        for (entry in month) entryRow(group, entry, currency, person) { app.open("/g/${group.id}/entry/${entry.id}") }
    }
}

/** Also shows what the entry means for [person]. */
fun HTMLElement.entryRow(group: Group, entry: Entry, currency: Currency, person: String? = group.me, open: (() -> Unit)? = null) = add(if (open == null) "div" else "button", "row") {
    if (open != null) onclick = { open() }
    val payers = entry.paidBy.joinToString { group.nameOf(it.member) }
    val people = if (entry.kind == Kind.REPAYMENT) "$payers → ${group.nameOf(entry.splitBetween.single().member)}" else payers
    avatar(entry.paidBy.first().member, group.nameOf(entry.paidBy.first().member))
    add("span", "middle", entry.note.ifEmpty { t(kindName(entry.kind)) }) {
        add("small", text = listOfNotNull(people, t("income").takeIf { entry.kind == Kind.INCOME }, displayDateTime(entry.time)).joinToString(" · "))
    }
    add("span", "end", display(entry.amount, Currency.of(entry.currency)!!)) {
        entry.conversion?.let { add("small", text = display(it.amount, Currency.of(it.to)!!)) }
        person?.let(entry::effectOn)?.let {
            val effect = signed(it, currency)
            add("small", if (it > 0) "good" else if (it < 0) "bad" else "", if (person == group.me) t("for_you", effect) else "${group.nameOf(person)}: $effect")
        }
    }
}

private fun HTMLElement.balances(app: App, group: Group, currency: Currency) {
    for ((member, balance) in group.balances.entries.sortedBy { group.nameOf(it.key).lowercase() }) {
        add("button", "row") {
            title = t("why_balance")
            onclick = { app.open("/g/${group.id}/why/$member") }
            avatar(member, group.nameOf(member))
            add("span", "middle", group.nameOf(member))
            add("span", "end " + tone(balance), signed(balance, currency))
            add("span", "soft", "›").setAttribute("aria-hidden", "true")
        }
    }
    add("main") {
        button(t("edit_group"), "plain") { app.open("/g/${group.id}/edit") }
        add("h2", text = t("payments"))
        val payments = suggestPayments(group.balances)
        if (payments.isEmpty()) add("p", text = t("settled"))
        for (payment in payments) {
            add("p", text = t("pays", group.nameOf(payment.from), group.nameOf(payment.to)) + ", " + display(payment.amount, currency))
            add("div", "end-buttons") {
                button(t("remind"), "plain") { sendText(t("reminder", group.name, t("pays", group.nameOf(payment.from), group.nameOf(payment.to)) + ", " + display(payment.amount, currency)), "web_copied") }
                button(t("mark_paid")) {
                    app.asMember(group) { app.open("/g/${group.id}/new?${payment.from}&${payment.to}&${payment.amount}") }
                }
            }
        }
        val lines = payments.map { t("pays", group.nameOf(it.from), group.nameOf(it.to)) + ", " + display(it.amount, currency) }
        if (payments.size > 1) button(t("remind_all"), "wide") { sendText(t("reminder", group.name, lines.joinToString("\n", prefix = "\n")), "web_copied") }
        if (payments.size > 1) button(t("mark_all_paid"), "wide") {
            ask(t("mark_all_paid"), t("mark_all_question"), t("mark_paid"), details = lines) {
                app.asMember(group) { app.change(group.id, EntryForm.repayAll(group).map { Change.SetEntry(it) }) }
            }
        }
    }
}
