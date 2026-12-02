package com.voicelab.nanotest

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class BrowserSaveTest {
    @Test fun servesOnlyThisFile() {
        val f = File.createTempFile("take", ".wav").apply { writeBytes(ByteArray(300_000) { (it * 7).toByte() }); deleteOnExit() }
        val b = BrowserSave(f, "VoiceBox \"रिया\" 1.wav", "<b>Riya")
        fun get(u: String) = URL(u).openConnection() as HttpURLConnection
        val c = get(b.url + "/file")
        assertArrayEquals(f.readBytes(), c.inputStream.readBytes())
        assertTrue(c.getHeaderField("Content-Disposition").startsWith("attachment; filename=\"VoiceBox _"))
        assertTrue(get(b.url).inputStream.readBytes().decodeToString().contains("&lt;b>Riya"))
        assertEquals(404, get(b.url.dropLast(1) + "/file").responseCode)
        assertEquals(404, get(b.url.substringBeforeLast("/") + "/").responseCode)
        b.close()
    }
}
