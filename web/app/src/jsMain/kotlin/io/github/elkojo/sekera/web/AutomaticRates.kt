package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.RateException
import io.github.elkojo.sekera.Rates
import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlin.js.Promise

/** Off until the user turns it on, because the service then sees the IP address. */
var automaticRates: Boolean
    get() = runCatching { localStorage.getItem("automatic_rates") }.getOrNull() == "true"
    set(value) { runCatching { localStorage.setItem("automatic_rates", "$value") } }

val rates = Rates { address ->
    val stop = js("new AbortController()")
    val timer = window.setTimeout({ stop.abort() }, 10_000)
    try {
        val options = js("({ credentials: 'omit', referrerPolicy: 'no-referrer' })")
        options.signal = stop.signal
        val answer = window.asDynamic().fetch(address, options).unsafeCast<Promise<dynamic>>().await()
        if (answer.ok != true) throw RateException("HTTP ${answer.status}")
        val text = answer.text().unsafeCast<Promise<String>>().await()
        if (text.length > 10_000) throw RateException("Too long")
        text
    } catch (e: CancellationException) {
        throw e
    } catch (e: RateException) {
        throw e
    } catch (e: Throwable) {
        throw RateException("The rate service cannot be reached", e)
    } finally {
        window.clearTimeout(timer)
    }
}
