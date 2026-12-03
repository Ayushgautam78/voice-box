package com.voicelab.nanotest

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Mixed-radix complex FFT for lengths made of small primes (960 = 2^6 * 3 * 5). */
class Fft(private val n: Int) {
    private val c = DoubleArray(n) { cos(-2 * PI * it / n) }
    private val s = DoubleArray(n) { sin(-2 * PI * it / n) }

    private fun go(re: DoubleArray, im: DoubleArray, off: Int, stride: Int, n: Int, oR: DoubleArray, oI: DoubleArray, at: Int) {
        if (n == 1) { oR[at] = re[off]; oI[at] = im[off]; return }
        val p = if (n % 2 == 0) 2 else if (n % 3 == 0) 3 else 5
        val m = n / p
        for (k in 0 until p) go(re, im, off + k * stride, stride * p, m, oR, oI, at + k * m)
        val tr = DoubleArray(p); val ti = DoubleArray(p)
        val step = this.n / n
        for (j in 0 until m) {
            for (k in 0 until p) { val w = (j * k * step) % this.n; val a = oR[at + k * m + j]; val b = oI[at + k * m + j]; tr[k] = a * c[w] - b * s[w]; ti[k] = a * s[w] + b * c[w] }
            for (q in 0 until p) {
                var x = 0.0; var y = 0.0
                for (k in 0 until p) { val w = (q * k * (this.n / p)) % this.n; x += tr[k] * c[w] - ti[k] * s[w]; y += tr[k] * s[w] + ti[k] * c[w] }
                oR[at + q * m + j] = x; oI[at + q * m + j] = y
            }
        }
    }

    fun forward(re: DoubleArray, im: DoubleArray, oR: DoubleArray, oI: DoubleArray) = go(re, im, 0, 1, n, oR, oI, 0)
}

/** Neural noise remover (DPDFNet-2 48 kHz, Apache-2.0, Ceva): same steps as voice-lab/clean.py. */
class Denoiser(open: (String, OrtSession.SessionOptions) -> OrtSession, threads: Int) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(min(2, threads)) }
    private val net = open("denoise.onnx", opts)
    private val init: FloatArray

    init {
        val m = net.metadata.customMetadata
        init = FloatArray(m.getValue("state_size").toInt())
        m.getValue("erb_norm_init").split(",").forEachIndexed { i, v -> init[i] = v.toFloat() }
        val k = m.getValue("erb_norm_state_size").toInt()
        m.getValue("spec_norm_init").split(",").forEachIndexed { i, v -> init[k + i] = v.toFloat() }
    }

    /** [strength] 0..1 blends cleaned and original. 24 kHz in and out. */
    fun clean(x24: FloatArray, strength: Float, tell: (Float) -> Unit = {}): FloatArray {
        if (strength <= 0f || x24.isEmpty()) return x24
        val x48 = Dsp.resample(x24, 24000, 48000)
        val x = FloatArray(N / 2 + x48.size + N / 2 + 5 * H).also { x48.copyInto(it, N / 2) }
        val win = DoubleArray(N) { sin(PI / 2 * sin(PI * (it + 0.5) / N).pow(2)) }
        val fft = Fft(N)
        val out = DoubleArray(x.size + N)
        val frames = (x.size - N) / H + 1
        val past = ArrayDeque<Pair<DoubleArray, DoubleArray>>()
        var state = OnnxTensor.createTensor(env, FloatBuffer.wrap(init.clone()), longArrayOf(init.size.toLong()))
        var held: OrtSession.Result? = null
        val zero = DoubleArray(N)
        try {
            for (i in 0 until frames) {
                val fr = DoubleArray(N) { x[i * H + it] * win[it] }
                val re = DoubleArray(N); val im = DoubleArray(N)
                fft.forward(fr, zero, re, im)
                past.addLast(re to im)
                val spec = FloatArray(BINS * 2) { if (it % 2 == 0) re[it / 2].toFloat() else im[it / 2].toFloat() }
                val r = OnnxTensor.createTensor(env, FloatBuffer.wrap(spec), longArrayOf(1, 1, BINS.toLong(), 2)).use { net.run(mapOf("spec" to it, "state_in" to state)) }
                val y = (r[0] as OnnxTensor).floatBuffer
                if (held == null) state.close() else held!!.close()
                held = r
                state = r[1] as OnnxTensor
                if (i >= 4) { // the network answers four frames late
                    val (pr, pi) = past.removeFirst()
                    val a = DoubleArray(N); val b = DoubleArray(N)
                    for (k in 0 until BINS) {
                        a[k] = strength * y.get(2 * k) + (1 - strength) * pr[k]
                        b[k] = -(strength * y.get(2 * k + 1) + (1 - strength) * pi[k]) // conjugate: a forward FFT then acts as the inverse
                    }
                    for (k in 1 until N / 2) { a[N - k] = a[k]; b[N - k] = -b[k] }
                    val oR = DoubleArray(N); val oI = DoubleArray(N)
                    fft.forward(a, b, oR, oI)
                    val at = (i - 4) * H
                    for (k in 0 until N) out[at + k] += oR[k] / N * win[k]
                }
                if (i % 40 == 0) tell(i / frames.toFloat())
            }
        } finally { if (held == null) state.close() else held!!.close() }
        return Dsp.resample(FloatArray(x48.size) { out[N / 2 + it].toFloat() }, 48000, 24000).copyOf(x24.size)
    }

    override fun close() { net.close(); opts.close() }

    private companion object { const val N = 960; const val H = 480; const val BINS = 481 }
}

