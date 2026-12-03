package com.voicelab.nanotest

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** One piece of work. [percent] never goes backwards. */
class Job(val id: String = "", val tell: (Job) -> Unit = {}) {
    @Volatile var percent = 0
        private set
    @Volatile var stage = "Waiting in line"
        private set
    @Volatile var cancelled = false
    @Volatile var unsure = 0
    /** Tags in the text that mean nothing here. */
    @Volatile var ignored = emptyList<String>()

    fun at(p: Float, s: String) {
        if (cancelled) throw InterruptedException("Cancelled")
        percent = maxOf(percent, p.toInt().coerceIn(0, 99)); stage = s; tell(this)
    }
}

/** One engine for the whole app: the screen and every API caller take turns through [lock]. */
object Engine {
    private val lock = ReentrantLock(true)
    private var nano: Nano? = null
    private var bpe: Bpe? = null
    private var asr: Asr? = null
    private var hindi: Hindi? = null
    private var denoiser: Denoiser? = null
    private val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
    private val conds = LinkedHashMap<String, Nano.Profile>()

    private fun open(ctx: Context): (String, OrtSession.SessionOptions) -> OrtSession = { name, o ->
        val f = Packs.file(ctx, name)
        check(f.exists()) { "A voice package is missing. Install it from Settings, Packages." }
        OrtEnvironment.getEnvironment().createSession(f.path, o)
    }

    private fun freeNano() { nano?.close(); nano = null }
    private fun freeAsr() { asr?.close(); asr = null }
    private fun freeHindi() { hindi?.close(); hindi = null }
    fun free() = lock.withLock { freeNano(); freeAsr(); freeHindi(); denoiser?.close(); denoiser = null; conds.clear() }
    fun forget(id: String) = lock.withLock { conds.remove(id); conds.remove("$id+") }

    private fun lowMemory(ctx: Context): Boolean {
        val mi = ActivityManager.MemoryInfo()
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        return mi.totalMem < 7_000_000_000L // below an "8 GB" phone: never hold two halves of the engine at once
    }

    private val TAG = Expressions.TAG
    private val DEVANAGARI = Regex("[\\u0900-\\u097F]")
    private val OTHER_INDIC = Regex("[\\u0980-\\u0DFF]")

