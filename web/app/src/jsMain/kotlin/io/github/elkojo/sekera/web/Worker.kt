package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.News
import io.github.elkojo.sekera.currentTime
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLElement
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.Kind

/** The service worker keeps the copy for offline use, and shows notifications. Null if the browser has none. */
private val worker: dynamic get() = window.navigator.asDynamic().serviceWorker

private const val HOUR = 3_600_000

/** Notices a new version of the page. The worker has then stored it already, and only a reload is missing. */
class Versions(private val reload: () -> Unit) {
    private var registration: dynamic = null
    private var lastCheck = currentTime()

    fun start() {
        if (worker == null) return
        // Without one this is the first visit, and the worker that comes is not a new version.
        val before = worker.controller
        worker.register("sw.js").then({ it: dynamic -> registration = it }, { _: dynamic -> })
        if (before != null) worker.addEventListener("controllerchange") { _: dynamic -> show() }
        window.setInterval({ check() }, 3 * HOUR)
    }

    /** At most once an hour. Browsers look by themselves only when the page is opened. */
    fun check() {
        if (registration == null || currentTime() - lastCheck < HOUR) return
        lastCheck = currentTime()
        registration.update().catch { _: dynamic -> }
    }

    private fun show() {
        val bar = document.getElementById("update") as HTMLElement
        bar.textContent = ""
        bar.add("span", text = t("web_new_version"))
        bar.button(t("web_reload"), "main") { reload() }
    }
}

/** Notifications while Sekera is open somewhere in the background. Without a server there are none when it is closed. */
object Notifications {
    private const val MOST = 4
    private val api: dynamic get() = window.asDynamic().Notification

    /** An iPhone stops every page in the background at once, so they would never come. */
    val possible: Boolean get() = worker != null && api != null && !appleDevice()
    val blocked: Boolean get() = possible && api.permission == "denied"
    val on: Boolean get() = possible && Settings.notifications && api.permission == "granted"

    /** Has to be called right after a tap, because the browser asks the user. */
    fun turn(on: Boolean, done: () -> Unit) {
        Settings.notifications = on
        if (!on || api.permission == "granted") return done()
        api.requestPermission().then { answer: dynamic ->
            if (answer != "granted") Settings.notifications = false
            done()
        }
    }

    fun show(group: Group, news: List<News>) {
        val texts = if (news.size > MOST) listOf("summary" to summary(group, news)) else news.map { idOf(it) to textOf(group, it) }
        worker.ready.then { registration: dynamic ->
            for ((id, text) in texts) {
                val options = js("({ icon: 'icon-192.png', renotify: true })")
                options.body = text
                options.tag = "${group.id} $id"
                options.data = js("({})")
                options.data.group = group.id
                registration.showNotification(group.name, options).catch { _: dynamic -> }
            }
        }
    }

    /** Removes what the user now sees in the group itself. */
    fun clear(group: String) {
        if (!on) return
        worker.ready.then { registration: dynamic -> registration.getNotifications() }.then { shown: dynamic ->
            shown.forEach { one: dynamic -> if (one.data?.group == group) one.close() }
        }
    }

    /** [open] gets the group of a notification that was tapped. */
    fun onTap(open: (String) -> Unit) {
        if (worker != null) worker.addEventListener("message") { event: dynamic -> (event.data?.group as? String)?.let(open) }
    }

    private fun idOf(news: News) = when (news) {
        is News.Added -> news.entry.id
        is News.Changed -> news.entry.id
        is News.Deleted -> news.entry.id
        is News.NewMember -> news.name
    }

    /** One text for everything. */
    fun summary(group: Group, news: List<News>): String = news.singleOrNull()?.let { textOf(group, it) } ?: Texts.plural("news_many", news.size)

    private fun textOf(group: Group, news: News): String {
        val author = news.author ?: t("somebody")
        fun of(name: String, entry: Entry) = t(name, author, entry.note.ifEmpty { t(kindName(entry.kind)) }, display(entry.amount, Currency.of(entry.currency)!!))
        return when (news) {
            is News.Added -> news.entry.let {
                if (it.kind != Kind.REPAYMENT) of("news_added", it)
                else t("news_repayment", author, group.nameOf(it.paidBy.single().member), group.nameOf(it.splitBetween.single().member), display(it.amount, Currency.of(it.currency)!!))
            }
            is News.Changed -> of("news_changed", news.entry)
            is News.Deleted -> of("news_deleted", news.entry)
            is News.NewMember -> t("news_member", author, news.name)
        }
    }
}