/** The listener's sound settings. All of it runs after the voice is made, so a change can be re-applied without speaking again. */
data class Tone(val noise: Int = 70, val clarity: Int = 35, val bass: Int = 0, val bright: Int = 20, val speed: Int = 100, val loudness: Int = -16) {
    companion object {
        val PRESETS = listOf("Crystal" to Tone(), "Natural" to Tone(50, 0, 0, 0), "Warm" to Tone(70, 15, 45, 0), "Radio" to Tone(85, 60, 30, 30, 100, -14), "Untouched" to Tone(0, 0, 0, 0, 100, -16))
    }
}

object Sound {
    private fun biquad(x: FloatArray, b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
        var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        for (i in x.indices) {
            val v = x[i].toDouble()
            val o = (b0 * v + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0
            x2 = x1; x1 = v; y2 = y1; y1 = o; x[i] = o.toFloat()
        }
    }

    private fun shelf(x: FloatArray, sr: Int, fc: Double, db: Double, high: Boolean) {
        if (abs(db) < 0.1) return
        val A = 10.0.pow(db / 40); val w = 2 * PI * fc / sr; val c = cos(w); val al = sin(w) / 2 * sqrt(2.0); val q = 2 * sqrt(A) * al; val h = if (high) -1 else 1
        biquad(x, A * ((A + 1) - h * (A - 1) * c + q), h * 2 * A * ((A - 1) - h * (A + 1) * c), A * ((A + 1) - h * (A - 1) * c - q),
            (A + 1) + h * (A - 1) * c + q, -h * 2 * ((A - 1) + h * (A + 1) * c), (A + 1) + h * (A - 1) * c - q)
    }

    private fun peak(x: FloatArray, sr: Int, fc: Double, db: Double, q: Double) {
        if (abs(db) < 0.1) return
        val A = 10.0.pow(db / 40); val w = 2 * PI * fc / sr; val c = cos(w); val al = sin(w) / (2 * q)
        biquad(x, 1 + al * A, -2 * c, 1 - al * A, 1 + al / A, -2 * c, 1 - al / A)
    }

    private fun highpass(x: FloatArray, sr: Int, fc: Double) {
        val w = 2 * PI * fc / sr; val c = cos(w); val al = sin(w) / sqrt(2.0)
        biquad(x, (1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al)
    }

    /** Change speed without changing pitch (WSOLA, 30 ms windows). */
    fun stretch(x: FloatArray, speed: Double, sr: Int): FloatArray {
        if (abs(speed - 1) < 0.01 || x.size < sr / 4) return x
        val n = sr * 30 / 1000 / 2 * 2; val hop = n / 2; val seek = sr * 8 / 1000
        val outLen = (x.size / speed).toInt()
        val out = FloatArray(outLen + n)
        val win = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / n)).toFloat() }
        var at = 0
        var prev = 0
        while (at < outLen) {
            val want = (at * speed).toInt()
            var pos = want
            if (at > 0) {
                val natural = prev + hop // what would have come next
                if (natural + hop < x.size) {
                    var best = Double.NEGATIVE_INFINITY
                    for (p in max(0, want - seek)..min(x.size - hop - 1, want + seek)) {
                        var dot = 0.0; var e = 1e-9
                        for (k in 0 until hop step 2) { dot += x[p + k] * x[natural + k]; e += x[p + k] * x[p + k] }
                        val score = dot / sqrt(e)
                        if (score > best) { best = score; pos = p }
                    }
                }
            }
            for (k in 0 until n) if (pos + k in x.indices) out[at + k] += x[pos + k] * win[k]
            prev = pos
            at += hop
        }
        return out.copyOf(outLen)
    }

    /** Noise removal, tone, speed and loudness, in that order. */
    fun finish(speech: Raw, sr: Int, t: Tone, denoiser: Denoiser?, tell: (Float) -> Unit = {}): FloatArray {
        val raw = speech.pcm
        var x = denoiser?.clean(raw, t.noise / 100f, tell)?.let { if (it === raw) raw.clone() else it } ?: raw.clone()
        for (r in speech.keep) for (i in r) if (i < x.size) x[i] = raw[i] // breath is not noise
        highpass(x, sr, 60.0)
        shelf(x, sr, 180.0, t.bass * 0.08, false)
        peak(x, sr, 3200.0, t.clarity * 0.06, 0.9)
        shelf(x, sr, 6500.0, t.bright * 0.08, true)
        x = stretch(x, t.speed / 100.0, sr)
        return Dsp.master(x, sr, t.loudness.toDouble())
    }
}