    /** Split at sentence ends (a sentence is never cut unless it alone is over 220 characters, then at a comma or space).
     *  Short pieces keep every word and one steady accent; very short ones are merged because the model rushes them. */
    fun chunks(text: String, max: Int = 160): List<String> {
        val pieces = text.trim().split(Regex("(?<=[.!?।])\\s+|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }.flatMap { s ->
            val out = ArrayList<String>()
            var rest = s
            while (rest.length > 220) {
                val cut = rest.lastIndexOf(", ", 180).takeIf { it > 60 }?.plus(1) ?: rest.lastIndexOf(' ', 180).takeIf { it > 0 } ?: 180
                out.add(rest.substring(0, cut).trim()); rest = rest.substring(cut).trim()
            }
            out + rest
        }
        val out = ArrayList<String>()
        for (p in pieces) {
            val last = out.lastOrNull()
            if (last != null && last.length + 1 + p.length <= max) out[out.size - 1] = "$last $p" else out.add(p)
        }
        return out
    }

    /** Why this voice cannot read this text, or null when it can. */
    fun problem(v: Voice, text: String): String? = when {
        text.isBlank() -> "Type something first."
        OTHER_INDIC.containsMatchIn(text) -> "Only English and Hindi can be spoken for now."
        v.hindi && !DEVANAGARI.containsMatchIn(text) -> "${v.name} reads Hindi script. Write in हिन्दी, or choose an English voice."
        v.hindi && Regex("[A-Za-z]").containsMatchIn(text.replace(TAG, "")) -> "${v.name} reads Hindi script only. Write English words in Hindi letters too."
        !v.hindi && DEVANAGARI.containsMatchIn(text) -> "${v.name} reads English. For हिन्दी, choose a Hindi voice."
        !v.hindi && Asr.words(text.replace(TAG, " ")).isEmpty() -> "There are no words to say."
        else -> null
    }

    /** Packages this voice needs. */
    fun needs(v: Voice, natural: Boolean) = if (v.hindi) listOf("hindi") else if (natural) listOf("core", "natural") else listOf("core")

    /** Seconds after a group of sentences: people stop longer after a long thought or a question. */
    fun pause(line: String, calm: Int): Double = when (line.trimEnd().lastOrNull()) { '?' -> 0.55; '!' -> 0.4; else -> if (line.length > 90) 0.67 else 0.42 } * (0.8 + 0.7 * calm / 100)

    /** The untouched speech; run [finish] on it for noise removal and tone. [expression] is a tag without brackets, or empty. */
    fun speak(ctx: Context, store: Store, v: Voice, text: String, expression: String, natural: Boolean, calm: Int, job: Job): Raw = lock.withLock {
        problem(v, text)?.let { throw IllegalArgumentException(it) }
        Expressions.load(ctx)
        job.at(1f, "Getting ready")
        val talk = natural && store.canTalk(v)
        val whole = if (expression.isBlank()) emptyList() else Expressions.find(expression) ?: emptyList()
        val base = whole.filter { it.kind == "style" }.map { it.style }.reduceOrNull { x, y -> x.plus(y) } ?: Style()
        val (segs, unknown) = Expressions.segments(whole.filter { it.kind != "style" }.joinToString("") { "[${it.name}] " } + text, base)
        job.ignored = unknown
        val parts = ArrayList<String>()
        val where = ArrayList<Int>() // the segment every part belongs to
        segs.forEachIndexed { i, s ->
            if (s is Seg.Say) for (c in chunks(s.text, if (talk) 220 else 160)) { parts.add(if (s.style.tag.isEmpty() || v.hindi) c else "[${s.style.tag}] $c"); where.add(i) }
        }
        val wavs = if (v.hindi) speakHindi(ctx, v, parts, job) else speakEnglish(ctx, store, v, parts, talk, job)
        val loud = Expressions.level(FloatArray(wavs.sumOf { it.size }).also { a -> var k = 0; for (w in wavs) { w.copyInto(a, k); k += w.size } })
        val periods = Shape.pitch(wavs[0]).filter { it > 0 }.sorted()
        val hz = if (periods.isEmpty()) 0.0 else Nano.SR / periods[periods.size / 2]
        val track = ArrayList<FloatArray>()
        val keep = ArrayList<IntRange>()
        var at = 0
        fun add(x: FloatArray, safe: Boolean = false) { if (safe) keep.add(at until at + x.size); track.add(x); at += x.size }
        fun hush(seconds: Double) = add(FloatArray((Nano.SR * seconds).toInt()))
        var last: Seg? = null
        for ((i, s) in segs.withIndex()) {
            when (s) {
                is Seg.Pause -> hush(s.seconds)
                is Seg.Noise -> {
                    job.at(88f, "Adding sounds")
                    if (last != null && last !is Seg.Pause) hush(0.12)
                    add(Expressions.fit(Expressions.trim(sound(ctx, store, v, s.name, hz)), loud, s.db), true)
                }
                is Seg.Say -> {
                    if (last != null && last !is Seg.Pause) hush(0.15)
                    val style = if (talk) s.style.plus(Style(speed = 1 - 0.12 * calm / 100)) else s.style
                    val mine = where.indices.filter { where[it] == i }
                    for (k in mine) {
                        add(style.apply(wavs[k]), style.breath >= 0.3)
                        if (k != mine.last()) hush((if (talk) pause(parts[k], calm) else store.pauseMs / 1000.0) / minOf(1.0, style.speed))
                    }
                }
            }
            last = s
        }
        Raw(FloatArray(at).also { a -> var k = 0; for (w in track) { w.copyInto(a, k); k += w.size } }, keep)
    }

    /** A human sound in the voice itself where it survives the change of voice, else the recording. */
    private fun sound(ctx: Context, store: Store, v: Voice, name: String, hz: Double): FloatArray {
        val n = nano
        val how = Assets.lines(ctx, "sounds/tokens.tsv").map { it.split("\t") }.filter { it.size == 3 }
        if (n != null && !v.hindi) how.firstOrNull { it[0] == name && it[1].isNotEmpty() }?.let { l ->
            val (speed, semis) = l[2].split(" ").map { it.toDouble() }
            return Shape.shape(n.render(l[1].split(" ").map { it.toInt() }.toIntArray(), profile(ctx, store, v, n), 3L), speed, semis, 1.0)
        }
        // a woman's recording for a woman's voice
        val file = if (hz > 165 && "${name}_f.wav" in ctx.assets.list("sounds").orEmpty()) "${name}_f" else name
        val b = ByteBuffer.wrap(Assets.bytes(ctx, "sounds/$file.wav")).order(ByteOrder.LITTLE_ENDIAN)
        b.position(44)
        val x = FloatArray(b.remaining() / 2) { b.short / 32768f }
        val f0 = how.firstOrNull { it[0] == file && it[1].isEmpty() }?.get(2)?.toDouble() ?: 0.0
        // a recording with a pitch moves to this voice's pitch
        return if (f0 > 0 && hz > 0) Shape.shape(x, 1.0, (12 * kotlin.math.log2(hz / f0) + 4).coerceIn(-7.0, 7.0), 1.0) else x
    }

    private fun speakHindi(ctx: Context, v: Voice, parts: List<String>, job: Job): List<FloatArray> {
        if (lowMemory(ctx)) { freeNano(); freeAsr() }
        val h = hindi ?: Hindi(open(ctx), { Packs.file(ctx, it).readBytes() }, threads).also { hindi = it }
        val style = ByteBuffer.wrap(Packs.file(ctx, "${v.id}.bin").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().let { b -> FloatArray(b.remaining()).also { b.get(it) } }
        return parts.mapIndexed { i, p -> job.at(5 + 80f * i / parts.size, "Speaking"); h.speak(p, style) }
    }

    private fun profile(ctx: Context, store: Store, v: Voice, n: Nano): Nano.Profile {
        val key = if (n.natural) v.id + "+" else v.id
        conds[key]?.let { return it }
        val p = if (!v.builtIn) n.loadProfile { File(store.dir(v.id), it).readBytes() }.let { o ->
            if (!n.natural) return@let o
            fun buf(f: String) = ByteBuffer.wrap(File(store.dir(v.id), f).readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            val spk = buf("speaker_emb.f32").asFloatBuffer().let { b -> FloatArray(b.remaining()).also { b.get(it) } }
            val t3 = buf("t3_tokens.i64").asLongBuffer().let { b -> LongArray(b.remaining()).also { b.get(it) } }
            Nano.Profile(condition(ctx, spk, t3, true), o.promptToken, o.promptFeat, o.promptFeatLen, o.xvector)
        } else {
            val b = ByteBuffer.wrap(store.asset(v)).order(ByteOrder.LITTLE_ENDIAN)
            check(b.int == 0x31564256) { "Damaged voice file" } // "VBV1"
            val nT = b.int
            val nP = b.int
            val nF = b.int
            val spk = FloatArray(256) { b.float }
            val xv = FloatArray(192) { b.float }
            val t3 = LongArray(nT) { b.short.toLong() }
            val prompt = LongArray(nP) { b.short.toLong() }
            val feat = FloatArray(nF * 80) { half(b.short.toInt()) }
            Nano.Profile(condition(ctx, spk, t3, n.natural), prompt, feat, nF, xv)
        }
        if (conds.size >= 4) conds.remove(conds.keys.first())
        conds[key] = p
        return p
    }

    private fun condition(ctx: Context, spk: FloatArray, t3: LongArray, natural: Boolean): FloatArray {
        val env = OrtEnvironment.getEnvironment()
        OrtSession.SessionOptions().use { o -> open(ctx)(if (natural) "nat_cond.fp16.onnx" else "t3_cond.fp16.onnx", o).use { s ->
            OnnxTensor.createTensor(env, FloatBuffer.wrap(spk), longArrayOf(1, 256)).use { a ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(t3), longArrayOf(1, t3.size.toLong())).use { p ->
                    s.run(mapOf("speaker_emb" to a, "prompt_tokens" to p)).use { r -> return (r[0] as OnnxTensor).floatBuffer.let { f -> FloatArray(f.remaining()).also { f.get(it) } } }
                }
            }
        } }
    }

    /** IEEE half -> float. */
    fun half(h: Int): Float {
        val s = if (h and 0x8000 != 0) -1f else 1f
        val e = (h shr 10) and 0x1f
        val m = h and 0x3ff
        return when (e) {
            0 -> s * m * 5.9604645E-8f
            31 -> if (m == 0) s * Float.POSITIVE_INFINITY else Float.NaN
            else -> s * Math.scalb(1f + m / 1024f, e - 15)
        }
    }

    private fun speakEnglish(ctx: Context, store: Store, v: Voice, parts: List<String>, natural: Boolean, job: Job): List<FloatArray> {
        val low = lowMemory(ctx)
        if (low) freeHindi()
        if (nano?.natural == !natural) freeNano() // one speaking engine in memory at a time
        val n = nano ?: Nano(open(ctx), threads, Assets.lines(ctx, "silent_tokens.txt")[0].split(" ").map { it.toInt() }.toSet(), natural).also { nano = it }
        val b = bpe ?: Bpe(Assets.lines(ctx, "bpe_vocab.txt"), Assets.lines(ctx, "bpe_merges.txt")).also { bpe = it }
        val prof = profile(ctx, store, v, n)
        val temp = if (natural) 0.9 else if (store.mode == 0) 0.75 else 0.85 // below ~0.7 the model can stall in a pause and drop words (measured)
        val best = arrayOfNulls<FloatArray>(parts.size)
        val errs = IntArray(parts.size) { Int.MAX_VALUE }
        val check = store.check && Packs.has(ctx, "check")
        for (round in 0 until if (check) 3 else 1) {
            val todo = parts.indices.filter { errs[it] > 0 }
            if (todo.isEmpty()) break
            // the first pass fills 3-78%; re-takes share 78-90%
            val from = if (round == 0) 3f else 72f + 6 * round
            val span = if (round == 0) 75f else 6f
            fun at(start: Float, width: Float, k: Int, inner: Float, s: String) =
                job.at(from + span * (start + width * (k + inner) / todo.size), (if (round > 0) "Fixing: " else "") + s)
            if (low) { n.freeVoc(); freeAsr() }
            val toks = todo.mapIndexed { k, i ->
                val ids = b.encode(Bpe.puncNorm(parts[i])).map { it.toLong() }.toLongArray()
                n.tokens(ids, prof, 7L + i + 100L * round, temp, 0.95, if (check) 1 else 3) { made ->
                    at(0f, 0.6f, k, (made / (9f * ids.size)).coerceAtMost(0.97f), "Reading your words")
                    false
                }
            }
            if (low) n.freeLm()
            val takes = todo.mapIndexed { k, i -> at(0.6f, 0.25f, k, 0f, "Shaping the voice"); n.render(toks[k], prof, 7L + i) }
            if (!check) { todo.forEachIndexed { k, i -> best[i] = takes[k] }; break }
            if (low) n.freeVoc()
            val ear = asr ?: Asr(open(ctx), Assets.lines(ctx, "bpe_vocab.txt"), threads).also { asr = it }
            todo.forEachIndexed { k, i ->
                at(0.85f, 0.15f, k, 0f, "Listening for mistakes")
                val e = Asr.errors(parts[i], ear.transcribe(takes[k]))
                if (e < errs[i]) { errs[i] = e; best[i] = takes[k] }
            }
        }
        if (low) freeAsr()
        job.unsure = errs.count { it in 1 until Int.MAX_VALUE }
        return best.map { it!! }
    }

    /** Noise removal and tone. Cheap enough to re-run when a slider moves. */
    fun finish(ctx: Context, raw: Raw, t: Tone, job: Job): FloatArray = lock.withLock {
        val d = if (t.noise > 0 && Packs.file(ctx, "denoise.onnx").exists()) denoiser ?: Denoiser(open(ctx), threads).also { denoiser = it } else null
        Sound.finish(raw, Nano.SR, t, d) { job.at(90 + 9 * it, "Removing noise") }
    }

    fun clone(ctx: Context, store: Store, uri: Uri, id: String, job: Job) = lock.withLock {
        job.at(5f, "Reading the sample")
        freeNano(); freeAsr(); freeHindi() // never hold the speaking and cloning engines at once
        val (audio, sr) = Dsp.decode(ctx, uri)
        val x24 = Dsp.resample(audio, sr, 24000).let { it.copyOf(minOf(it.size, 45 * 24000)) }
        val d = denoiser ?: Denoiser(open(ctx), threads).also { denoiser = it }
        val clean = d.clean(x24, 1f) { job.at(10 + 40 * it, "Cleaning the sample") }
        val tmp = File(ctx.cacheDir, "clone_tmp").apply { deleteRecursively() }
        job.at(52f, "Opening the cloning engine")
        Cloner(open(ctx)).use { job.at(65f, "Learning the voice"); it.clone(clean, 24000, tmp) }
        job.at(95f, "Saving")
        store.dir(id).parentFile!!.mkdirs()
        check(tmp.renameTo(store.dir(id))) { "Could not save the voice." } // a failed clone never leaves a broken voice
    }

    fun wav(x: FloatArray): ByteArray {
        val b = ByteBuffer.allocate(44 + x.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + x.size * 2).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(Nano.SR).putInt(Nano.SR * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(x.size * 2)
        for (v in x) b.putShort((v.coerceIn(-1f, 1f) * 32767).toInt().toShort())
        return b.array()
    }
}
