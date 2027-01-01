package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.DEFAULT_RELAYS
import io.github.elkojo.sekera.Group
import kotlinx.browser.window
import kotlinx.coroutines.launch
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLTextAreaElement
import sekera.core.Change
import sekera.sync.isRelayAddress

/** Inviting people, who takes part, and how the group travels. */
fun HTMLElement.shareScreen(app: App, group: Group) {
    top(app, t("share_group"), "/g/${group.id}", group.name)
    add("main") {
        if (group.lostAccess) {
            add("p", "bad", t("web_lost_access"))
            return@add
        }
        if (!group.shared) {
            add("p", text = t("share_help"))
            button(t("start_sharing"), "main wide") { app.change(group.id, listOf(Change.SetRelays(DEFAULT_RELAYS))) }
            return@add
        }
        val link = group.invite().link(INVITE_PAGE)
        add("p", text = t("invite_warning"))
        qrCode(link, t("qr_code"))
        button(t("send_invite"), "main wide") { sendText(t("invite_text", group.name, link), "web_link_copied", copy = link) }
        add("p", "soft small", t("web_storage"))
        if (group.currency == null) return@add // just joined, the data is on its way
        devices(app, group)
        updateFile(app, group)
        relays(app, group)
        switch(t("mute"), group.muted) { app.scope.launch { app.groups.setMuted(group.id, it) } }
    }
}

private fun HTMLElement.devices(app: App, group: Group) {
    add("h2", text = t("web_devices"))
    add("p", "soft small", t("phones_help"))
    for (device in group.state.devices.keys.sortedBy { group.authorOf(it) ?: "\uFFFF" }) add("div", "share") {
        val name = group.authorOf(device) ?: t("unknown_phone", device.take(6))
        add("span", "middle", if (device == group.device) t("web_this_browser", name) else name)
        if (device != group.device) button(t("remove_access"), "plain") {
            ask(null, t("remove_access_question", name), t("remove_access")) {
                toast(t("syncing"))
                app.scope.launch { toast(t(if (app.syncer.removeAccess(group.id, setOf(device))) "access_removed" else "no_connection")) }
            }
        }
    }
}

private fun HTMLElement.relays(app: App, group: Group) = add("div") {
    lateinit var more: HTMLElement
    more = button(t("relays"), "plain") {
        more.remove()
        // Until this is saved, arriving data must not take away what is typed.
        app.update = { it.id == group.id }
        val current = group.state.relays.ifEmpty { group.relays }
        fun typed(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        add("h2", text = t("relays"))
        add("p", "soft small", t("relays_help"))
        val field = add("textarea") as HTMLTextAreaElement
        field.setAttribute("aria-label", t("relays"))
        field.rows = 5
        field.value = current.joinToString("\n")
        app.unsaved = { typed(field.value) != current }
        val save = button(t("save")) {
            app.unsaved = { false }
            app.update = null
            app.change(group.id, listOf(Change.SetRelays(typed(field.value)))) { app.draw() }
        }
        fun check() {
            val list = typed(field.value)
            val valid = list.size in 1..8 && list.all(::isRelayAddress)
            field.setAttribute("aria-invalid", "${!valid}")
            save.disabled = !valid || list == current
        }
        field.oninput = { check() }
        check()
    }
}

/** Through the share window of the system. Where there is none, [copy] goes to the clipboard, and [copied] says so. */
fun sendText(text: String, copied: String, copy: String = text) {
    val navigator = window.navigator.asDynamic()
    val data = js("({})")
    data.text = text
    if (navigator.share != null) navigator.share(data).catch { _: dynamic -> } else {
        navigator.clipboard.writeText(copy).then { _: dynamic -> toast(t(copied)) }
    }
}
