package com.voicelab.nanotest

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.*

class ExpressionsTest {
    init { Expressions.read(File("../../android-assets/expressions.tsv").let { if (it.exists()) it else File("../../assets/expressions.tsv") }.readLines()) }

    @Test fun tags() {
        val (s, unknown) = Expressions.segments("Hello there. [laughs] That was [slightly pause] funny [pirate voice] indeed. [whispering, sad] Come closer. [normal] Good.")
        assertEquals(listOf("[pirate voice]"), unknown)
        assertEquals(listOf("Hello there.", "That was", "funny   indeed.", "Come closer.", "Good."), s.filterIsInstance<Seg.Say>().map { it.text })
        assertTrue(s[1] is Seg.Noise && s[3] is Seg.Pause)
        val w = (s[5] as Seg.Say).style
        assertTrue(w.breath == 1.0 && w.speed < 0.85)
        assertEquals(Style(), (s[6] as Seg.Say).style)
        assertEquals("surprised", Expressions.find("[surprised]")!![0].name) // saved by older versions
        assertEquals("laughs", Expressions.find("laugh")!![0].name)
        assertTrue(Expressions.find("very angry")!![0].style.gain > Expressions.find("angry")!![0].style.gain)
        assertEquals("One.\nTwo.", (Expressions.segments("One.\nTwo.").first.single() as Seg.Say).text)
    }

    /** A voice-like buzz with a moving pitch, 120 Hz in the middle. */
    private fun voice(): FloatArray { var ph = 0.0; return FloatArray(48000) { val t = it / 24000.0; ph += (120 * 2.0.pow(sin(2 * PI * 0.8 * t) * 2 / 12)) / 24000; (1..12).sumOf { k -> sin(2 * PI * k * ph) / k }.toFloat() * 0.15f } }
    private fun hz(x: FloatArray) = Shape.pitch(x).filter { it > 0 }.map { ln(24000 / it) }
    private fun dev(a: List<Double>) = a.average().let { m -> sqrt(a.sumOf { (it - m) * (it - m) } / a.size) }

    @Test fun deliveryIsHeard() {
        val x = voice(); val a = hz(x)
        val up = Shape.shape(x, 0.8, 3.0, 1.0)
        assertEquals(x.size / 0.8, up.size.toDouble(), 2.0)
        assertEquals(3.0, 12 * (hz(up).average() - a.average()) / ln(2.0), 0.4)
        assertEquals(1.7, dev(hz(Shape.shape(x, 1.0, 0.0, 1.7))) / dev(a), 0.25)
        assertTrue(dev(hz(Shape.shape(x, 1.0, 0.0, 0.0))) < dev(a) * 0.3)
        val w = Shape.whisper(x)
        assertTrue(Shape.pitch(w).count { it > 0 } < w.size / 240 / 5)
        assertEquals(sqrt(x.sumOf { it.toDouble() * it }), sqrt(w.sumOf { it.toDouble() * it }), 3.0)
    }

    @Test fun soundsMatchTheSpeech() {
        val x = FloatArray(24000) { (0.002 * sin(it * 0.1)).toFloat() }
        val y = Expressions.fit(x, 0.1, 2.0)
        assertEquals(0.1 * 10.0.pow(0.1), Expressions.level(y), 0.02)
        assertTrue(Expressions.trim(FloatArray(48000) { if (it in 20000..30000) 0.2f else 0f }).size < 12000)
    }
}
