package sekera.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

public actual fun openRelay(address: String): RelayConnection = WebRelay.open(address)

public class WebRelay private constructor(override val address: String, private val timeout: Long) : RelayConnection {
    private val incoming = Channel<JsonArray>(Channel.UNLIMITED)
    private lateinit var socket: WebSocket
    private var requests = 0

    override suspend fun fetch(author: String, since: Long, until: Long): List<NostrEvent> {
        val name = "f${requests++}"
        val events = mutableListOf<NostrEvent>()
        send(request(name, listOf(author), since, until))
        waitFor { message ->
            when (message.text(0)) {
                "EVENT" -> if (message.text(1) == name) Nostr.readEvent(message[2].toString())?.let { events += it }
                "EOSE" -> if (message.text(1) == name) return@waitFor true
                "CLOSED" -> if (message.text(1) == name) throw RelayException("$address: ${message.text(2)}")
            }
            false
        }
        send(buildJsonArray { add("CLOSE"); add(name) })
        return events.filter { it.pubkey == author && it.kind == APP_DATA }
    }

    override suspend fun publish(event: NostrEvent): Boolean {
        if (!socket.send("""["EVENT",${event.json}]""")) throw RelayException("$address: connection lost")
        var accepted = false
        waitFor { message ->
            if (message.text(0) != "OK" || message.text(1) != event.id) return@waitFor false
            accepted = (message.getOrNull(2) as? JsonPrimitive)?.booleanOrNull == true || message.text(3).orEmpty().startsWith("duplicate")
            true
        }
        return accepted
    }

    override suspend fun listen(authors: Collection<String>, since: Long, onEvent: suspend (NostrEvent) -> Unit): Nothing {
        send(request("live", authors, since, null))
        while (true) {
            val message = receive()
            if (message.text(0) == "CLOSED") throw RelayException("$address: ${message.text(2)}")
            if (message.text(0) == "EVENT") Nostr.readEvent(message[2].toString())?.let { if (it.pubkey in authors) onEvent(it) }
        }
    }

    override fun close() {
        socket.cancel()
    }

    private fun request(name: String, authors: Collection<String>, since: Long, until: Long?) = buildJsonArray {
        add("REQ")
        add(name)
        addJsonObject {
            putJsonArray("authors") { authors.forEach { add(it) } }
            putJsonArray("kinds") { add(APP_DATA) }
            put("since", maxOf(since, 0))
            if (until != null) put("until", until)
            if (until != null) put("limit", 500)
        }
    }

    private fun send(message: JsonArray) {
        if (!socket.send(message.toString())) throw RelayException("$address: connection lost")
    }

    private suspend fun waitFor(done: (JsonArray) -> Boolean) {
        try {
            withTimeout(timeout) { while (!done(receive())) Unit }
        } catch (e: TimeoutCancellationException) {
            throw RelayException("$address: no answer", e)
        }
    }

    private suspend fun receive(): JsonArray = try {
        incoming.receive()
    } catch (e: ClosedReceiveChannelException) {
        throw RelayException("$address: connection closed", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw RelayException("$address: ${e.message}", e)
    }

    private fun JsonArray.text(index: Int): String? = (getOrNull(index) as? JsonPrimitive)?.contentOrNull

    private inner class Listener : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) {
            decodeOrNull<JsonArray>(text)?.let { if (it.size >= 2) incoming.trySend(it) }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
            incoming.close()
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            incoming.close(RelayException("connection failed", t))
        }
    }

    public companion object {
        private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).pingInterval(4, TimeUnit.MINUTES).build()

        /** Connects in the background. Problems show up as [RelayException] on first use. */
        public fun open(address: String, timeoutMillis: Long = 20_000): WebRelay {
            val relay = WebRelay(address, timeoutMillis)
            val request = Request.Builder().url(address).header("User-Agent", "Sekera").build()
            relay.socket = client.newWebSocket(request, relay.Listener())
            return relay
        }
    }
}
