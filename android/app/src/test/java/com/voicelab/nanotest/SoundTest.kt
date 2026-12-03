package com.voicelab.nanotest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class SoundTest {
    @Test fun fftMatchesDirectTransform() {
        val n = 960
        val rnd = java.util.Random(1)
        val re = DoubleArray(n) { rnd.nextGaussian() }; val im = DoubleArray(n) { rnd.nextGaussian() }
        val a = DoubleArray(n); val b = DoubleArray(n)
        Fft(n).forward(re, im, a, b)
        for (k in intArrayOf(0, 1, 7, 480, 959)) {
            var x = 0.0; var y = 0.0
            for (t in 0 until n) { val w = -2 * PI * k * t / n; x += re[t] * cos(w) - im[t] * sin(w); y += re[t] * sin(w) + im[t] * cos(w) }
            assertEquals(x, a[k], 1e-8); assertEquals(y, b[k], 1e-8)
        }
    }

    private fun tone(hz: Double, sec: Double, sr: Int = 24000) = FloatArray((sr * sec).toInt()) { (0.4 * sin(2 * PI * hz * it / sr)).toFloat() }
    private fun crossings(x: FloatArray) = (1 until x.size).count { x[it - 1] < 0 && x[it] >= 0 }
    private fun rms(x: FloatArray) = sqrt(x.sumOf { it.toDouble() * it } / x.size)

    @Test fun stretchChangesLengthNotPitch() {
        val x = tone(220.0, 2.0)
        for (s in listOf(0.7, 1.4)) {
            val y = Sound.stretch(x, s, 24000)
            assertEquals(x.size / s, y.size.toDouble(), 2.0)
            assertEquals(220.0, crossings(y) / (y.size / 24000.0), 6.0)
        }
    }

    @Test fun slidersMoveTheRightBand() {
        fun gain(hz: Double, t: Tone) = rms(Sound.finish(Raw(tone(hz, 1.0)), 24000, t, null)) / rms(Sound.finish(Raw(tone(1000.0, 1.0)), 24000, t, null))
        val flat = Tone(0, 0, 0, 0)
        // loudness is levelled afterwards, so compare one band against another inside a mix
        fun band(t: Tone, hz: Double): Double {
            val lo = tone(hz, 1.0); val mid = tone(1000.0, 1.0)
            val y = Sound.finish(Raw(FloatArray(lo.size) { (lo[it] + mid[it]) / 2 }), 24000, t, null)
            fun level(f: Double): Double { var c = 0.0; var s = 0.0; for (i in y.indices) { c += y[i] * cos(2 * PI * f * i / 24000); s += y[i] * sin(2 * PI * f * i / 24000) }; return sqrt(c * c + s * s) }
            return level(hz) / level(1000.0)
        }
        assertTrue(gain(1000.0, flat) > 0.99)
        assertTrue(band(flat.copy(bass = 100), 120.0) > 1.6 * band(flat, 120.0))
        assertTrue(band(flat.copy(bass = -100), 120.0) < 0.7 * band(flat, 120.0))
        assertTrue(band(flat.copy(bright = 100), 9000.0) > 1.6 * band(flat, 9000.0))
        assertTrue(band(flat.copy(clarity = 100), 3200.0) > 1.4 * band(flat, 3200.0))
        assertTrue(Sound.finish(Raw(tone(300.0, 1.0)), 24000, flat.copy(loudness = -10), null).all { abs(it) < 1f })
    }

    @Test fun halfFloats() {
        assertEquals(1f, Engine.half(0x3C00), 0f); assertEquals(-2f, Engine.half(0xC000), 0f)
        assertEquals(0f, Engine.half(0), 0f); assertEquals(5.9604645E-8f, Engine.half(1), 0f); assertEquals(0.333f, Engine.half(0x3555), 0.001f)
    }

    /** Same phonemes as the Python reference (cases made by hindi.py cases). */
    @Test fun hindiMatchesPython() {
        val lines = javaClass.classLoader!!.getResource("hindi_cases.tsv")!!.readText(Charsets.UTF_8).lines().filter { it.isNotEmpty() }
        assertTrue(lines.size > 300)
        for (l in lines) { val (w, p) = l.split("\t"); assertEquals(w, p, HindiText.rules(w)) }
        assertEquals("नाम|दो, दो|एक.", HindiText.phonemes("नाम 2, 2 १।") { it }.replace(" दो, ", "|दो, ").replace(" एक", "|एक"))
    }
}
