package com.voicelab.nanotest

import org.junit.Assert.assertEquals
import org.junit.Test

class AsrTest {
    @Test fun sameWordsCountAsCorrect() {
        assertEquals(0, Asr.errors("I am at platform number seven [laugh], near the river bank.", " I'm at platform number 7 near the riverbank"))
        assertEquals(0, Asr.errors("Twenty five people paid 1,200 rupees", "25 people paid 1200 rupees."))
    }

    @Test fun performedSoundsAreNotErrors() {
        assertEquals(0, Asr.errors("[laugh] I have been waiting", "Hahaha, I have been waiting."))
        assertEquals(1, Asr.errors("I have been waiting", "Hahaha, I have been waiting."))
    }

    @Test fun soundAlikesAreEqual() = assertEquals(0, Asr.errors("passport, two photographs for me", "passport to photographs four me"))

    @Test fun squeezeShortensOnlyLongGaps() {
        val sr = 1000
        val tone = FloatArray(1000) { if (it % 2 == 0) 0.5f else -0.5f }
        val x = tone + FloatArray(2000) + tone + FloatArray(100) + tone
        val y = Dsp.squeeze(x, sr)
        assertEquals(3000 + 240 + 100, y.size)
    }

    @Test fun countsSlips() {
        assertEquals(1, Asr.errors("The quick brown fox", "The quit brown fox"))
        assertEquals(2, Asr.errors("rice and milk today", "rice today"))
        assertEquals(1, Asr.errors("hello there", "hello there there"))
        assertEquals(2, Asr.errors("hello there", ""))
    }
}
