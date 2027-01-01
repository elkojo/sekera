package io.github.elkojo.sekera.web

import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.HTMLSelectElement

/** Builds an element. Texts are always set as text, never as HTML: names and notes come from other people. */
fun el(tag: String, classes: String = "", text: String? = null, build: HTMLElement.() -> Unit = {}): HTMLElement {
    val element = document.createElement(tag) as HTMLElement
    if (classes.isNotEmpty()) element.className = classes
    if (text != null) element.textContent = text
    element.build()
    return element
}

fun HTMLElement.add(tag: String, classes: String = "", text: String? = null, build: HTMLElement.() -> Unit = {}): HTMLElement =
    el(tag, classes, text, build).also { appendChild(it) }

fun HTMLElement.button(text: String, classes: String = "", click: () -> Unit): HTMLButtonElement {
    val button = add("button", classes, text) as HTMLButtonElement
    button.type = "button"
    button.onclick = { click() }
    return button
}

fun HTMLElement.iconButton(sign: String, name: String, click: () -> Unit) = button(sign, "icon", click).apply { setAttribute("aria-label", name); title = name }

fun HTMLElement.input(name: String?, value: String, type: String = "text", mode: String? = null, change: (String) -> Unit): HTMLInputElement {
    val input = document.createElement("input") as HTMLInputElement
    input.type = type
    input.value = value
    input.autocomplete = "off"
    if (mode != null) input.setAttribute("inputmode", mode)
    input.oninput = { change(input.value) }
    if (name == null) appendChild(input) else add("label", "field") { add("span", text = name); appendChild(input) }
    return input
}

/** One of a few options, side by side. */
fun <T> HTMLElement.choices(name: String, options: List<Pair<T, String>>, chosen: T?, choose: (T) -> Unit) = add("div", "choices") {
    setAttribute("role", "group")
    setAttribute("aria-label", name)
    for ((value, text) in options) button(text) { choose(value) }.setAttribute("aria-pressed", "${value == chosen}")
}

fun HTMLElement.select(name: String, options: List<Pair<String, String>>, chosen: String, choose: (String) -> Unit): HTMLSelectElement {
    val select = add("select") as HTMLSelectElement
    select.setAttribute("aria-label", name)
    for ((value, text) in options) select.add("option", text = text) { setAttribute("value", value) }
    select.value = chosen
    select.onchange = { choose(select.value) }
    return select
}

fun HTMLElement.switch(text: String, on: Boolean, change: (Boolean) -> Unit) = add("label", "switch") {
    val box = input(null, "", "checkbox") {}
    box.checked = on
    box.onchange = { change(box.checked) }
    add("span", text = text)
}

/** The same colour as in the Android app. */
fun HTMLElement.avatar(member: String, name: String) {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val letters = (if (words.size > 1) listOf(words.first(), words.last()) else words).joinToString("") { it.asDynamic()[Symbol.iterator]().next().value as String }
    add("span", "avatar a${member.hashCode().mod(8)}", letters.uppercase()).setAttribute("aria-hidden", "true")
}

private external object Symbol { val iterator: dynamic }

/** [build] gets a function that closes the dialog. Escape and "back" close it as well. */
fun dialog(title: String?, closed: () -> Unit = {}, build: HTMLElement.(close: () -> Unit) -> Unit) {
    val dialog = el("dialog")
    if (title != null) dialog.add("h2", text = title)
    dialog.build { dialog.asDynamic().close() }
    dialog.addEventListener("close", { dialog.remove(); closed() })
    document.body!!.appendChild(dialog)
    dialog.asDynamic().showModal()
}

fun ask(title: String?, text: String?, yes: String, no: String = t("cancel"), details: List<String> = emptyList(), action: () -> Unit) = dialog(title) { close ->
    if (text != null) add("p", text = text)
    for (line in details) add("p", text = line)
    add("div", "end-buttons") {
        button(no, "plain") { close() }
        button(yes, "plain") { close(); action() }
    }
}

private var toastTimer = 0

fun toast(text: String, actionText: String? = null, action: () -> Unit = {}) {
    val box = document.getElementById("toast") as HTMLElement
    window.clearTimeout(toastTimer)
    box.textContent = ""
    box.add("span", text = text)
    if (actionText != null) box.button(actionText) { box.className = ""; action() }
    box.className = "on"
    toastTimer = window.setTimeout({ box.className = "" }, if (actionText == null) 5_000 else 9_000)
}
