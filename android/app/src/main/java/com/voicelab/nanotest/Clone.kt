package com.voicelab.nanotest

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Kotlin port of voice-lab/onnx_clone.py: any voice note -> voice profile, on the phone. */
object Dsp {
    private const val MAX_SECONDS = 60

    private class FloatList {
        var a = FloatArray(1 shl 16)
        var size = 0
        fun add(v: Float) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v }
        fun toArray() = a.copyOf(size)
    }

    /** Shorten silent gaps to a quarter second: long gaps in the sample teach the voice to stall (20 ms frames, 35 dB down). */
    fun squeeze(x: FloatArray, sr: Int): FloatArray {
        val h = sr / 50
        val n = x.size / h
        if (n == 0) return x
        val db = DoubleArray(n) { i -> var s = 1e-12; for (k in i * h until (i + 1) * h) s += x[k].toDouble() * x[k]; 10 * log10(s / h) }
        val loud = db.sorted()[(n - 1) * 95 / 100]
        val out = FloatList()
        var run = 0
        for (i in 0 until n) {
            run = if (db[i] < loud - 35) run + 1 else 0
            if (run <= 12) for (k in i * h until (i + 1) * h) out.add(x[k])
        }
        return out.toArray()
    }

    /** Bring speech to about -16 LUFS (normal for phone audio) and round off peaks so it never clips. */
    fun master(x: FloatArray, sr: Int, target: Double = -16.0): FloatArray {
        val l = loudness(x, sr)
        val g = if (l.isFinite()) 10.0.pow((target - l).coerceIn(-12.0, 24.0) / 20) else 1.0
        return FloatArray(x.size) {
            val v = x[it] * g
            val a = kotlin.math.abs(v)
            (if (a <= 0.7) v else Math.signum(v) * (0.7 + 0.28 * kotlin.math.tanh((a - 0.7) / 0.28))).toFloat()
        }
    }

    /** Decode any audio the phone supports (ogg/opus, m4a/aac, mp3, wav...) to mono float PCM. */
    fun decode(ctx: Context, uri: Uri): Pair<FloatArray, Int> {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, uri, null)
        val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(fmt, null, null, 0)
        codec.start()
        var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var floatPcm = false
        val out = FloatList()
        val info = MediaCodec.BufferInfo()
        var inDone = false
        while (true) {
            if (!inDone) {
                val i = codec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                    else { codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 10_000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val f = codec.outputFormat
                sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                floatPcm = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            } else if (o >= 0) {
                val b = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                b.position(info.offset); b.limit(info.offset + info.size)
                if (floatPcm) {
                    val fb = b.asFloatBuffer()
                    while (fb.remaining() >= ch) { var s = 0f; repeat(ch) { s += fb.get() }; out.add(s / ch) }
                } else {
                    val sb = b.asShortBuffer()
                    while (sb.remaining() >= ch) { var s = 0f; repeat(ch) { s += sb.get() / 32768f }; out.add(s / ch) }
                }
                codec.releaseOutputBuffer(o, false)
                if (out.size > MAX_SECONDS * sr) break // the model only uses the first 15 s of speech
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
        codec.stop(); codec.release(); ex.release()
        return out.toArray() to sr
    }

    private fun i0(x: Double): Double { // modified Bessel function of the first kind, order 0
        var s = 1.0; var t = 1.0
        for (k in 1..30) { t *= (x / (2 * k)) * (x / (2 * k)); s += t }
        return s
    }

    /** Windowed-sinc (Kaiser beta 8.6, 32 taps each side), same as onnx_clone.resample; kernel tabulated for speed. */
    fun resample(x: FloatArray, srIn: Int, srOut: Int, half: Int = 32): FloatArray {
        if (srIn == srOut) return x
        val ratio = srOut.toDouble() / srIn
        val cutoff = 0.95 * min(1.0, ratio)
        val res = 2048 // table points per input sample
        val i0b = i0(8.6)
        val table = DoubleArray(half * res + 2) { j ->
            val d = j.toDouble() / res
            val sinc = if (d == 0.0) 1.0 else sin(PI * cutoff * d) / (PI * cutoff * d)
            cutoff * sinc * i0(8.6 * sqrt(max(0.0, 1 - (d / half) * (d / half)))) / i0b
        }
        fun w(d: Double): Double {
            val p = kotlin.math.abs(d) * res
            val j = p.toInt()
            if (j >= table.size - 1) return 0.0
            return table[j] + (table[j + 1] - table[j]) * (p - j)
        }
        val n = floor(x.size * ratio).toInt()
        return FloatArray(n) { o ->
            val t = o / ratio
            val base = floor(t).toInt()
            var acc = 0.0
            for (k in -half + 1..half) {
                val idx = base + k
                if (idx >= 0 && idx < x.size) acc += x[idx] * w(t - idx)
            }
            acc.toFloat()
        }
    }

    private fun biquad(x: DoubleArray, b: DoubleArray, a: DoubleArray) {
        var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        for (i in x.indices) {
            val v = x[i]
            val o = b[0] * v + b[1] * x1 + b[2] * x2 - a[1] * y1 - a[2] * y2
            x2 = x1; x1 = v; y2 = y1; y1 = o; x[i] = o
        }
    }

    /** Integrated loudness (LUFS), mono, BS.1770 gating — same as pyloudnorm.Meter. */
    fun loudness(x: FloatArray, sr: Int): Double {
        val y = DoubleArray(x.size) { x[it].toDouble() }
        run { // high shelf +4 dB @ 1500 Hz
            val A = 10.0.pow(4.0 / 40); val w0 = 2 * PI * 1500.0 / sr; val al = sin(w0) / (2 / sqrt(2.0)); val c = cos(w0)
            val a0 = (A + 1) - (A - 1) * c + 2 * sqrt(A) * al
            biquad(y, doubleArrayOf(A * ((A + 1) + (A - 1) * c + 2 * sqrt(A) * al) / a0, -2 * A * ((A - 1) + (A + 1) * c) / a0,
                A * ((A + 1) + (A - 1) * c - 2 * sqrt(A) * al) / a0),
                doubleArrayOf(1.0, 2 * ((A - 1) - (A + 1) * c) / a0, ((A + 1) - (A - 1) * c - 2 * sqrt(A) * al) / a0))
        }
        run { // high-pass 38 Hz
            val w0 = 2 * PI * 38.0 / sr; val al = sin(w0) / (2 * 0.5); val c = cos(w0); val a0 = 1 + al
            biquad(y, doubleArrayOf((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0), doubleArrayOf(1.0, -2 * c / a0, (1 - al) / a0))
        }
        val blk = (0.4 * sr).toInt(); val step = (0.1 * sr).toInt()
        if (y.size < blk) return Double.NEGATIVE_INFINITY
        val nb = Math.round((y.size - blk).toDouble() / step).toInt() + 1
        val z = DoubleArray(nb) { j ->
            val end = min(y.size, j * step + blk)
            var s = 0.0; for (i in j * step until end) s += y[i] * y[i]; s / (end - j * step)
        }
        val l = DoubleArray(nb) { -0.691 + 10 * log10(z[it]) }
        val abs = z.indices.filter { l[it] >= -70 }
        if (abs.isEmpty()) return Double.NEGATIVE_INFINITY
        val rel = -0.691 + 10 * log10(abs.sumOf { z[it] } / abs.size) - 10
        val g = z.indices.filter { l[it] >= -70 && l[it] > rel }
        return -0.691 + 10 * log10(g.sumOf { z[it] } / g.size)
    }

    /** librosa.effects.trim(top_db=20). */
    fun trim(x: FloatArray, topDb: Double = 20.0, frame: Int = 2048, hop: Int = 512): FloatArray {
        val p = FloatArray(x.size + frame).also { System.arraycopy(x, 0, it, frame / 2, x.size) }
        val n = 1 + (p.size - frame) / hop
        val ms = DoubleArray(n) { i -> var s = 0.0; for (k in i * hop until i * hop + frame) s += p[k].toDouble() * p[k]; s / frame }
        val ref = 10 * log10(max(ms.max(), 1e-10))
        val nz = ms.indices.filter { 10 * log10(max(ms[it], 1e-10)) - ref > -topDb }
        if (nz.isEmpty()) return FloatArray(0)
        return x.copyOfRange(nz.first() * hop, min(x.size, (nz.last() + 1) * hop))
    }

    /** VoiceEncoder windows (rate 1.3 -> 77-frame step, 160-frame windows, min coverage 0.8). */
    fun partials(mel: FloatArray, frames: Int, step: Int = 77, win: Int = 160, minCov: Double = 0.8): Pair<FloatArray, Int> {
        var nw = max(frames - win + step, 0) / step
        val rem = max(frames - win + step, 0) % step
        if (nw == 0 || (rem + (win - step)).toDouble() / win >= minCov) nw += 1
        val out = FloatArray(nw * win * 40)
        for (w in 0 until nw) for (f in 0 until win) {
            val src = w * step + f
            if (src < frames) System.arraycopy(mel, src * 40, out, (w * win + f) * 40, 40)
        }
        return out to nw
    }
}

class Cloner(private val open: (String, OrtSession.SessionOptions) -> OrtSession) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(4); setCPUArenaAllocator(false) }
    private val tok = s("s3tok.fp16.onnx")
    private val cam = s("campplus.fp16.onnx")
    private val veMel = s("ve_mel.onnx")
    private val ve = s("ve.onnx")
    private val mel24 = s("mel24.fp16.onnx")
    private val cond = s("t3_cond.fp16.onnx")
    private fun s(n: String) = open(n, opts)

    private fun wav(x: FloatArray) = OnnxTensor.createTensor(env, FloatBuffer.wrap(x), longArrayOf(1, x.size.toLong()))
    private fun floats(r: OrtSession.Result) = (r[0] as OnnxTensor).floatBuffer.let { b -> FloatArray(b.remaining()).also { b.get(it) } }
    private fun tokens(x: FloatArray): IntArray = tok.run(mapOf("wav" to wav(x))).use { r ->
        (r[0] as OnnxTensor).intBuffer.let { b -> IntArray(b.remaining()).also { b.get(it) } }
    }

    /** Returns the profile, written into [outDir] in the same raw format the speaking engine reads. */
    fun clone(audio: FloatArray, sr: Int, outDir: File) {
        require(audio.size.toDouble() / sr >= 5.0) { "Voice note is %.1f s; at least 5 s of speech is needed.".format(audio.size.toDouble() / sr) }
        var w24 = Dsp.squeeze(Dsp.trim(Dsp.resample(audio, sr, 24000), topDb = 40.0), 24000)
        require(w24.size >= 5 * 24000) { "Only %.1f s of speech found; at least 5 s is needed.".format(w24.size / 24000.0) }
        val lu = Dsp.loudness(w24, 24000)
        if (lu.isFinite()) { val g = 10.0.pow((-27 - lu) / 20).toFloat(); w24 = FloatArray(w24.size) { w24[it] * g } }
        val w16 = Dsp.resample(w24, 24000, 16000)
        val d24 = w24.copyOf(min(w24.size, 10 * 24000))
        val d16 = Dsp.resample(d24, 24000, 16000)
        val (feat, featT) = mel24.run(mapOf("wav" to wav(d24))).use { r -> floats(r) to (r[0] as OnnxTensor).info.shape[1].toInt() }
        val xvec = cam.run(mapOf("wav" to wav(d16))).use(::floats)
        val ptok = tokens(d16).let { it.copyOf(min(it.size, featT / 2)) }
        val ttok = tokens(w16.copyOf(min(w16.size, 15 * 16000))).let { it.copyOf(min(it.size, 375)) }
        val tw = Dsp.trim(w16)
        val (mel, mt) = veMel.run(mapOf("wav" to wav(tw))).use { r -> floats(r) to (r[0] as OnnxTensor).info.shape[0].toInt() }
        val (parts, nw) = Dsp.partials(mel, mt)
        val e = ve.run(mapOf("partials" to OnnxTensor.createTensor(env, FloatBuffer.wrap(parts), longArrayOf(nw.toLong(), 160, 40)))).use(::floats)
        val spk = FloatArray(256) { j -> (0 until nw).sumOf { e[it * 256 + j].toDouble() }.toFloat() / nw }
        val norm = sqrt(spk.sumOf { it.toDouble() * it }).toFloat()
        for (j in spk.indices) spk[j] /= norm
        val condEmb = cond.run(mapOf(
            "speaker_emb" to OnnxTensor.createTensor(env, FloatBuffer.wrap(spk), longArrayOf(1, 256)),
            "prompt_tokens" to OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ttok.size) { ttok[it].toLong() }), longArrayOf(1, ttok.size.toLong())),
        )).use(::floats)

        outDir.mkdirs()
        fun put(name: String, n: Int, fill: (ByteBuffer) -> Unit) =
            File(outDir, name).writeBytes(ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN).also(fill).array())
        put("cond_emb.f32", condEmb.size * 4) { b -> condEmb.forEach { b.putFloat(it) } }
        put("speaker_emb.f32", spk.size * 4) { b -> spk.forEach { b.putFloat(it) } } // for the Natural engine
        put("t3_tokens.i64", ttok.size * 8) { b -> ttok.forEach { b.putLong(it.toLong()) } }
        put("prompt_token.i64", ptok.size * 8) { b -> ptok.forEach { b.putLong(it.toLong()) } }
        put("prompt_feat.f32", feat.size * 4) { b -> feat.forEach { b.putFloat(it) } }
        put("xvector.f32", xvec.size * 4) { b -> xvec.forEach { b.putFloat(it) } }
        File(outDir, "shapes.txt").writeText("cond_emb 1 ${condEmb.size / 768} 768\nprompt_token 1 ${ptok.size}\n" +
            "prompt_feat 1 $featT 80\nxvector 1 ${xvec.size}\n")
    }

    override fun close() {
        listOf(tok, cam, veMel, ve, mel24, cond).forEach { it.close() }
        opts.close()
    }
}
