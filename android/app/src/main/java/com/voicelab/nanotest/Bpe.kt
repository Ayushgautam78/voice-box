package com.voicelab.nanotest

import java.util.regex.Pattern

/**
 * GPT-2 byte-level BPE, as the Hugging Face tokenizer configured for Chatterbox Turbo/Nano:
 * added tokens (the [laugh]-style tags) are split out first, the rest goes through the GPT-2 regex,
 * bytes are mapped to printable characters, then merged by rank. Pure Kotlin so it is unit-tested on the JVM.
 */
class Bpe(vocabLines: List<String>, mergeLines: List<String>) {
    private val vocab = HashMap<String, Int>(vocabLines.size * 2)
    private val ranks = HashMap<String, Int>(mergeLines.size * 2) // key "left right"
    private val added: List<String>
    private val cache = HashMap<String, IntArray>()

    init {
        vocabLines.forEachIndexed { i, t -> vocab[t] = i }
        mergeLines.forEachIndexed { i, m -> ranks[m] = i }
        // Tags live above the 50257 base tokens (and <|endoftext|> at 50256); longest first for leftmost-longest matching.
        added = vocabLines.drop(50256).sortedByDescending { it.length }
    }

    companion object {
        /** Unicode-aware \s: the JVM needs UNICODE_CHARACTER_CLASS; Android's ICU regex is Unicode already and rejects the flag. */
        private fun unicode(p: String): Pattern =
            try { Pattern.compile(p, Pattern.UNICODE_CHARACTER_CLASS) } catch (e: IllegalArgumentException) { Pattern.compile(p) }

        private val PAT = unicode("'s|'t|'re|'ve|'m|'ll|'d| ?\\p{L}+| ?\\p{N}+| ?[^\\s\\p{L}\\p{N}]+|\\s+(?!\\S)|\\s+")
        private val SPACES = unicode("\\s+")

        private val BYTE_CHAR: CharArray = run {
            val bs = (('!'.code..'~'.code) + ('¡'.code..'¬'.code) + ('®'.code..'ÿ'.code)).toMutableList()
            val cs = bs.toMutableList()
            var n = 0
            for (b in 0 until 256) if (b !in bs) { bs.add(b); cs.add(256 + n); n++ }
            CharArray(256).also { out -> bs.forEachIndexed { i, b -> out[b] = cs[i].toChar() } }
        }

        private val PUNC = listOf("…" to ", ", ":" to ",", "—" to "-", "–" to "-", " ," to ",",
            "“" to "\"", "”" to "\"", "‘" to "'", "’" to "'")

        /** Same cleanup as chatterbox.tts_turbo.punc_norm. */
        fun puncNorm(input: String): String {
            if (input.isEmpty()) return "You need to add some text for me to talk."
            var t = input
            if (t[0].isLowerCase()) t = t[0].uppercase() + t.substring(1)
            t = SPACES.split(t.trim()).filter { it.isNotEmpty() }.joinToString(" ")
            for ((a, b) in PUNC) t = t.replace(a, b)
            t = t.trimEnd(' ')
            return if (listOf(".", "!", "?", "-", ",").any { t.endsWith(it) }) t else "$t."
        }
    }

    fun encode(text: String): IntArray {
        val out = ArrayList<Int>()
        var start = 0
        var i = 0
        while (i < text.length) {
            val tag = added.firstOrNull { text.startsWith(it, i) }
            if (tag == null) { i++; continue }
            if (i > start) encodePlain(text.substring(start, i), out)
            out.add(vocab.getValue(tag))
            i += tag.length
            start = i
        }
        if (start < text.length) encodePlain(text.substring(start), out)
        return out.toIntArray()
    }

    private fun encodePlain(text: String, out: MutableList<Int>) {
        val m = PAT.matcher(text)
        while (m.find()) {
            val word = m.group().toByteArray(Charsets.UTF_8).map { BYTE_CHAR[it.toInt() and 0xff] }.joinToString("")
            cache.getOrPut(word) { bpe(word) }.forEach { out.add(it) }
        }
    }

    private fun bpe(word: String): IntArray {
        var parts = word.map { it.toString() }.toMutableList()
        while (parts.size > 1) {
            var best = -1
            var bestRank = Int.MAX_VALUE
            for (k in 0 until parts.size - 1) {
                val r = ranks["${parts[k]} ${parts[k + 1]}"] ?: continue
                if (r < bestRank) { bestRank = r; best = k }
            }
            if (best < 0) break
            val a = parts[best]
            val b = parts[best + 1]
            val merged = ArrayList<String>(parts.size)
            var k = 0
            while (k < parts.size) {
                if (k < parts.size - 1 && parts[k] == a && parts[k + 1] == b) { merged.add(a + b); k += 2 }
                else { merged.add(parts[k]); k++ }
            }
            parts = merged
        }
        return IntArray(parts.size) { vocab.getValue(parts[it]) }
    }
}
