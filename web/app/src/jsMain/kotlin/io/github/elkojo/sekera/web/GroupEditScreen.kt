package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.GroupForm
import io.github.elkojo.sekera.MemberForm
import io.github.elkojo.sekera.NewGroup
import io.github.elkojo.sekera.randomId
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import sekera.core.Change
import sekera.core.Currency

/** Name, currency and people of a group, or of a new one if [group] is null, which can begin with the people and entries of [from]. The rules are in [GroupForm], which the Android app uses as well. */
class GroupEditScreen(private val app: App, private val group: Group?, private val root: HTMLElement, private val from: NewGroup? = null) {
    private val start = if (group != null) GroupForm.edit(group) else if (from != null) GroupForm.from(from) else GroupForm.new()
    private var form = start
    private val imported get() = from?.entries.orEmpty()
    private val parent = if (group == null) "" else "/g/${group.id}"
    private val currencyFixed = imported.isNotEmpty() || group != null && GroupForm.isCurrencyFixed(group)
    private lateinit var saveButton: HTMLButtonElement

    init {
        app.unsaved = { form != start }
        draw()
    }

    private fun set(change: GroupForm.() -> GroupForm) {
        form = form.change()
        saveButton.disabled = !form.valid
    }

    private fun draw() {
        root.textContent = ""
        root.top(app, t(if (group == null) "new_group" else "edit_group"), parent) { saveButton = button(t("save"), "main") { save() } }
        saveButton.disabled = !form.valid
        root.add("main") {
            if (group == null && iosBrowser()) add("p", "note", t("web_ios_new"))
            if (imported.isNotEmpty()) {
                add("p", text = Texts.plural("import_found", imported.size))
                if (from!!.unreadable.isNotEmpty()) add("p", "bad", t("import_unreadable", from.unreadable.take(20).joinToString()))
            }
            input(t("group_name"), form.name) { set { copy(name = it) } }.maxLength = GroupForm.MAX_NAME
            add("label", "field") {
                add("span", text = t("group_currency"))
                val codes = (listOf("CZK", "EUR", "SAT", "USD", "PLN") + Currency.all.map { it.code }.sorted()).distinct()
                select(t("group_currency"), codes.map { it to "$it  ${currencyName(it)}" }, form.currency.code) { set { copy(currency = Currency.of(it)!!) } }
                    .disabled = currencyFixed
            }
            if (currencyFixed && imported.isEmpty()) add("p", "soft small", t("currency_fixed"))
            add("h2", text = t("members"))
            add("p", "soft small", t("weight_help"))
            form.members.forEach { person(it) }
            button(t("add_member")) {
                set { withNewMember() }
                draw()
                root.querySelectorAll(".person input[type=text]").let { it.item(it.length - 2) as HTMLInputElement }.focus()
            }
        }
    }

    private fun HTMLElement.person(member: MemberForm) = add("div", "person") {
        val me = input(null, member.id, "radio") {}
        me.name = "me"
        me.checked = form.me == member.id
        me.setAttribute("aria-label", t("this_is_me", member.name))
        me.onchange = { set { copy(me = member.id) } }
        input(t("member_name"), member.name) { set { with(member.id) { copy(name = it) } } }.maxLength = GroupForm.MAX_NAME
        input(t("weight"), member.weight, mode = "numeric") { set { with(member.id) { copy(weight = it) } } }.maxLength = 4
        if (group != null && member.id in group.state.members) add("label", "active") {
            val active = input(null, "", "checkbox") {}
            active.checked = member.active
            active.onchange = { set { with(member.id) { copy(active = active.checked) } } }
            add("span", text = t("active"))
        }
    }

    private fun save() {
        if (!form.valid) return
        if (group == null) {
            val id = randomId()
            app.change(id, form.changes(start, null) + imported.map { Change.SetEntry(it) }, form.user) {
                app.table = null
                keepStorage()
                app.unsaved = { false }
                app.replace("/g/$id")
            }
            return
        }
        // Others may have changed the group while this form was open.
        val changes = form.changes(start, app.groups.all.value?.get(group.id) ?: group)
        val me = form.user
        val store = {
            app.change(group.id, changes, me?.takeIf { it != group.me }) {
                app.unsaved = { false }
                app.back(parent)
            }
        }
        if (me == null) app.asMember(group, store) else store()
    }
}
