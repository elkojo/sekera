package io.github.elkojo.sekera.web

import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.HTMLVideoElement
import org.w3c.dom.ImageData
import sekera.sync.Invite

@JsModule("qr/decode.js")
private external object QrReader {
    /** Throws if there is no code in the picture. */
    fun decodeQR(image: ImageData): String
}

private val camera: dynamic get() = window.navigator.asDynamic().mediaDevices

fun canScan(): Boolean = camera != null && camera.getUserMedia != null

/** Looks for an invite with the camera. The pictures never leave the browser. */
fun scanInvite(found: (String) -> Unit) {
    var stream: dynamic = null
    var open = true
    fun stop() {
        open = false
        if (stream != null) stream.getTracks().forEach { track: dynamic -> track.stop() }
    }
    dialog(t("scan"), closed = ::stop) { close ->
        add("p", text = t("scan_help"))
        val video = add("video", "camera") as HTMLVideoElement
        video.muted = true
        video.setAttribute("playsinline", "") // iPhones would show it on the whole screen
        add("div", "end-buttons") { button(t("cancel"), "plain") { close() } }
        val canvas = document.createElement("canvas") as HTMLCanvasElement
        val picture = canvas.getContext("2d", js("({ willReadFrequently: true })")) as CanvasRenderingContext2D

        fun look() {
            if (!open) return
            if (video.videoWidth > 0) {
                val scale = minOf(1.0, 900.0 / maxOf(video.videoWidth, video.videoHeight))
                canvas.width = (video.videoWidth * scale).toInt()
                canvas.height = (video.videoHeight * scale).toInt()
                picture.drawImage(video, 0.0, 0.0, canvas.width.toDouble(), canvas.height.toDouble())
                val image = picture.getImageData(0.0, 0.0, canvas.width.toDouble(), canvas.height.toDouble())
                val text = try { QrReader.decodeQR(image) } catch (_: Throwable) { null }
                if (text != null && Invite.read(text) != null) {
                    close()
                    found(text)
                    return
                }
            }
            window.setTimeout(::look, 150)
        }

        camera.getUserMedia(js("({ video: { facingMode: 'environment', width: { ideal: 1280 } } })")).then({ it: dynamic ->
            stream = it
            if (open) {
                video.asDynamic().srcObject = it
                video.asDynamic().play()
                look()
            } else stop()
        }, { _: dynamic ->
            close()
            toast(t("web_no_camera"))
        })
    }
}
