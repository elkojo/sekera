package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.EntryFilter
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.Groups
import io.github.elkojo.sekera.NewGroup
import io.github.elkojo.sekera.News
import io.github.elkojo.sekera.Syncer
import io.github.elkojo.sekera.currentTime
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.w3c.dom.HTMLElement
import sekera.core.Change
import sekera.core.Currency
import sekera.core.Entry
import sekera.sync.Invite

/** The part of the address after this one shows the same page to everybody. Invites are made for it. */
const val INVITE_PAGE = "https://sekera.app/"

fun main() {
    Settings.apply()
    // Before anything else: the secret should not stay in the address or the history of the browser.
    val invite = window.location.hash.takeIf { Invite.read(it) != null }
    if (invite != null) window.history.replaceState(null, "", "#/join")
    start(invite, takeOver = false)
}

private fun start(invite: String?, takeOver: Boolean) {
    var app: App? = null
    whenAlone(
        takeOver,
        taken = {
            app?.stop()
            message(t("web_elsewhere"), t("web_use_here")) { start(invite, takeOver = true) }
        },
        start = {
            val scope = CoroutineScope(
                SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, e ->
                    console.error(e.message)
                    toast(t("web_not_saved"))
                },
            )
            scope.launch {
                // The other tab may still be writing its last change.
                if (takeOver) delay(500)
                val store = try {
                    WebStore.open()
                } catch (_: StorageException) {
                    message(t("web_no_storage"))
                    return@launch
                }
                app = App(Groups(store, Dispatchers.Main), scope, invite).also { it.run() }
            }
        },
    )
}

private fun message(text: String, button: String? = null, click: () -> Unit = {}) {
    val root = document.getElementById("app") as HTMLElement
    root.textContent = ""
    root.add("main") {
        add("h1", text = "Sekera")
        add("p", text = text)
        if (button != null) button(button, "main wide", click)
    }
}

/** Shows one screen at a time. The part of the address after # says which. */
class App(val groups: Groups, val scope: CoroutineScope, var invite: String?) {
    private val root = document.getElementById("app") as HTMLElement
    private val network = MutableStateFlow<Any?>(if (window.navigator.onLine) Unit else null)
    val syncer = Syncer(groups, scope, network)
    private var listening: Job? = null
    private var stopped = false

    /** Which entries to show in each group. */
    val filters = mutableMapOf<String, EntryFilter>()

    /** Set by a screen that can show new data without taking the cursor out of its search field. */
    var update: ((Group) -> Boolean)? = null

    /** A screen where somebody types is not drawn again when data arrives. */
    private var typing = false
    private var shown = ""

    /** Set by a form with something that would be lost. */
    var unsaved: () -> Boolean = { false }

    /** What was read from a table, until it is saved as a group. */
    var table: NewGroup? = null

    /** The list shows archived groups as well. */
    var showArchived = false

    /** Groups where the user already said "Later". */
    val later = mutableSetOf<String>()

    suspend fun run() {
        groups.load()
        groups.onLocalChange = { scope.launch { syncer.sync() } }
        groups.onNews = { group, news -> if (group.id !in Settings.archived) announce(group, news) }
        window.onhashchange = { if (!stopped) addressChanged() }
        window.addEventListener("online", { network.value = Any() })
        window.addEventListener("offline", { network.value = null })
        window.addEventListener("beforeunload", { event -> if (unsaved()) event.preventDefault() })
        document.addEventListener("visibilitychange", { visibilityChanged() })
        Notifications.onTap { group -> if (!stopped) leave { if (shown != "#/g/$group") open("/g/$group") } }
        versions.start()
        scope.launch { groups.all.collect { refresh() } }
        scope.launch { syncer.status.collect { refresh() } }
        draw()
        listen()
    }

    fun stop() {
        stopped = true
        unsaved = { false }
        scope.cancel()
    }

    private val hidden get() = document.asDynamic().visibilityState == "hidden"
    private var hiddenSince = 0L
    private val versions = Versions { leave { window.location.reload() } }

    private fun visibilityChanged() {
        if (hidden) hiddenSince = currentTime() else {
            versions.check()
            // The browser may have paused the page, and the connections can be dead without saying so.
            if (listening != null && currentTime() - hiddenSince > 30_000 && network.value != null) network.value = Any()
            clearNotifications()
        }
        listen()
    }

    private fun clearNotifications() {
        if (!hidden && shown.startsWith("#/g/")) Notifications.clear(shown.removePrefix("#/g/").substringBefore('/'))
    }

