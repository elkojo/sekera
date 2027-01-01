package io.github.elkojo.sekera

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** For [Rates]. */
suspend fun downloadText(url: String): String = withContext(Dispatchers.IO) {
    val connection = URL(url).openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", "Sekera") // the default would name the phone's model
        if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
        val buffer = ByteArray(10_000)
        var size = 0
        connection.inputStream.use { input ->
            while (size < buffer.size) {
                val count = input.read(buffer, size, buffer.size - size)
                if (count < 0) break
                size += count
            }
        }
        buffer.decodeToString(0, size)
    } catch (e: IOException) {
        throw RateException("The rate service cannot be reached", e)
    } finally {
        connection.disconnect()
    }
}
