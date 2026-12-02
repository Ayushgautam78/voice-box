package com.voicelab.nanotest

import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * Hands one recording to the phone's browser, which saves it like any other download.
 * Only this phone can connect, only with the random address, only for this file, and only for three minutes.
 */
class BrowserSave(private val file: File, private val name: String, private val title: String) {
    private val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
    private val token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    val url = "http://127.0.0.1:${server.localPort}/$token"

    init {
        server.soTimeout = 1000
        val end = System.nanoTime() + 180_000_000_000L
        thread(name = "browser-save") {
            server.use { while (System.nanoTime() < end && !closed) try { val s = it.accept(); thread { answer(s) } } catch (_: java.net.SocketTimeoutException) { } catch (_: java.io.IOException) { break } }
        }
    }

    @Volatile private var closed = false
    fun close() { closed = true }

    private fun answer(s: Socket) = try {
        s.use {
            it.soTimeout = 10_000
            val q = Http.read(it.getInputStream()); val out = it.getOutputStream()
            fun send(code: String, type: String, size: Long, extra: String = "") = out.write("HTTP/1.1 $code\r\nContent-Type: $type\r\nContent-Length: $size\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n$extra\r\n".toByteArray())
            val get = q.method == "GET"
            when {
                !get && q.method != "HEAD" -> send("405 Method Not Allowed", "text/plain", 0)
                q.path == "/$token" -> { val b = page().toByteArray(); send("200 OK", "text/html; charset=utf-8", b.size.toLong()); if (get) out.write(b) }
                q.path == "/$token/file" && file.exists() -> {
                    send("200 OK", "audio/wav", file.length(), "Content-Disposition: attachment; filename=\"${name.replace(Regex("[^\\x20-\\x7e]|[\"\\\\]"), "_")}\"; filename*=UTF-8''${URLEncoder.encode(name, "UTF-8").replace("+", "%20")}\r\n")
                    if (get) file.inputStream().use { f -> f.copyTo(out) }
                }
                else -> send("404 Not Found", "text/plain", 0)
            }
            out.flush()
        }
    } catch (_: Exception) { }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")

    private fun page() = """<!doctype html><meta name=viewport content="width=device-width,initial-scale=1"><title>Voice Box</title>
<style>body{font:17px system-ui,sans-serif;margin:0;min-height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:20px;text-align:center;padding:24px;box-sizing:border-box;color:#0b0b0c}h1{font-size:30px;margin:0}p{margin:0;color:#555;overflow-wrap:anywhere}a{background:#0b0b0c;color:#fff;text-decoration:none;font-weight:700;border-radius:18px;padding:18px 44px}</style>
<svg viewBox="0 0 100 100" width=96 aria-hidden=true><rect width=100 height=100 rx=23 fill="#0b0b0c"/><g fill="#fff"><circle cx=35 cy=37 r=7 /><circle cx=65 cy=37 r=7 /><rect x=22.2 y=55.5 width=7.5 height=9 rx=3.75 /><rect x=34.2 y=56 width=7.5 height=18 rx=3.75 /><rect x=46.2 y=56 width=7.5 height=24 rx=3.75 /><rect x=58.2 y=56 width=7.5 height=18 rx=3.75 /><rect x=70.2 y=55.5 width=7.5 height=9 rx=3.75 /></g></svg>
<h1>${esc(title)}</h1><p>${esc(name)}</p><a href="/$token/file" download>Download</a><p>Saved in your Downloads folder</p>
<script>setTimeout(function(){location.href="/$token/file"},500)</script>"""
}
