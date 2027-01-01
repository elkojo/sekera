package io.github.elkojo.sekera

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Saves all groups every week to a folder that the user chose, and keeps the newest files. */
class AutoBackup(private val context: Context, private val settings: Settings, private val groups: Groups) {
    private val running = Mutex()

    val on get() = settings.backupFolder != null

    /** Starts with a first backup, so that the user sees at once whether it works. False if it does not. */
    suspend fun turnOn(folder: Uri, password: String): Boolean {
        turnOff()
        context.contentResolver.takePersistableUriPermission(folder, PERMISSIONS)
        settings.backupPassword = password
        settings.backupFolder = folder.toString()
        settings.lastBackup = 0
        if (run()) {
            Background.scheduleBackup(context, true)
            return true
        }
        turnOff()
        return false
    }

    /** The files stay. */
    fun turnOff() {
        Background.scheduleBackup(context, false)
        settings.backupFolder?.let { runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(it), PERMISSIONS) } }
        settings.backupFolder = null
        settings.backupPassword = ""
        settings.backupFailed = false
    }

    /** False if nothing could be saved. The older files are then still there. */
    suspend fun run(): Boolean = running.withLock {
        withContext(Dispatchers.IO) {
            val folder = settings.backupFolder?.let(Uri::parse) ?: return@withContext true
            val saved = try {
                save(folder)
                true
            } catch (_: IOException) {
                false
            } catch (_: RuntimeException) {
                // Folders belong to other apps, which report a missing folder or permission in many ways.
                false
            }
            if (saved) settings.lastBackup = System.currentTimeMillis()
            settings.backupFailed = !saved
            saved
        }
    }

    private suspend fun save(folder: Uri) {
        val resolver = context.contentResolver
        val stored = groups.export()
        // An empty backup must never push out the ones that hold something.
        if (stored.isEmpty()) return
        val content = Backup.write(stored, settings.backupPassword)
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val file = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", nameOf(settings.backupId, LocalDateTime.now())) ?: throw IOException("not created")
        try {
            (resolver.openOutputStream(file, "wt") ?: throw IOException("not opened")).use { it.write(content) }
            val written = (resolver.openInputStream(file) ?: throw IOException("not readable")).use { it.readBytes() }
            if (!written.contentEquals(content)) throw IOException("damaged")
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, file) }
            throw e
        }
        // Only now, when the new one is complete. A file that cannot be deleted does no harm.
        val files = namesIn(folder)
        for (name in tooOld(files.keys, settings.backupId)) runCatching { DocumentsContract.deleteDocument(resolver, files.getValue(name)) }
    }

    private fun namesIn(folder: Uri): Map<String, Uri> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        return buildMap {
            context.contentResolver.query(children, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                while (it.moveToNext()) put(it.getString(1), DocumentsContract.buildDocumentUriUsingTree(folder, it.getString(0)))
            }
        }
    }

    companion object {
        const val KEEP = 5
        private const val PERMISSIONS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** [phone] keeps the files of several phones in one folder apart. */
        fun nameOf(phone: String, time: LocalDateTime): String =
            "sekera-auto-$phone-${DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.ROOT).format(time)}.backup"

        /** The files that this phone may delete: only its own automatic ones, and never the newest [KEEP]. */
        fun tooOld(names: Collection<String>, phone: String): List<String> =
            names.filter { Regex("""sekera-auto-${Regex.escape(phone)}-\d{4}-\d{2}-\d{2}-\d{6}\.backup""").matches(it) }.sortedDescending().drop(KEEP)
    }
}
