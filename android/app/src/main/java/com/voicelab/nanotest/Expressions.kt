package com.voicelab.nanotest

import android.content.Context
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh

/** speed 1 = as spoken, semis = pitch in semitones, spread = width of the intonation, gain in dB, breath 0..1, shake in semitones. */
data class Style(val speed: Double = 1.0, val semis: Double = 0.0, val spread: Double = 1.0, val gain: Double = 0.0, val breath: Double = 0.0, val shake: Double = 0.0, val tag: String = "") {
    fun times(k: Double) = Style(speed.pow(k), semis * k, if (spread > 0) spread.pow(k) else 0.0, gain * k, if (breath < 1) min(1.0, breath * k) else 1.0, shake * k, tag)
    fun plus(o: Style) = Style((speed * o.speed).coerceIn(0.5, 1.6), (semis + o.semis).coerceIn(-5.0, 6.0), min(2.6, spread * o.spread), (gain + o.gain).coerceIn(-8.0, 8.0), max(breath, o.breath), max(shake, o.shake), tag.ifEmpty { o.tag })

    fun apply(x: FloatArray): FloatArray {
        val y = if (semis == 0.0 && spread == 1.0 && shake == 0.0) Sound.stretch(x, speed, Nano.SR) else Shape.shape(x, speed, semis, spread, shake)
        val g = 10.0.pow(gain / 20).toFloat()
        if (breath <= 0) return FloatArray(y.size) { y[it] * g }
        val w = Shape.whisper(y)
        val a = if (breath >= 1) 0f else (1 - 0.6 * breath).toFloat()
        val b = if (breath >= 1) 1f else (0.8 * breath).toFloat()
        return FloatArray(y.size) { (y[it] * a + w[it] * b) * g }
    }
}

/** A tag is one of these. [value] is seconds for a pause and dB beside the speech for a sound. */
class Tag(val kind: String, val name: String, val group: String, val value: Double, val style: Style)

sealed class Seg {
    data class Say(val text: String, val style: Style) : Seg()
    data class Pause(val seconds: Double) : Seg()
    data class Noise(val name: String, val db: Double) : Seg()
}

/** Tags in square brackets: pauses, human sounds, sound effects, and how the words after a tag are delivered. */
object Expressions {
    val TAG = Regex("\\[([A-Za-z][A-Za-z ,'’-]*)]")
    private val PLAIN = setOf("normal", "normally", "neutral", "plain")
    private val MUCH = listOf("very" to 1.5, "extremely" to 1.7, "strongly" to 1.5, "really" to 1.4, "slightly" to 0.55, "a little" to 0.55, "a bit" to 0.55)
    private val names = HashMap<String, Tag>()
    /** Group name -> tags, in the order they are shown. */
    val groups = LinkedHashMap<String, ArrayList<Tag>>()

    fun load(ctx: Context) { if (groups.isEmpty()) read(Assets.lines(ctx, "expressions.tsv")) }

    @Synchronized fun read(lines: List<String>) {
        if (groups.isNotEmpty()) return
        for (l in lines) {
            val c = l.split("\t")
            if (c.size < 6) continue
            val style = if (c[0] == "style") c[3].split(" ").map { it.toDouble() }.let { v -> Style(v[0], v[1], v[2], v[3], v[4], v[5], c[5]) } else Style()
            val t = Tag(c[0], c[1], c[2], if (c[0] == "style") 0.0 else c[3].toDouble(), style)
            for (n in listOf(c[1]) + c[4].split(",")) if (n.isNotEmpty()) names[n] = t
            groups.getOrPut(c[2]) { ArrayList() }.add(t)
        }
    }

    fun known(): List<String> = (names.keys + PLAIN).toList()

    fun label(t: String) = t.trim('[', ']').replaceFirstChar { it.uppercase() }

    /** What a tag means; several styles may be joined with commas. Null when it is not known. */
    fun find(tag: String): List<Tag>? {
        val t = tag.lowercase().replace('’', '\'').trim('[', ']', ' ').split(Regex("\\s+")).joinToString(" ")
        if (t in PLAIN) return listOf(Tag("style", "normal", "", 0.0, Style()))
        names[t]?.let { return listOf(it) }
        for ((w, k) in MUCH) if (t.startsWith("$w ")) return find(t.substring(w.length + 1))?.map { if (it.kind == "style") Tag(it.kind, it.name, it.group, it.value, it.style.times(k)) else it }
        if (',' in t) return t.split(",").flatMap { find(it) ?: emptyList() }.ifEmpty { null }
        return null
    }

    /** The text in order, and the tags that mean nothing here. A style lasts until the next style, [normal], or a new line. */
    fun segments(text: String, base: Style = Style()): Pair<List<Seg>, List<String>> {
        val out = ArrayList<Seg>()
        val unknown = ArrayList<String>()
        for (line in text.split("\n")) {
            var style = base
            var at = 0
            val para = TAG.replace(line) { if (find(it.groupValues[1]) == null) { unknown.add(it.value); " " } else it.value }
            for (m in TAG.findAll(para).toList() + null) {
                var words = para.substring(at, m?.range?.first ?: para.length).trim()
                if (words.any { it.isLetterOrDigit() }) {
                    (out.lastOrNull() as? Seg.Say)?.let { if (it.style == style) { out.removeAt(out.size - 1); words = it.text + "\n" + words } }
                    out.add(Seg.Say(words, style))
                }
                if (m == null) break
                at = m.range.last + 1
                val got = find(m.groupValues[1])!!
                got.filter { it.kind == "style" }.map { it.style }.reduceOrNull { a, b -> a.plus(b) }?.let { style = it }
                for (g in got) if (g.kind == "pause") out.add(Seg.Pause(g.value)) else if (g.kind == "sound") out.add(Seg.Noise(g.name, g.value))
            }
        }
        return out to unknown
    }

    /** RMS of the parts that are actually sounding. */
    fun level(x: FloatArray): Double {
        val p = DoubleArray(x.size / 480) { i -> var s = 0.0; for (k in i * 480 until i * 480 + 480) s += x[k] * x[k]; s / 480 }
        val top = p.maxOrNull() ?: return 1e-4
        if (top <= 0) return 1e-4
        return sqrt(p.filter { it > top * 0.01 }.average())
    }

    /** Without the silence at both ends. */
    fun trim(x: FloatArray): FloatArray {
        val e = DoubleArray(x.size / 240) { i -> var s = 0.0; for (k in i * 240 until i * 240 + 240) s += x[k] * x[k]; s }
        val top = e.maxOrNull() ?: return x
        val a = e.indexOfFirst { it > top * 1e-4 }
        if (a < 0) return x
        return x.copyOfRange(max(0, a * 240 - 480), min(x.size, (e.indexOfLast { it > top * 1e-4 } + 1) * 240 + 480))
    }

    /** A sound at its loudness beside the speech, without letting a bang pass the peak of a voice; both ends faded. */
    fun fit(x: FloatArray, speech: Double, db: Double): FloatArray {
        val g = speech * 10.0.pow(db / 20) / level(x)
        val top = speech * 8
        val n = min(x.size / 4, Nano.SR / 50)
        return FloatArray(x.size) {
            val y = x[it] * g
            val v = if (abs(y) <= top) y else sign(y) * top * (1 + 0.2 * tanh((abs(y) - top) / top))
            val edge = min(it, x.size - 1 - it)
            (if (edge < n) v * edge / n else v).toFloat()
        }
    }
}

/** Speech before noise removal, and the stretches (laughs, whispers, effects) that noise removal must leave alone. */
class Raw(val pcm: FloatArray, val keep: List<IntRange> = emptyList())
