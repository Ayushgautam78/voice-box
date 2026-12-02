package com.voicelab.nanotest

import org.junit.Assert.assertEquals
import org.junit.Test

/** Kotlin tokenizer must give exactly the ids of the Hugging Face tokenizer (cases made by export_bpe.py). */
class BpeTest {
    private fun res(n: String) = javaClass.classLoader!!.getResource(n)!!.readText(Charsets.UTF_8)

    @Test
    fun matchesHuggingFace() {
        val bpe = Bpe(res("bpe_vocab.txt").split("\n").dropLast(1), res("bpe_merges.txt").split("\n").dropLast(1))
        for (line in res("bpe_cases.tsv").split("\n").filter { it.isNotEmpty() }) {
            val (hex, ids) = line.split("\t").let { it[0] to it.getOrElse(1) { "" } }
            val text = String(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), Charsets.UTF_8)
            val got = bpe.encode(Bpe.puncNorm(text)).joinToString(" ")
            assertEquals("for: $text", ids, got)
        }
    }
}
