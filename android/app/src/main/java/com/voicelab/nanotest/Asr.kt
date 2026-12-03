package com.voicelab.nanotest

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import java.nio.LongBuffer

/** Listens back to generated speech (Whisper base.en) so lines with missing or wrong words can be redone. */
class Asr(open: (String, OrtSession.SessionOptions) -> OrtSession, private val vocab: List<String>, threads: Int) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(threads); setCPUArenaAllocator(false) }
    private val enc = open("asr_enc.fp16.onnx", opts)
    private val dec = open("asr_dec.fp16.onnx", opts)

    /** [x] is 24 kHz audio, at most 30 s. */
    fun transcribe(x: FloatArray): String {
        val w = Dsp.resample(x, 24000, 16000).copyOf(480000)
        OnnxTensor.createTensor(env, FloatBuffer.wrap(w), longArrayOf(1, 480000)).use { wav ->
            enc.run(mapOf("wav" to wav)).use { r ->
                val hidden = r[0] as OnnxTensor
                val ids = arrayListOf(SOT, NO_TIMESTAMPS)
                while (ids.size < 110) {
                    val next = OnnxTensor.createTensor(env, LongBuffer.wrap(ids.toLongArray()), longArrayOf(1, ids.size.toLong())).use { t ->
                        dec.run(mapOf("ids" to t, "hidden" to hidden)).use { o ->
                            val b = (o[0] as OnnxTensor).floatBuffer
                            var best = 0
                            for (i in 0..EOT) if ((i != EOT || ids.size > 2) && b.get(i) > b.get(best)) best = i
                            best
                        }
                    }
                    if (next == EOT) break
                    ids.add(next.toLong())
                }
                return ids.drop(2).joinToString("") { vocab[it.toInt()] }.replace('Ġ', ' ')
            }
        }
    }

    override fun close() { enc.close(); dec.close(); opts.close() }

    companion object {
        private const val SOT = 50257L
        private const val NO_TIMESTAMPS = 50362L
        private const val EOT = 50256
        private val UNITS = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ")
        private val TENS = "twenty thirty forty fifty sixty seventy eighty ninety".split(" ")
        private val SHORT = mapOf("i'm" to "i am", "don't" to "do not", "it's" to "it is", "we'll" to "we will", "can't" to "cannot", "i'll" to "i will",
            "you're" to "you are", "we're" to "we are", "that's" to "that is", "let's" to "let us", "i've" to "i have", "won't" to "will not",
            "doesn't" to "does not", "didn't" to "did not", "isn't" to "is not", "they're" to "they are", "okay" to "ok")

        /** Lower-case words without tags or punctuation; number words become digits so "seven" and "7" agree. */
        fun words(s: String): List<String> {
            val raw = s.lowercase().replace('’', '\'').replace(Regex("\\[[a-z ,'-]+]"), " ").replace(Regex("\\([a-z ]+\\)"), " ")
                .replace(Regex("(?<=\\d),(?=\\d)"), "").replace(Regex("[^a-z0-9' ]"), " ").split(" ").filter { it.isNotEmpty() }
                .flatMap { (SHORT[it] ?: it).split(" ") }.map { it.replace("'", "") }.filter { it.isNotEmpty() }
            val out = ArrayList<String>()
            for (w in raw) {
                val u = UNITS.indexOf(w)
                val t = TENS.indexOf(w)
                when {
                    t >= 0 -> out.add(((t + 2) * 10).toString())
                    u in 1..9 && out.isNotEmpty() && out.last() in TENS.indices.map { ((it + 2) * 10).toString() } ->
                        out[out.size - 1] = (out.last().toInt() + u).toString()
                    u >= 0 -> out.add(u.toString())
                    w == "to" || w == "too" -> out.add("2") // sound-alikes: the ear cannot tell them apart
                    w == "for" -> out.add("4")
                    else -> out.add(w)
                }
            }
            return out
        }

        /** Number of wrong, missing or extra words. Compared without spaces too, so "riverbank" = "river bank". */
        fun errors(want: String, got: String): Int {
            // a performed laugh or groan is heard as "haha" or "oh": not a mistake when the text asked for a sound
            val noise = Regex("(ha)+h?|he(he)+|oh|ooh|ah|aah|hm+|huh|ugh|sh+|ahem")
            fun clean(s: String) = words(s).let { w -> if (want.contains('[')) w.filterNot { noise.matches(it) } else w }
            val a = clean(want)
            val b = clean(got)
            if (a.joinToString("") == b.joinToString("")) return 0
            var row = IntArray(b.size + 1) { it }
            for (i in 1..a.size) {
                val next = IntArray(b.size + 1)
                next[0] = i
                for (j in 1..b.size) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                row = next
            }
            return row[b.size]
        }
    }
}