/** Hindi speech (Kokoro-82M, Apache-2.0). Phonemes come from a pronunciation list, with rules for unknown words. */
class Hindi(open: (String, OrtSession.SessionOptions) -> OrtSession, read: (String) -> ByteArray, threads: Int) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(threads); setCPUArenaAllocator(false) }
    private val net = open("kokoro.onnx", opts)
    private val words = HashMap<String, String>().apply { String(read("hindi_words.txt")).lineSequence().forEach { l -> val t = l.indexOf('\t'); if (t > 0) put(l.substring(0, t), l.substring(t + 1)) } }
    private val vocab = HashMap<Char, Long>().apply { String(read("hindi_tokens.txt")).lineSequence().forEach { l -> val t = l.indexOf('\t'); if (t > 0 && l.length > t + 1) put(l[t + 1], l.substring(0, t).toLong()) } }

    fun speak(text: String, style: FloatArray): FloatArray {
        val ids = longArrayOf(0) + HindiText.phonemes(text) { words[it] }.mapNotNull { vocab[it] }.take(500).toLongArray() + longArrayOf(0)
        val row = (ids.size - 2).coerceIn(0, style.size / 256 - 1)
        val inputs = mapOf("input_ids" to OnnxTensor.createTensor(env, java.nio.LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())),
            "style" to OnnxTensor.createTensor(env, FloatBuffer.wrap(style.copyOfRange(row * 256, row * 256 + 256)), longArrayOf(1, 256)),
            "speed" to OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(1f)), longArrayOf(1)))
        try { net.run(inputs).use { r -> val b = (r[0] as OnnxTensor).floatBuffer; return FloatArray(b.remaining()).also { b.get(it) } } }
        finally { inputs.values.forEach { it.close() } }
    }

    override fun close() { net.close(); opts.close() }
}

