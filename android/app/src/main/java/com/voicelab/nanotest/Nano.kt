package com.voicelab.nanotest

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min

/** Kotlin port of voice-lab/onnx_tts.py. Sessions open on first use and can be freed one half at a time. */
class Nano(private val open: (String, OrtSession.SessionOptions) -> OrtSession, threads: Int,
           private val silent: Set<Int>, val natural: Boolean = false) : AutoCloseable {
    companion object {
        const val SR = 24000
        const val START = 6561L
        const val STOP = 6562
        const val N_SPEECH = 6561
        const val SIL = 4299L
        const val UP = 480
        const val MAX_PAUSE = 12 // silent tokens in a row (about half a second); unlimited, the model can stall in a pause
        const val MIN_RATIO = 3.5 // speech tokens per text token; normal speech measured 6-12
    }

    class Profile(val cond: FloatArray, val promptToken: LongArray, val promptFeat: FloatArray,
                  val promptFeatLen: Int, val xvector: FloatArray)

    private val layers = if (natural) 24L else 12L
    private val heads = if (natural) 16L else 12L
    private val dim = if (natural) 1024L else 768L
    private val maxPause = if (natural) 20 else MAX_PAUSE
    private val names = if (natural) listOf("nat_step.q8.onnx", "nat_embed_text.onnx", "nat_embed_speech.onnx") else listOf("t3_step.fp16.onnx", "t3_embed_text.onnx", "t3_embed_speech.onnx")
    private val env = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(threads)
        setCPUArenaAllocator(false) // lower resident memory, as on desktop
    }
    private var lm: List<OrtSession>? = null  // step, text embedding, speech embedding
    private var voc: List<OrtSession>? = null // flow, vocoder
    private fun lm() = lm ?: names.map { open(it, opts) }.also { lm = it }
    private fun voc() = voc ?: listOf("flow.fp16.onnx", "hift.fp16.onnx").map { open(it, opts) }.also { voc = it }
    fun freeLm() { lm?.forEach { it.close() }; lm = null }
    fun freeVoc() { voc?.forEach { it.close() }; voc = null }

    /** [read] returns a profile file's bytes (from the app's assets for a built-in voice, or from storage). */
    fun loadProfile(read: (String) -> ByteArray): Profile {
        val shapes = String(read("shapes.txt")).lines().filter { it.isNotBlank() }
            .associate { l -> l.split(" ").let { it[0] to it.drop(1).map(String::toInt) } }
        fun bytes(n: String) = ByteBuffer.wrap(read(n)).order(ByteOrder.LITTLE_ENDIAN)
        fun f32(n: String) = bytes(n).asFloatBuffer().let { b -> FloatArray(b.remaining()).also { b.get(it) } }
        val pt = bytes("prompt_token.i64").asLongBuffer().let { b -> LongArray(b.remaining()).also { b.get(it) } }
        return Profile(f32("cond_emb.f32"), pt, f32("prompt_feat.f32"), shapes.getValue("prompt_feat")[1], f32("xvector.f32"))
    }

    private fun ids(v: LongArray) = OnnxTensor.createTensor(env, LongBuffer.wrap(v), longArrayOf(1, v.size.toLong()))
    private fun f(v: FloatArray, vararg shape: Long) = OnnxTensor.createTensor(env, FloatBuffer.wrap(v), shape)
    private fun floats(t: OnnxTensor) = t.floatBuffer.let { b -> FloatArray(b.remaining()).also { b.get(it) } }

    /** Run with owned inputs: every input tensor is native memory and must be closed. */
    private fun <T> run(s: OrtSession, inputs: Map<String, OnnxTensor>, use: (OrtSession.Result) -> T): T =
        try { s.run(inputs).use(use) } finally { inputs.values.forEach { it.close() } }

    private fun embed(s: OrtSession, v: LongArray) = run(s, mapOf("ids" to ids(v))) { floats(it[0] as OnnxTensor) }

    /** HF order used by T3.inference_turbo: temperature, top-k, top-p, repetition penalty. */
    private fun sample(logits: FloatArray, prev: Set<Int>, rng: Random, temperature: Double, topP: Double,
                       topK: Int = 1000, rep: Double = 1.2): Int {
        val x = DoubleArray(logits.size) { logits[it] / temperature }
        val order = x.indices.sortedBy { x[it] } // ascending
        val n = order.size
        for (i in 0 until n - topK) x[order[i]] = Double.NEGATIVE_INFINITY
        val mx = x[order[n - 1]]
        var total = 0.0
        val p = DoubleArray(n) { exp(x[order[it]] - mx).also { v -> total += v } }
        var cum = 0.0
        for (i in 0 until n - 1) { // keep at least the top token
            cum += p[i] / total
            if (cum <= 1 - topP) x[order[i]] = Double.NEGATIVE_INFINITY else break
        }
        for (t in prev) x[t] = if (x[t] < 0) x[t] * rep else x[t] / rep
        val m2 = x.max()
        var s = 0.0
        val q = DoubleArray(x.size) { exp(x[it] - m2).also { v -> s += v } }
        var u = rng.nextDouble() * s
        for (i in q.indices) { u -= q[i]; if (u <= 0 && q[i] > 0) return i }
        return order[n - 1]
    }

    /** One attempt. Returns the tokens and whether the model stopped by itself (false = hit the runaway cap). */
    private fun attempt(textIds: LongArray, prof: Profile, rng: Random, temperature: Double, topP: Double,
                        step1: (Int) -> Boolean): Pair<List<Int>, Boolean> {
        val (step, eText, eSpeech) = lm()
        val cap = min(1000, 14 * textIds.size + 40) // slow speakers use up to ~12 speech tokens per text token
        val head = prof.cond + embed(eText, textIds) + embed(eSpeech, longArrayOf(START))
        var x = f(head, 1, head.size / dim, dim)
        val pk0 = f(FloatArray(0), layers, 1, heads, 0, 64)
        val pv0 = f(FloatArray(0), layers, 1, heads, 0, 64)
        var last: OrtSession.Result? = null
        val out = ArrayList<Int>()
        val prev = hashSetOf(START.toInt())
        var pause = 0
        try {
            while (out.size < cap) {
                if (step1(out.size)) throw InterruptedException("Cancelled")
                val r = step.run(mapOf("inputs_embeds" to x,
                    "past_k" to (last?.let { it[1] as OnnxTensor } ?: pk0),
                    "past_v" to (last?.let { it[2] as OnnxTensor } ?: pv0)))
                last?.close() // the previous cache is no longer needed once this step has run
                last = r
                val logits = floats(r[0] as OnnxTensor)
                if (pause >= maxPause) for (t in silent) logits[t] = -1e9f
                val tok = sample(logits, prev, rng, temperature, topP)
                if (tok == STOP) return out to true
                pause = if (tok in silent) pause + 1 else 0
                out.add(tok); prev.add(tok)
                x.close()
                x = f(embed(eSpeech, longArrayOf(tok.toLong())), 1, 1, dim)
            }
            return out to false
        } finally { x.close(); pk0.close(); pv0.close(); last?.close() }
    }

    /** Text to speech tokens. A line that ran away, or is too short for its text, is tried again (a little warmer: stalls come from too little variety). */
    fun tokens(textIds: LongArray, prof: Profile, seed: Long, temperature: Double, topP: Double,
               tries: Int, made: (Int) -> Boolean): IntArray {
        var best: List<Int> = emptyList()
        var bestEnded = false
        for (k in 0 until tries) {
            val (t, ended) = attempt(textIds, prof, Random(seed + 1000L * k), temperature + 0.05 * k, topP, made)
            val speech = t.filter { it < N_SPEECH }
            if (ended && speech.size >= MIN_RATIO * textIds.size) return speech.toIntArray()
            if (best.isEmpty() || (ended && (!bestEnded || speech.size > best.size))) { best = speech; bestEnded = ended }
        }
        return best.toIntArray()
    }

    fun render(speech: IntArray, prof: Profile, seed: Long): FloatArray {
        val rng = Random(seed)
        val (flow, hift) = voc()
        val tokens = prof.promptToken + LongArray(speech.size) { speech[it].toLong() } + longArrayOf(SIL, SIL, SIL)
        val n = tokens.size
        val (mel, frames) = run(flow, mapOf(
            "tokens" to ids(tokens),
            "prompt_feat" to f(prof.promptFeat, 1, prof.promptFeatLen.toLong(), 80),
            "xvector" to f(prof.xvector, 1, prof.xvector.size.toLong()),
            "noise" to f(FloatArray(160 * n) { rng.nextGaussian().toFloat() }, 1, 80, 2L * n),
        )) { r -> val o = r[0] as OnnxTensor; floats(o) to o.info.shape[2].toInt() }
        val wav = run(hift, mapOf(
            "mel" to f(mel, 1, 80, frames.toLong()),
            "phase" to f(FloatArray(9) { if (it == 0) 0f else ((rng.nextDouble() * 2 - 1) * PI).toFloat() }, 1, 9, 1),
            "noise" to f(FloatArray(9 * frames * UP) { rng.nextGaussian().toFloat() }, 1, 9, (frames * UP).toLong()),
        )) { r -> floats(r[0] as OnnxTensor) }
        val nf = SR / 50 // same 40 ms fade-in as desktop
        for (i in 0 until min(2 * nf, wav.size)) {
            wav[i] *= if (i < nf) 0f else ((cos(PI + PI * (i - nf) / (nf - 1)) + 1) / 2).toFloat()
        }
        return wav
    }

    override fun close() { freeLm(); freeVoc(); opts.close() }
}
