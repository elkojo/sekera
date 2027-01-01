package io.github.elkojo.sekera

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val RELEASES = "https://github.com/elkojo/sekera/releases"
private const val MAX_APK = 100_000_000
private val releaseAddress = Regex(Regex.escape("$RELEASES/tag/v") + """(\d{1,6}\.\d{1,6}\.\d{1,6})""")

/** The version in the address of a release, or null if it is not one of ours. */
fun versionIn(address: String?): String? = address?.let { releaseAddress.matchEntire(it) }?.groupValues?.get(1)

/** Compares versions like "0.10.1" by their numbers. */
fun isNewer(version: String, than: String): Boolean {
    val (a, b) = listOf(version, than).map { text -> text.split('.').map { it.toIntOrNull() ?: 0 } }
    for (i in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
        if (difference != 0) return difference > 0
    }
    return false
}

/**
 * Finds and downloads new versions from GitHub, for people who do not use Zapstore. GitHub learns the
 * phone's IP address. The checksum only finds broken downloads: what protects the user is that Android
 * refuses an update that is not signed with the same key as the installed app.
 */
class Updates(private val context: Context, private val settings: Settings) {
    val installed: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    private val folder = File(context.cacheDir, "app")

    /** A version that the last check found, if it is not installed yet. */
    val available: String? get() = settings.newestVersion?.takeIf { isNewer(it, installed) }

    /** Asks GitHub for the newest version. Returns it if it is newer than this one. */
    suspend fun check(): String? {
        // The address of the newest release is the answer. The page itself is not loaded.
        val address = withContext(Dispatchers.IO) {
            request("$RELEASES/latest", follow = false) { it.getHeaderField("Location") }
        }
        settings.newestVersion = versionIn(address) ?: throw IOException("Unexpected answer from GitHub")
        return available
    }

    suspend fun download(version: String): File = withContext(Dispatchers.IO) {
        val name = "Sekera-v$version.apk"
        folder.deleteRecursively()
        folder.mkdirs()
        val file = File(folder, name)
        val expected = request("$RELEASES/download/v$version/$name.sha256") { connection ->
            connection.inputStream.use { it.fill(ByteArray(64)) }.decodeToString()
        }
        val digest = MessageDigest.getInstance("SHA-256")
        request("$RELEASES/download/v$version/$name") { connection ->
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var size = 0
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        if (size > MAX_APK) throw IOException("Too large")
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }
        }
        if (digest.digest().joinToString("") { "%02x".format(it) } != expected) {
            file.delete()
            throw IOException("The download is damaged")
        }
        file
    }

    /** Opens Android's own window for installing [file]. It asks the user, and explains what to allow if that is needed. */
    fun install(activity: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        activity.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    /** After an update the downloaded file is of no use. */
    suspend fun removeOldDownloads() {
        if (available == null) withContext(Dispatchers.IO) { folder.deleteRecursively() }
    }

    private inline fun <T> request(url: String, follow: Boolean = true, read: (HttpsURLConnection) -> T): T {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = follow
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "Sekera") // the default would name the phone's model
            val code = connection.responseCode
            if (code != if (follow) 200 else 302) throw IOException("HTTP $code")
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    /** Fills [bytes] as far as there is data. */
    private fun InputStream.fill(bytes: ByteArray): ByteArray {
        var size = 0
        while (size < bytes.size) {
            val count = read(bytes, size, bytes.size - size)
            if (count < 0) break
            size += count
        }
        return bytes
    }
}
