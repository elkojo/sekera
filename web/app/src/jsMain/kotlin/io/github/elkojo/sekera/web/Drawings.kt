package io.github.elkojo.sekera.web

import kotlinx.browser.document
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement

@JsModule("qr")
private external object Qr {
    /** With "raw": rows of dark (true) and light squares. */
    fun encodeQR(text: String, output: String, options: dynamic): Array<Array<Boolean>>
}

// From Google's Material icons, as in the Android app.

const val PENCIL = "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"

const val SHARE = "M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92 1.61 0 2.92-1.31 2.92-2.92s-1.31-2.92-2.92-2.92z"
const val MORE = "M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z"
const val GEAR = "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z"

private fun drawing(size: Int, path: String): Element {
    fun element(tag: String, vararg attributes: Pair<String, String>) =
        document.createElementNS("http://www.w3.org/2000/svg", tag).also { for ((name, value) in attributes) it.setAttribute(name, value) }
    return element("svg", "viewBox" to "0 0 $size $size").also { it.appendChild(element("path", "d" to path)) }
}

fun HTMLElement.icon(path: String) {
    appendChild(drawing(24, path)).unsafeCast<Element>().setAttribute("aria-hidden", "true")
}

/** Always dark on white, also in the dark design, because some scanners need that. */
fun HTMLElement.qrCode(text: String, name: String) {
    val rows = Qr.encodeQR(text, "raw", js("({ ecc: 'low', border: 4 })"))
    val path = StringBuilder()
    for ((y, row) in rows.withIndex()) {
        var x = 0
        while (x < row.size) {
            val start = x
            while (x < row.size && row[x]) x++
            if (x > start) path.append("M$start ${y}h${x - start}v1H${start}z") else x++
        }
    }
    val code = drawing(rows.size, path.toString())
    code.setAttribute("class", "qr")
    code.setAttribute("role", "img")
    code.setAttribute("aria-label", name)
    appendChild(code)
}
