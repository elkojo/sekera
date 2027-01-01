package sekera.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

public actual fun openRelay(address: String): RelayConnection = BrowserRelay(address, 20_000)

private external class WebSocket(address: String) {
    var onopen: (dynamic) -> Unit
    var onmessage: (dynamic) -> Unit
    var onerror: (dynamic) -> Unit
    var onclose: (dynamic) -> Unit
    fun send(text: String)
    fun close()
}

/** The same as `WebRelay` on Android, with the connection of the browser. */
internal class BrowserRelay(override val address: String, private val timeout: Long) : RelayConnection {
    private val incoming = Channel<JsonArray>(Channel.UNLIMITED)
    private val waiting = mutableListOf<String>()
    private var open = false
    private var closed = false
    private var requests = 0
    private val socket = try {
        WebSocket(address)
    } catch (e: Throwable) {
        throw RelayException("$address: ${e.message}")
    }

    init {
        socket.onopen = {
            open = true
            waiting.forEach(socket::send)
            waiting.clear()
        }
        socket.onmessage = { message ->
            (message.data as? String)?.let { decodeOrNull<JsonArray>(it) }?.let { if (it.size >= 2) incoming.trySend(it) }
        }
        socket.onerror = { end() }
        socket.onclose = { end() }
    }

    private fun end() {
        closed = true
        incoming.close()
    }

    override suspend fun fetch(author: String, since: Long, until: Long): List<NostrEvent> {
        val name = "f${requests++}"
        val events = mutableListOf<NostrEvent>()
        send(request(name, listOf(author), since, until))
        waitFor { message ->
            when (message.text(0)) {
                "EVENT" -> if (message.text(1) == name) message.event()?.let { events += it }
                "EOSE" -> if (message.text(1) == name) return@waitFor true
                "CLOSED" -> if (message.text(1) == name) throw RelayException("$address: ${message.text(2)}")
            }
            false
        }
        send("""["CLOSE","$name"]""")
        return events.filter { it.pubkey == author && it.kind == APP_DATA }
    }

    override suspend fun publish(event: NostrEvent): Boolean {
        send("""["EVENT",${event.json}]""")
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
            if (message.text(0) == "EVENT") message.event()?.let { if (it.pubkey in authors) onEvent(it) }
        }
    }

    override fun close() {
        end()
        socket.close()
    }

    private fun request(name: String, authors: Collection<String>, since: Long, until: Long?): String {
        val end = if (until == null) "" else ""","until":$until,"limit":500"""
        return """["REQ","$name",{"authors":[${authors.joinToString { "\"$it\"" }}],"kinds":[$APP_DATA],"since":${maxOf(since, 0)}$end}]"""
    }

    private fun send(message: String) {
        if (closed) throw RelayException("$address: connection lost")
        if (open) socket.send(message) else waiting += message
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
    }

    private fun JsonArray.text(index: Int): String? = (getOrNull(index) as? JsonPrimitive)?.contentOrNull

    private fun JsonArray.event(): NostrEvent? = getOrNull(2)?.let { Nostr.readEvent(it.toString()) }
}