/** Kotlin port of voice-lab/hindi.py; pure, so it is unit-tested on the JVM. */
object HindiText {
    private val C = "कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहळ".toList().zip(
        "k kʰ ɡ ɡʰ ŋ c cʰ ɟ ɟʰ ɲ ʈ ʈʰ ɖ ɖʰ ɳ t tʰ d dʰ n p pʰ b bʰ m j ɾ l ʋ ʃ ʂ s h ɭ".split(" ")).toMap()
    private val NUKTA = mapOf('क' to "q", 'ख' to "x", 'ग' to "ɣ", 'ज' to "z", 'ड' to "ɽ", 'ढ' to "ɽʰ", 'फ' to "f", 'य' to "j")
    private val V = mapOf('अ' to "ʌ", 'आ' to "aː", 'इ' to "ɪ", 'ई' to "iː", 'उ' to "ʊ", 'ऊ' to "uː", 'ऋ' to "ɾɪ", 'ए' to "eː", 'ऐ' to "ɛː", 'ओ' to "oː", 'औ' to "ɔː", 'ऑ' to "ɔ", 'ऍ' to "æ")
    private val M = mapOf('ा' to "aː", 'ि' to "ɪ", 'ी' to "iː", 'ु' to "ʊ", 'ू' to "uː", 'ृ' to "ɾɪ", 'े' to "eː", 'ै' to "ɛː", 'ो' to "oː", 'ौ' to "ɔː", 'ॉ' to "ɔ", 'ॅ' to "æ")
    private val DIGITS = "शून्य एक दो तीन चार पाँच छह सात आठ नौ".split(" ")
    private val TOKEN = Regex("[\\u0900-\\u0963\\u0970-\\u097F]+|[0-9\\u0966-\\u096F]|[।॥.,!?;:—-]")

    private class Syl(val c: String, var v: String, var m: String)

    fun rules(word: String): String {
        val w = java.text.Normalizer.normalize(word, java.text.Normalizer.Form.NFD)
        val u = ArrayList<Syl>()
        var i = 0
        while (i < w.length) {
            val ch = w[i]
            if (i + 1 < w.length && w[i + 1] == '़' && ch in NUKTA) { u.add(Syl(NUKTA.getValue(ch), "ə", "")); i++ }
            else if (ch in C) u.add(Syl(C.getValue(ch), "ə", ""))
            else if (ch in V) u.add(Syl("", V.getValue(ch), ""))
            else if (ch in M && u.isNotEmpty()) u.last().v = M.getValue(ch)
            else if (ch == '्' && u.isNotEmpty()) u.last().v = ""
            else if ((ch == 'ं' || ch == 'ँ') && u.isNotEmpty()) u.last().m = "n"
            else if (ch == 'ः' && u.isNotEmpty()) u.last().m = "h"
            i++
        }
        val n = u.size
        if (n > 1 && u[n - 1].v == "ə" && u[n - 1].m.isEmpty() && u[n - 2].v.isNotEmpty()) u[n - 1].v = ""
        var k = n - 2
        while (k > 0) { // the silent 'a' between two sounded syllables
            if (u[k].v == "ə" && u[k].m.isEmpty() && u[k - 1].v.isNotEmpty() && u[k + 1].v.isNotEmpty() && u[k].c.isNotEmpty()) { u[k].v = ""; k-- }
            k--
        }
        val vow = u.indices.filter { u[it].v.isNotEmpty() }
        val heavy = vow.filter { 'ː' in u[it].v }
        val st = if (heavy.isNotEmpty() && heavy[0] != vow.last()) heavy[0] else vow.firstOrNull() ?: -1
        val out = StringBuilder()
        u.forEachIndexed { j, x ->
            var v = x.v
            if (v == "ə" && j == st) v = "ʌ"
            if (j == n - 1 && (v == "iː" || v == "uː") && vow.size > 1) v = v.take(1)
            var nas = ""
            if (x.m == "n") {
                val nx = if (j + 1 < n) u[j + 1].c else ""
                if (nx.isEmpty()) v = v.replace("ː", "") + "̃"
                else nas = when (nx[0]) { 'k', 'ɡ' -> "ŋ"; 'c', 'ɟ' -> "ɲ"; 'ʈ', 'ɖ' -> "ɳ"; 'p', 'b', 'm' -> "m"; else -> "n" }
            }
            out.append(x.c).append(if (j == st) "ˈ" else "").append(v).append(nas).append(if (x.m == "h") "h" else "")
        }
        return out.toString()
    }

    fun phonemes(text: String, lookup: (String) -> String?): String = TOKEN.findAll(text).map { it.value }.map { t ->
        when {
            t.length == 1 && t[0].isDigit() -> DIGITS[Character.digit(t[0], 10)].let { lookup(it) ?: rules(it) }
            t == "।" || t == "॥" -> "."
            t == "-" -> ","
            t.length == 1 && t[0] in ".,!?;:—" -> t
            else -> lookup(t) ?: rules(t)
        }
    }.joinToString(" ").replace(Regex(" ([.,!?;:])"), "$1")
}
