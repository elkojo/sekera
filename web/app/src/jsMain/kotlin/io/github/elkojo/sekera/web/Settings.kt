package io.github.elkojo.sekera.web

import kotlinx.browser.document
import kotlinx.browser.localStorage
import org.w3c.dom.HTMLElement
import org.w3c.dom.get

/** Choices that belong to this browser and not to a group. */
object Settings {
    val TEXT_SIZES = listOf(85, 100, 115, 130, 150)

    private fun read(name: String) = runCatching { localStorage.getItem(name) }.getOrNull()
    private fun write(name: String, value: String) { runCatching { localStorage.setItem(name, value) } }

    /** Off until the user turns it on, because the service then sees the IP address. */
    var automaticRates: Boolean
        get() = read("automatic_rates") == "true"
        set(value) = write("automatic_rates", "$value")

    /** Off until the user turns them on. Use [Notifications.on], which also knows whether the browser allows them. */
    var notifications: Boolean
        get() = read("notifications") == "true"
        set(value) = write("notifications", "$value")

    /** "light", "dark", or empty for the one of the system. */
    var theme: String
        get() = read("theme").orEmpty().takeIf { it == "light" || it == "dark" }.orEmpty()
        set(value) { write("theme", value); apply() }

    /** In percent of the text size chosen in the browser. */
    var textSize: Int
        get() = read("text_size")?.toIntOrNull()?.takeIf { it in TEXT_SIZES } ?: 100
        set(value) { write("text_size", "$value"); apply() }

    /** Groups that are not needed every day. */
    var archived: Set<String>
        get() = read("archived").orEmpty().split(' ').filter { it.isNotEmpty() }.toSet()
        set(value) = write("archived", value.joinToString(" "))

    /** Shows the chosen colours and text size. */
    fun apply() {
        val page = document.documentElement as HTMLElement
        if (theme.isEmpty()) page.removeAttribute("data-theme") else page.setAttribute("data-theme", theme)
        page.style.fontSize = if (textSize == 100) "" else "$textSize%"
        // The bar of the browser. The first line is for light, the second for dark.
        val bars = document.querySelectorAll("meta[name=theme-color]")
        for ((i, own) in listOf("light", "dark").withIndex()) {
            (bars[i] as HTMLElement).setAttribute("content", if (theme.ifEmpty { own } == "light") "#fafbf8" else "#111512")
        }
    }
}

fun HTMLElement.settingsScreen(app: App) {
    top(app, t("settings"), "")
    add("main") {
        add("label", "field") {
            add("span", text = t("language"))
            select(t("language"), listOf("" to t("theme_system")) + Texts.names, Texts.chosen) { Texts.chosen = it; app.draw() }
        }
        add("h2", text = t("theme"))
        choices(t("theme"), listOf("" to t("theme_system"), "light" to t("theme_light"), "dark" to t("theme_dark")), Settings.theme) { Settings.theme = it; app.draw() }
        add("label", "field") {
            add("span", text = t("text_size"))
            select(t("text_size"), Settings.TEXT_SIZES.map { "$it" to t("percent", it) }, "${Settings.textSize}") { Settings.textSize = it.toInt() }
        }
        if (Notifications.possible) {
            add("h2", text = t("notifications"))
            switch(t("web_notify"), Notifications.on) { on -> Notifications.turn(on) { app.listen(); app.draw() } }
            add("p", "soft small", t("web_notify_help"))
            if (androidDevice()) add("p", "soft small", t("web_notify_android"))
            if (Notifications.blocked) add("p", "bad small", t("web_notify_blocked"))
        }
        add("h2", text = t("rates"))
        switch(t("automatic_rates"), Settings.automaticRates) { Settings.automaticRates = it }
        add("p", "soft small", t("automatic_rates_help"))
        add("h2", text = t("data"))
        button(t("backup"), "wide") { app.open("/backup") }
        button(t("import_csv"), "wide") { chooseTable(app) }
        add("p") { add("a", text = t("web_about")) { setAttribute("href", HOME_PAGE); if (installed()) setAttribute("target", "_blank") } }
    }
}
