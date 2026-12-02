package com.voicelab.nanotest

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

/** A download that is cut off twice must still end up byte-identical. */
class FetchTest {
    @Test fun resumesAfterCuts() {
        val data = ByteArray(1_000_003).also { java.util.Random(3).nextBytes(it) }
        val s = ServerSocket(0)
        var requests = 0
        thread(isDaemon = true) {
            while (true) s.accept().use { c ->
                val r = Http.read(c.getInputStream())
                val from = r.headers["range"]?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
                val end = if (requests++ < 2) from + (data.size - from) / 2 - 7 else data.size
                c.getOutputStream().run {
                    write(("HTTP/1.1 ${if (from > 0) 206 else 200} OK\r\nContent-Length: ${data.size - from}\r\nConnection: close\r\n\r\n").toByteArray())
                    write(data, from, end - from); flush()
                }
            }
        }
        val f = File.createTempFile("vbox", ".part").apply { delete() }
        var tries = 0
        while (f.length() < data.size && tries++ < 6) try { Packs.fetch("http://127.0.0.1:${s.localPort}/x", f, data.size.toLong()) { _, _ -> } } catch (_: java.io.IOException) { }
        assertEquals(3, requests)
        org.junit.Assert.assertArrayEquals(data, f.readBytes())
    }
}