    /** While somebody looks at it, and in the background if notifications are on. */
    fun listen() {
        listening?.cancel()
        listening = if (stopped || hidden && !Notifications.on) null else scope.launch { syncer.live.collect {} }
    }

    private fun announce(group: Group, news: List<News>) {
        toast(group.name + "\n" + Notifications.summary(group, news))
        if (Notifications.on && (hidden || !document.asDynamic().hasFocus() as Boolean)) Notifications.show(group, news)
    }

    private fun refresh() {
        if (typing || stopped) return
        val group = groups.all.value?.get(window.location.hash.removePrefix("#/g/").substringBefore('/'))
        if (group == null || update?.invoke(group) != true) draw()
    }

    /** How many of our own screens the browser can go back to. Kept in the history, so that it is right after a reload. */
    private val depth get() = (window.history.state.asDynamic()?.depth as? Int) ?: 0

    private fun state(depth: Int): dynamic = js("({ depth: depth })")

    fun open(address: String) {
        window.history.pushState(state(depth + 1), "", "#$address")
        draw()
        window.scrollTo(0.0, 0.0)
    }

    fun replace(address: String) {
        window.history.replaceState(window.history.state, "", "#$address")
        draw()
    }

    /** Asks first if something would be lost. */
    fun back(parent: String) {
        if (depth > 0) window.history.back() else leave { replace(parent) }
    }

    /** Runs [action], after a question if something would be lost. */
    fun leave(action: () -> Unit) {
        if (!unsaved()) return action()
        ask(null, t("discard_question"), t("discard"), t("keep_editing")) {
            unsaved = { false }
            action()
        }
    }

    private fun addressChanged() {
        val address = window.location.hash
        if (Invite.read(address) != null) {
            invite = address
            window.history.replaceState(null, "", "#/join")
        }
        if (unsaved()) {
            // The browser has already gone back. Stay here until the user has decided.
            window.history.pushState(state(depth + 1), "", shown)
            leave { window.history.back() }
            return
        }
        draw()
        window.scrollTo(0.0, 0.0)
    }

    private fun Group.has(entry: String?) = entry in state.entries || entry in state.incomplete

    /** Builds the current screen from the data. */
    fun draw() {
        val all = groups.all.value ?: return
        val place = window.scrollY
        unsaved = { false }
        update = null
        shown = window.location.hash
        document.documentElement!!.setAttribute("lang", Texts.language)
        val (path, query) = shown.removePrefix("#/").split('?').let { it[0].split('/') to it.getOrElse(1) { "" } }
        val group = all[path.getOrNull(1)]
        typing = false
        root.textContent = ""
        when {
            path[0] == "join" -> { typing = true; root.joinScreen(this) }
            path[0] == "settings" -> root.settingsScreen(this)
            path[0] == "backup" -> { typing = true; root.backupScreen(this) }
            path[0] == "new" -> { typing = true; GroupEditScreen(this, null, root, when {
                query == "import" -> table
                query.startsWith("like&") -> all[query.removePrefix("like&")]?.takeIf { it.currency != null }?.let(NewGroup::like)
                else -> null
            }) }
            path[0] == "g" && group != null -> when (path.getOrNull(2)) {
                "history" -> root.historyScreen(this, group, path.getOrElse(3) { "" })
                "deleted" -> root.deletedScreen(this, group)
                "share" -> root.shareScreen(this, group)
                "why" -> root.statementScreen(this, group, path.getOrElse(3) { "" })
                "new", "entry" -> if (path[2] == "entry" && !group.has(path.getOrNull(3))) {
                    // Somebody deleted it in the meantime. The address must not bring the form back if it is restored.
                    shown = "#/g/${group.id}"
                    window.history.replaceState(window.history.state, "", shown)
                    root.groupScreen(this, group, balances = false)
                } else { typing = true; EntryScreen(this, group, root, path.getOrNull(3), query) }
                "edit" if group.currency != null -> { typing = true; GroupEditScreen(this, group, root) }
                else -> root.groupScreen(this, group, balances = path.getOrNull(2) == "balances")
            }
            else -> root.listScreen(this, all.values)
        }
        if (!typing) window.scrollTo(0.0, place)
        clearNotifications()
    }

    fun change(group: String, changes: List<Change>, me: String? = null, then: () -> Unit = {}) {
        scope.launch {
            groups.change(group, changes, me)
            then()
        }
    }

    /** Runs [action] at once, or after the user has said who they are. */
    fun asMember(group: Group, action: () -> Unit) {
        if (group.mustSayWho) whoAreYou(group, t("cancel"), action) else action()
    }
}
