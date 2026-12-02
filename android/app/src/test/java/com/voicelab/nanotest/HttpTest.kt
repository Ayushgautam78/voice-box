package com.voicelab.nanotest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class HttpTest {
    private fun req(s: String) = Http.read(s.toByteArray().inputStream())
    private fun code(s: String) = assertThrows(HttpError::class.java) { req(s) }.code

    @Test fun readsBodyAndKey() {
        val r = req("POST /v1/speech?x=1 HTTP/1.1\r\nAuthorization: Bearer vb_1\r\nContent-Length: 6\r\n\r\nnamaé")
        assertEquals("/v1/speech", r.path); assertEquals("namaé", r.body); assertEquals("vb_1", Http.key(r))
        assertNull(Http.key(req("GET / HTTP/1.1\r\n\r\n")))
    }

    @Test fun refusesBadInput() {
        assertEquals(400, code("hello\r\n\r\n"))
        assertEquals(400, code("GET / HTTP/1.1\r\nContent-Length: -5\r\n\r\n"))
        assertEquals(413, code("POST / HTTP/1.1\r\nContent-Length: 999999999\r\n\r\n"))
        assertEquals(431, code("GET / HTTP/1.1\r\nA: " + "x".repeat(20000)))
        assertEquals(400, code("POST / HTTP/1.1\r\nContent-Length: 10\r\n\r\nabc"))
    }

    @Test fun chunksKeepEveryWord() {
        val t = "One two. Three four! " + "word ".repeat(120) + "end. [laugh] Last one?"
        assertEquals(t.split(" "), Engine.chunks(t).joinToString(" ").split(" "))
        assert(Engine.chunks(t).all { it.length <= 240 })
    }
}
