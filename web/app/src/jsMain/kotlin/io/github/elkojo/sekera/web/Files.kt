package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.Backup
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.NewGroup
import io.github.elkojo.sekera.currentTime
import io.github.elkojo.sekera.decodeText
import io.github.elkojo.sekera.localDay
import io.github.elkojo.sekera.randomId
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.w3c.dom.HTMLAnchorElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.url.URL
import org.w3c.files.File
import org.w3c.files.FilePropertyBag
import org.w3c.files.get
import sekera.core.exportCsv
import sekera.core.importCsv
import kotlin.js.Promise

private const val MAX_FILE = 50_000_000

/** Saves all groups to a file, or adds those from one. */
fun HTMLElement.backupScreen(app: App) {
    top(app, t("backup"), "")
    add("main") {
        if (app.groups.all.value.orEmpty().isNotEmpty()) {
            var password = ""
            add("p", text = t("backup_help"))
            val open = el("p", "soft small", t("backup_open"))
            input(t("password"), "", "password") { password = it; open.hidden = it.isNotEmpty() }.autocomplete = "new-password"
            appendChild(open)
            val create = button(t("create_backup"), "main wide") {}
            create.onclick = {
                create.disabled = true
                app.scope.launch {
                    try {
                        val file = Backup.write(app.groups.export(), password)
                        // An app on the Home Screen of an iPhone cannot download. There, "Share" offers to save the file.
                        give(file, "sekera-${localDay(currentTime())}.backup", share = appleDevice(), "web_downloaded")
                    } finally {
                        create.disabled = false
                    }
                }
            }
        }
        add("p", text = t("web_restore_help"))
        button(t("restore_backup"), "wide") { chooseFile(app, ::read) }
    }
}

/** For when no relay can be reached: all changes of a group as an encrypted file. */
fun updateFile(app: App, group: Group) = dialog(t("update_file")) { close ->
    add("p", text = t("update_file_help"))
    val send = button(t("send_update_file"), "main wide") {}
    send.disabled = true
    add("p", text = t("web_open_update_help"))
    button(t("web_open_update"), "wide") { close(); chooseFile(app, ::read) }
    add("div", "end-buttons") { button(t("cancel"), "plain") { close() } }
    // Made before the tap, because browsers open their share window only right after one.
    app.scope.launch {
        val file = app.groups.updateFile(group.id).encodeToByteArray()
        send.disabled = false
        send.onclick = {
            close()
            app.scope.launch { give(file, "update-${localDay(currentTime())}.sekera", share = true, "web_downloaded_send") }
        }
    }
}

/** Hands a file to the user: through the share window of the system if [share] is set and it takes such files, otherwise as a download. */
private suspend fun give(content: ByteArray, name: String, share: Boolean, downloaded: String, type: String = "application/octet-stream") {
    val file = File(arrayOf(content), name, FilePropertyBag(type = type))
    val navigator = window.navigator.asDynamic()
    val data = js("({})")
    data.files = arrayOf(file)
    if (share && navigator.canShare != null && navigator.canShare(data) as Boolean) {
        try {
            navigator.share(data).unsafeCast<Promise<Any?>>().await()
            return
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e.asDynamic().name == "AbortError") return // the user changed their mind
        }
    }
    val address = URL.createObjectURL(file)
    val link = document.createElement("a") as HTMLAnchorElement
    link.href = address
    link.download = name
    link.click()
    window.setTimeout({ URL.revokeObjectURL(address) }, 60_000)
    toast(t(downloaded))
}

/** The entries of a group for a spreadsheet. */
fun exportTable(app: App, group: Group) {
    val name = group.name.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(60) + ".csv"
    app.scope.launch { give(group.state.exportCsv().encodeToByteArray(), name, share = appleDevice(), "web_downloaded", "text/csv") }
}

/** A table always becomes a new group. The user checks the names first. */
fun chooseTable(app: App) = chooseFile(app) { _, content ->
    val table = importCsv(decodeText(content), ::randomId)
    if (table == null) toast(t("import_wrong")) else {
        app.table = NewGroup.from(table)
        app.open("/new?import")
    }
}

/** Lets the user choose a file, and gives its content to [use]. */
private fun chooseFile(app: App, use: suspend (App, ByteArray) -> Unit) {
    val chooser = document.createElement("input") as HTMLInputElement
    chooser.type = "file"
    chooser.hidden = true
    fun done() = chooser.remove()
    chooser.addEventListener("cancel", { done() })
    chooser.onchange = {
        val file = chooser.files?.get(0)
        done()
        if (file != null) app.scope.launch { contentOf(file)?.let { use(app, it) } ?: toast(t("file_unreadable")) }
    }
    document.body!!.appendChild(chooser) // some browsers forget it otherwise
    chooser.click()
}

/** Null if it cannot be read or is too large. */
private suspend fun contentOf(file: File): ByteArray? = try {
    if (file.size.toDouble() > MAX_FILE) null
    else Int8Array(file.asDynamic().arrayBuffer().unsafeCast<Promise<ArrayBuffer>>().await()).unsafeCast<ByteArray>()
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}

/** Takes a backup or an update file. Both work, no matter where the user tapped. */
private suspend fun read(app: App, content: ByteArray) {
    val text = content.decodeToString()
    if (Backup.isBackup(text)) return restore(app, content, "")
    val groups = app.groups.readUpdateFile(text)
    when {
        groups.isNotEmpty() -> {
            app.replace("/g/${groups.first().id}")
            toast(t("file_added"))
        }
        text.startsWith("{\"sekera\"") -> toast(t("file_not_for_me"))
        else -> toast(t("web_file_unknown"))
    }
}

private suspend fun restore(app: App, file: ByteArray, password: String) {
    try {
        app.groups.import(Backup.read(file, password))
    } catch (_: Backup.NeedsPassword) {
        return askPassword(app, file, null)
    } catch (_: Backup.WrongPasswordOrDamaged) {
        return if (password.isEmpty()) toast(t("backup_wrong")) else askPassword(app, file, t("backup_wrong"))
    } catch (_: IllegalArgumentException) {
        // A key or a signature in it is wrong. Nothing was added.
        return toast(t("backup_wrong"))
    } catch (_: Backup.NotABackup) {
        return toast(t("backup_not"))
    }
    keepStorage()
    app.back("")
    toast(t("backup_restored"))
}

private fun askPassword(app: App, file: ByteArray, problem: String?) = dialog(t("restore_backup")) { close ->
    var password = ""
    add("p", text = t("web_file_password"))
    val field = input(t("web_password"), "", "password") { password = it }
    if (problem != null) add("p", "bad", problem)
    fun go() {
        if (password.isEmpty()) return
        close()
        app.scope.launch { restore(app, file, password) }
    }
    field.onkeydown = { if (it.key == "Enter") { it.preventDefault(); go() } }
    add("div", "end-buttons") {
        button(t("cancel"), "plain") { close() }
        button(t("ok"), "main") { go() }
    }
    window.setTimeout({ field.focus() }, 0)
}
