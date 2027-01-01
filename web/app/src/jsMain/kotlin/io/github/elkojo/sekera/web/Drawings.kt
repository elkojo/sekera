package io.github.elkojo.sekera.web

import kotlinx.browser.document
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement

@JsModule("qr")
private external object Qr {
    /** With "raw": rows of dark (true) and light squares. */
    fun encodeQR(text: String, output: String, options: dynamic): Array<Array<Boolean>>
}

/** The pencil of Google's Material icons, as in the Android app. */
const val PENCIL = "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z"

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
