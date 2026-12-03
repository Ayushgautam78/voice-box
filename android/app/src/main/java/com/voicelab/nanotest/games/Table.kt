package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.hypot

/** A position in a two player board game. Side 1 is the player, -1 the computer. A move is the list of places to tap. */
abstract class Pos(@JvmField val side: Int) {
    abstract fun moves(): List<IntArray>
    abstract fun play(m: IntArray): Pos
    /** From the player's side. */
    abstract fun value(): Int
    /** 1, -1, 0 for a draw, null while the game goes on. */
    abstract fun winner(): Int?
}

class Planner(private val rnd: java.util.Random, private val room: Int = 6000) {
    private var n = 0
    private fun search(p: Pos, d: Int, a0: Int, b0: Int): Int {
        n++; p.winner()?.let { return it * (100000 + d) }
        if (d <= 0 || n > room) return p.value()
        val ms = p.moves().ifEmpty { listOf(IntArray(0)) }; var a = a0; var b = b0
        if (p.side > 0) { var t = -999999; for (m in ms) { t = maxOf(t, search(p.play(m), d - 1, a, b)); a = maxOf(a, t); if (a >= b) break }; return t }
        var t = 999999; for (m in ms) { t = minOf(t, search(p.play(m), d - 1, a, b)); b = minOf(b, t); if (a >= b) break }; return t
    }
    fun pick(p: Pos, depth: Int, slip: Float): IntArray {
        n = 0; val ms = p.moves(); if (ms.isEmpty()) return IntArray(0)
        if (rnd.nextFloat() < slip) return ms[rnd.nextInt(ms.size)]
        return ms.shuffled(rnd).map { it to search(p.play(it), depth - 1, -999999, 999999) }.let { l -> (if (p.side > 0) l.maxByOrNull { it.second } else l.minByOrNull { it.second })!!.first }
    }
}

/** A board game against the computer: six levels, the next one after each win. */
abstract class BoardGame(bg: Int, hint: String, private val depths: IntArray, private val room: Int = 6000) : Game(bg, hint) {
    protected lateinit var pos: Pos
    protected var level = 1
    protected var pre = IntArray(0)
    protected var last = IntArray(0)
    private var wait = 0f
    private var end = 0f
    private var result = 0
    protected abstract fun fresh(): Pos
    protected abstract fun at(x: Float, y: Float): Int
    protected abstract fun board(p: Pen)
    protected open fun status() = if (pos.side > 0) "Your move" else "Computer"
    override fun startAt(n: Int) { level = n.coerceIn(1, 6) }
    protected fun begin() { pos = fresh(); pre = IntArray(0); last = pre; wait = 0.6f; end = 0f }
    private fun starts(m: IntArray, q: IntArray) = m.size >= q.size && q.indices.all { m[it] == q[it] }
    /** Places that can be tapped next. */
    protected fun next(): List<Int> = if (pos.side < 0 || end > 0) emptyList() else pos.moves().filter { starts(it, pre) && it.size > pre.size }.map { it[pre.size] }.distinct()
    private fun make(m: IntArray) { pos = pos.play(m); last = m; pre = IntArray(0); bump = true; wait = 0.55f; pos.winner()?.let { result = it; end = 2.2f; if (it > 0) add(100 * level, 50f, 70f, YELLOW) } }
    override fun tap(x: Float, y: Float) {
        if (pos.side < 0 || end > 0) return
        val i = at(x, y); if (i < 0) { pre = IntArray(0); return }
        val ms = pos.moves(); val q = pre + i; val m = ms.filter { starts(it, q) }
        if (m.any { it.size == q.size }) make(m.first { it.size == q.size }) else if (m.isNotEmpty()) pre = q else pre = if (ms.any { it.size > 1 && it[0] == i }) intArrayOf(i) else IntArray(0)
    }
    override fun step(dt: Float) {
        if (end > 0) { end -= dt; if (end <= 0) { if (result > 0) { level = minOf(6, level + 1); reached = level; begin() } else if (result == 0) { score += 50; begin() } else { over = true; verdict = "The computer wins" } }; return }
        if (pos.side > 0) { if (pos.moves().isEmpty()) make(IntArray(0)); return }
        wait -= dt; if (wait > 0) return
        make(Planner(rnd, room).pick(pos, depths[level - 1], floatArrayOf(0.3f, 0.15f, 0.06f, 0f, 0f, 0f)[level - 1]))
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg)
        p.text("Level $level of 6", 4f, 9f, 5f, WHITE, -1); p.text(if (end > 0) (if (result > 0) "You win" else if (result < 0) "Computer wins" else "A draw") else status(), 96f, 9f, 5f, if (end > 0) YELLOW else WHITE, 1)
        board(p)
    }
    protected fun dot(p: Pen, x: Float, y: Float, r: Float, side: Int, king: Boolean = false) {
        p.circle(x + 0.3f, y + 0.6f, r, 0x55000000); p.circle(x, y, r, if (side > 0) 0xFFF7F0E1.toInt() else 0xFF2A2630.toInt()); p.ring(x, y, r * 0.7f, if (side > 0) 0xFFD4C4A4.toInt() else 0xFF55505E.toInt(), r * 0.12f)
        if (king) p.poly(YELLOW, x - r * 0.5f, y + r * 0.35f, x - r * 0.55f, y - r * 0.35f, x - r * 0.2f, y, x, y - r * 0.5f, x + r * 0.2f, y, x + r * 0.55f, y - r * 0.35f, x + r * 0.5f, y + r * 0.35f)
    }
}

class Checkers : BoardGame(0xFF24333B.toInt(), "Jump over pieces to take them. You must jump when you can. Reach the far side for a king", intArrayOf(2, 3, 4, 5, 6, 7)) {
    private class P(val b: IntArray, side: Int, val quiet: Int = 0) : Pos(side) {
        private val ms: List<IntArray> by lazy { make() }
        private fun dirs(v: Int) = if (abs(v) == 2) listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1) else if (v > 0) listOf(-1 to -1, -1 to 1) else listOf(1 to -1, 1 to 1)
        private fun jumps(o: IntArray, s: Int, path: List<Int>, out: ArrayList<IntArray>) {
            var any = false
            for ((dr, dc) in dirs(o[s])) { val r = s / 8 + 2 * dr; val c = s % 8 + 2 * dc; if (r !in 0..7 || c !in 0..7) continue; val m = (s / 8 + dr) * 8 + s % 8 + dc; val t = r * 8 + c; if (o[m] * side < 0 && o[t] == 0) { any = true; val q = o.copyOf(); q[t] = q[s]; q[s] = 0; q[m] = 0; jumps(q, t, path + t, out) } }
            if (!any && path.size > 1) out.add(path.toIntArray())
        }
        private fun make(): List<IntArray> {
            val j = ArrayList<IntArray>(); for (s in 0..63) if (b[s] * side > 0) jumps(b, s, listOf(s), j); if (j.isNotEmpty()) return j
            for (s in 0..63) if (b[s] * side > 0) for ((dr, dc) in dirs(b[s])) { val r = s / 8 + dr; val c = s % 8 + dc; if (r in 0..7 && c in 0..7 && b[r * 8 + c] == 0) j.add(intArrayOf(s, r * 8 + c)) }
            return j
        }
        override fun moves() = ms
        override fun play(m: IntArray): Pos { val o = b.copyOf(); var take = false; for (i in 1 until m.size) { if (abs(m[i] / 8 - m[i - 1] / 8) == 2) { o[(m[i] / 8 + m[i - 1] / 8) / 2 * 8 + (m[i] % 8 + m[i - 1] % 8) / 2] = 0; take = true }; o[m[i]] = o[m[i - 1]]; o[m[i - 1]] = 0 }; val man = m.isNotEmpty() && abs(o[m.last()]) == 1; if (m.isNotEmpty()) { val t = m.last(); if (o[t] == 1 && t < 8) o[t] = 2; if (o[t] == -1 && t > 55) o[t] = -2 }; return P(o, -side, if (take || man) 0 else quiet + 1) }
        override fun value(): Int { var s = 0; for (i in 0..63) { val v = b[i]; if (v != 0) s += when (v) { 1 -> 100 + (7 - i / 8) * 3; -1 -> -100 - i / 8 * 3; 2 -> 165; else -> -165 } + (if (i % 8 in 2..5) 2 else 0) * v }; return s }
        override fun winner(): Int? = if (quiet > 60) 0 else if (ms.isEmpty()) -side else null
    }
    private val g = Grid(8, 8, 2f, 27f, 12f)
    init { begin() }
    override fun fresh(): Pos = P(IntArray(64) { i -> if ((i / 8 + i % 8) % 2 == 0) 0 else if (i < 24) -1 else if (i > 39) 1 else 0 }, 1)
    override fun at(x: Float, y: Float) = g.at(x, y)
    override fun board(p: Pen) {
        p.rect(0.4f, 25.4f, 99.2f, 99.2f, 0xFF3B2416.toInt(), 1.6f); val b = (pos as P).b; val n = next()
        for (s in 0..63) { p.rect(2f + s % 8 * 12, 27f + s / 8 * 12, 12f, 12f, if ((s / 8 + s % 8) % 2 == 0) 0xFFE9CFA2.toInt() else 0xFF8A4E2C.toInt()); if (s in last) p.rect(2f + s % 8 * 12, 27f + s / 8 * 12, 12f, 12f, 0x44FFD34D); if (s in pre) p.rect(2f + s % 8 * 12, 27f + s / 8 * 12, 12f, 12f, 0x8840C070.toInt()) }
        for (s in 0..63) { if (b[s] != 0) dot(p, g.cx(s % 8), g.cy(s / 8), 4.8f, b[s], abs(b[s]) == 2); if (s in n) { if (b[s] == 0) p.circle(g.cx(s % 8), g.cy(s / 8), 1.8f, GREEN) else if (pre.isEmpty()) p.ring(g.cx(s % 8), g.cy(s / 8), 5.3f, GREEN, 0.7f) } }
    }
}

class Reversi : BoardGame(0xFF173328.toInt(), "Trap the dark discs between yours to turn them over. Corners can never be turned", intArrayOf(1, 2, 3, 4, 5, 5)) {
    private class P(val b: IntArray, side: Int, val passed: Boolean = false) : Pos(side) {
        fun flips(s: Int, g: Int = side): List<Int> { if (b[s] != 0) return emptyList(); val out = ArrayList<Int>(); for (dr in -1..1) for (dc in -1..1) if (dr != 0 || dc != 0) { var r = s / 8 + dr; var c = s % 8 + dc; val l = ArrayList<Int>(); while (r in 0..7 && c in 0..7 && b[r * 8 + c] == -g) { l.add(r * 8 + c); r += dr; c += dc }; if (r in 0..7 && c in 0..7 && b[r * 8 + c] == g) out.addAll(l) }; return out }
        private val ms: List<IntArray> by lazy { (0..63).filter { flips(it).isNotEmpty() }.sortedByDescending { W[it] }.map { intArrayOf(it) } }
        override fun moves() = ms
        override fun play(m: IntArray): Pos { if (m.isEmpty()) return P(b, -side, true); val o = b.copyOf(); for (f in flips(m[0])) o[f] = side; o[m[0]] = side; return P(o, -side) }
        override fun value(): Int { var s = 0; for (i in 0..63) s += b[i] * W[i]; return s * 3 + (if (side > 0) 1 else -1) * ms.size * 8 }
        override fun winner(): Int? = if (b.none { it == 0 } || (passed && ms.isEmpty())) kotlin.math.sign(b.sum().toFloat()).toInt() else null
    }
    private val g = Grid(8, 8, 2f, 27f, 12f)
    init { begin() }
    override fun fresh(): Pos = P(IntArray(64).also { it[27] = -1; it[28] = 1; it[35] = 1; it[36] = -1 }, 1)
    override fun at(x: Float, y: Float) = g.at(x, y)
    override fun status() = (pos as P).b.let { b -> "You ${b.count { it > 0 }}   Computer ${b.count { it < 0 }}" }
    override fun board(p: Pen) {
        p.rect(0.4f, 25.4f, 99.2f, 99.2f, 0xFF0E241B.toInt(), 1.6f); val b = (pos as P).b; val n = next()
        for (s in 0..63) { p.rect(2.3f + s % 8 * 12, 27.3f + s / 8 * 12, 11.4f, 11.4f, 0xFF2F8F5B.toInt(), 1f); if (s in last) p.rect(2.3f + s % 8 * 12, 27.3f + s / 8 * 12, 11.4f, 11.4f, 0x55FFD34D, 1f); if (b[s] != 0) dot(p, g.cx(s % 8), g.cy(s / 8), 4.7f, b[s]) else if (s in n) p.circle(g.cx(s % 8), g.cy(s / 8), 1.5f, 0x99FFFFFF.toInt()) }
    }
    companion object { private val R = intArrayOf(50, -12, 6, 4, 4, 6, -12, 50); val W = IntArray(64) { i -> val r = i / 8; val c = i % 8; val e = minOf(r, 7 - r); when { e == 0 -> R[c]; e == 1 -> if (c == 0 || c == 7) -12 else if (c == 1 || c == 6) -22 else -2; else -> if (c == 0 || c == 7) 5 else if (c == 1 || c == 6) -2 else 1 } } }
}

class FiveRow : BoardGame(0xFF3A2A1C.toInt(), "Be the first to get five stones in a line", intArrayOf(1, 1, 2, 2, 3, 3), 2500) {
    private class P(val b: IntArray, side: Int, val put: Int = -1, val n: Int = 0) : Pos(side) {
        private fun run(s: Int, d: Int, v: Int): Int { val (dr, dc) = D[d]; var k = 0; var r = s / N + dr; var c = s % N + dc; while (r in 0 until N && c in 0 until N && b[r * N + c] == v) { k++; r += dr; c += dc }; r = s / N - dr; c = s % N - dc; while (r in 0 until N && c in 0 until N && b[r * N + c] == v) { k++; r -= dr; c -= dc }; return k }
        private fun heat(s: Int): Int { var t = 0; for (d in 0..3) { t += H[minOf(4, run(s, d, side))] * 2 + H[minOf(4, run(s, d, -side))] }; return t }
        private val ms: List<IntArray> by lazy { if (n == 0) listOf(intArrayOf(N * N / 2)) else (0 until N * N).filter { s -> b[s] == 0 } .filter { s -> (-1..1).any { dr -> (-1..1).any { dc -> val r = s / N + dr; val c = s % N + dc; r in 0 until N && c in 0 until N && b[r * N + c] != 0 } } || side > 0 }.sortedByDescending { heat(it) }.map { intArrayOf(it) } }
        override fun moves() = if (side > 0) ms else ms.take(9)
        override fun play(m: IntArray): Pos { val o = b.copyOf(); o[m[0]] = side; return P(o, -side, m[0], n + 1) }
        override fun value(): Int { var t = 0; for (s in 0 until N * N) for ((dr, dc) in D) { val r = s / N; val c = s % N; val er = r + 4 * dr; val ec = c + 4 * dc; if (er !in 0 until N || ec !in 0 until N) continue; var a = 0; var e = 0; for (k in 0..4) { val v = b[(r + k * dr) * N + c + k * dc]; if (v > 0) a++ else if (v < 0) e++ }; if (e == 0) t += H[a] else if (a == 0) t -= H[e] }; return t + (if (side > 0) 1 else -1) * 6 }
        override fun winner(): Int? { if (put >= 0) for (d in 0..3) if (run(put, d, b[put]) >= 4) return b[put]; return if (n == N * N) 0 else null }
    }
    private val g = Grid(N, N, 2f, 27f, 96f / N)
    init { begin() }
    override fun fresh(): Pos = P(IntArray(N * N), 1)
    override fun at(x: Float, y: Float) = g.at(x, y)
    override fun board(p: Pen) {
        p.rect(0.4f, 25.4f, 99.2f, 99.2f, 0xFFDDB070.toInt(), 1.6f); val b = (pos as P).b
        for (i in 0 until N) { p.line(g.cx(i), g.cy(0), g.cx(i), g.cy(N - 1), 0xFF8A6030.toInt(), 0.4f); p.line(g.cx(0), g.cy(i), g.cx(N - 1), g.cy(i), 0xFF8A6030.toInt(), 0.4f) }
        for (s in 0 until N * N) if (b[s] != 0) { dot(p, g.cx(s % N), g.cy(s / N), 3.9f, b[s]); if (s in last) p.circle(g.cx(s % N), g.cy(s / N), 1f, RED) }
    }
    companion object { const val N = 11; val D = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1); val H = intArrayOf(0, 1, 8, 50, 400, 5000) }
}

class Mancala : BoardGame(0xFF33221A.toInt(), "Tap a cup to sow its stones. End in your store to go again. End in an empty cup of yours to capture", intArrayOf(1, 2, 4, 5, 7, 8)) {
    /** 0-5 the player's cups, 6 their store, 7-12 the computer's, 13 its store. */
    private class P(val b: IntArray, side: Int) : Pos(side) {
        override fun moves() = if (winner() != null) emptyList() else (if (side > 0) 0..5 else 7..12).filter { b[it] > 0 }.map { intArrayOf(it) }
        override fun play(m: IntArray): Pos {
            if (m.isEmpty()) return P(b, -side)
            val o = b.copyOf(); var n = o[m[0]]; o[m[0]] = 0; var i = m[0]; val mine = if (side > 0) 6 else 13; val his = 19 - mine
            while (n > 0) { i = (i + 1) % 14; if (i == his) continue; o[i]++; n-- }
            if (i != mine && o[i] == 1 && (if (side > 0) i in 0..5 else i in 7..12) && o[12 - i] > 0) { o[mine] += o[12 - i] + 1; o[12 - i] = 0; o[i] = 0 }
            if ((0..5).all { o[it] == 0 } || (7..12).all { o[it] == 0 }) { for (k in 0..5) { o[6] += o[k]; o[k] = 0 }; for (k in 7..12) { o[13] += o[k]; o[k] = 0 } }
            return P(o, if (i == mine) side else -side)
        }
        override fun value() = (b[6] - b[13]) * 10
        override fun winner(): Int? = if ((0..5).all { b[it] == 0 } && (7..12).all { b[it] == 0 }) kotlin.math.sign((b[6] - b[13]).toFloat()).toInt() else if (b[6] > 24) 1 else if (b[13] > 24) -1 else null
    }
    init { begin() }
    override fun fresh(): Pos = P(IntArray(14) { if (it == 6 || it == 13) 0 else 4 }, 1)
    private fun spot(i: Int): FloatArray = when { i < 6 -> floatArrayOf(68f, 38f + i * 14.8f); i in 7..12 -> floatArrayOf(32f, 38f + (12 - i) * 14.8f); i == 6 -> floatArrayOf(50f, 128f); else -> floatArrayOf(50f, 22f) }
    override fun at(x: Float, y: Float) = (0..13).firstOrNull { it != 6 && it != 13 && spot(it).let { s -> hypot(s[0] - x, s[1] - y) < 8.5f } } ?: -1
    override fun board(p: Pen) {
        p.rect(15f, 13f, 70f, 125f, 0xFF9A6236.toInt(), 14f); p.rect(17f, 15f, 66f, 121f, 0xFFB57B48.toInt(), 12f); val b = (pos as P).b; val n = next()
        for (i in 0..13) { val s = spot(i); if (i == 6 || i == 13) p.rect(24f, s[1] - 6, 52f, 12f, 0xFF6B3F22.toInt(), 7f) else p.circle(s[0], s[1], 7.2f, if (i in last) 0xFF7F5A34.toInt() else 0xFF6B3F22.toInt())
            if (i in n) p.ring(s[0], s[1], 7.4f, YELLOW, 0.8f)
            for (k in 0 until minOf(b[i], 12)) { val a = k * 2.4f + i; val q = if (b[i] == 1) 0f else 1.3f + k * 0.28f; p.circle(s[0] + cs(a) * q * (if (i == 6 || i == 13) 3f else 1f), s[1] + sn(a) * q, 1.5f, BRIGHT[(k + i) % 6]) }
            p.text("${b[i]}", if (i == 6 || i == 13) 80f else if (i < 6) 80f else 20f, s[1], 5f, WHITE) }
        p.text("You", 50f, 143f, 5f, WHITE)
    }
}

class Morris : BoardGame(0xFF2C2433.toInt(), "Make a row of three to take a piece. Place nine, then slide. With three left you may fly", intArrayOf(1, 2, 3, 3, 4, 5), 5000) {
    private class P(val b: IntArray, side: Int, val inHand: Int, val quiet: Int = 0) : Pos(side) {
        private fun mill(o: IntArray, s: Int, v: Int) = M.any { l -> s in l && l.all { o[it] == v } }
        private val ms: List<IntArray> by lazy { make() }
        private fun make(): List<IntArray> {
            val out = ArrayList<IntArray>()
            fun end(o: IntArray, taps: List<Int>) { if (mill(o, taps.last(), side)) { val foes = (0..23).filter { o[it] == -side }; val free = foes.filter { !mill(o, it, -side) }.ifEmpty { foes }; if (free.isEmpty()) out.add(taps.toIntArray()) else for (f in free) out.add((taps + f).toIntArray()) } else out.add(taps.toIntArray()) }
            if (inHand > 0) for (t in 0..23) if (b[t] == 0) { val o = b.copyOf(); o[t] = side; end(o, listOf(t)) }
            if (inHand <= 0) { val fly = b.count { it == side } == 3; for (f in 0..23) if (b[f] == side) for (t in if (fly) (0..23).toList() else A[f]) if (b[t] == 0) { val o = b.copyOf(); o[f] = 0; o[t] = side; end(o, listOf(f, t)) } }
            return out.sortedByDescending { it.size }
        }
        override fun moves() = ms
        override fun play(m: IntArray): Pos { val o = b.copyOf(); val put = inHand > 0; if (m.isEmpty()) return P(o, -side, inHand); if (put) { o[m[0]] = side; if (m.size > 1) o[m[1]] = 0 } else { o[m[0]] = 0; o[m[1]] = side; if (m.size > 2) o[m[2]] = 0 }; return P(o, -side, if (put) inHand - 1 else 0, if (put || m.size > 2) 0 else quiet + 1) }
        override fun value(): Int { var t = b.sum() * 100; for (l in M) { val s = l.sumOf { b[it] }; t += if (abs(s) == 3) s * 8 else if (abs(s) == 2 && l.any { b[it] == 0 }) s * 10 else 0 }; for (i in 0..23) if (b[i] != 0) t += b[i] * A[i].count { b[it] == 0 } * 3; return t }
        override fun winner(): Int? { if (inHand > 0) return null; if (b.count { it == 1 } < 3) return -1; if (b.count { it == -1 } < 3) return 1; if (ms.isEmpty()) return -side; return if (quiet > 60) 0 else null }
    }
    init { begin() }
    override fun fresh(): Pos = P(IntArray(24), 1, 18)
    override fun at(x: Float, y: Float) = (0..23).minByOrNull { hypot(S[it][0] - x, S[it][1] - y) }!!.let { if (hypot(S[it][0] - x, S[it][1] - y) < 8) it else -1 }
    override fun status(): String { val q = pos as P; val ms = if (q.side > 0) q.moves() else emptyList(); val k = pre.size; return when { q.side < 0 -> "Computer"; pre.isNotEmpty() && ms.any { it.size > k && it.take(k).toIntArray().contentEquals(pre) && q.b[it[k]] == -1 } -> "Take a dark piece"; q.inHand > 0 -> "Place, ${(q.inHand + 1) / 2} left"; else -> "Slide a piece" } }
    override fun board(p: Pen) {
        p.rect(2f, 27f, 96f, 96f, 0xFFD9B27C.toInt(), 4f); for (f in 0..23) for (t in A[f]) if (t > f) p.line(S[f][0], S[f][1], S[t][0], S[t][1], 0xFF6B4320.toInt(), 1f)
        val b = (pos as P).b; val n = next(); for (i in 0..23) { p.circle(S[i][0], S[i][1], 1.6f, 0xFF6B4320.toInt()); if (b[i] != 0) dot(p, S[i][0], S[i][1], 4.6f, b[i]) else if (pre.isNotEmpty() && b[i] == 0 && pre[0] == i) dot(p, S[i][0], S[i][1], 4.6f, 1); if (i in n && (pre.isNotEmpty() || b[i] != 0)) p.ring(S[i][0], S[i][1], 5.2f, if (b[i] < 0) RED else GREEN, 0.9f); if (i in last && b[i] < 0) p.circle(S[i][0], S[i][1], 1.2f, RED); if (pre.isNotEmpty() && pre[0] == i && b[i] > 0) p.ring(S[i][0], S[i][1], 5.2f, YELLOW, 0.9f) }
    }
    companion object {
        /** Three squares, eight points each, clockwise from the top left. */
        val S = Array(24) { i -> val q = 40f - i / 8 * 13f; val d = arrayOf(-1 to -1, 0 to -1, 1 to -1, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0)[i % 8]; floatArrayOf(50 + d.first * q, 75 + d.second * q) }
        val A = Array(24) { i -> val k = i / 8; val j = i % 8; val l = arrayListOf(k * 8 + (j + 1) % 8, k * 8 + (j + 7) % 8); if (j % 2 == 1) { if (k > 0) l.add(i - 8); if (k < 2) l.add(i + 8) }; l.toList() }
        val M = (0..2).flatMap { k -> (0..3).map { s -> listOf(k * 8 + s * 2, k * 8 + s * 2 + 1, k * 8 + (s * 2 + 2) % 8) } } + (0..3).map { s -> listOf(s * 2 + 1, s * 2 + 9, s * 2 + 17) }
    }
}

class DotsBoxes : BoardGame(0xFFF3EEE4.toInt(), "Draw a line between dots. Close a box to win it and go again. Don't give away the third side", intArrayOf(1, 2, 2, 3, 4, 5), 7000) {
    /** Edges: 0-29 across (6 rows of 5), 30-59 down (5 rows of 6). */
    private class P(val e: IntArray, val box: IntArray, side: Int) : Pos(side) {
        fun sides(k: Int): IntArray { val r = k / 5; val c = k % 5; return intArrayOf(r * 5 + c, (r + 1) * 5 + c, 30 + r * 6 + c, 30 + r * 6 + c + 1) }
        private val ms: List<IntArray> by lazy {
            val free = (0..59).filter { e[it] == 0 }; val cnt = IntArray(25) { k -> sides(k).count { e[it] != 0 } }
            val near = Array(60) { ArrayList<Int>() }; for (k in 0..24) for (s in sides(k)) near[s].add(k)
            val take = free.filter { f -> near[f].any { cnt[it] == 3 } }; val safe = free.filter { f -> near[f].none { cnt[it] == 2 } }
            (if (side > 0) free else if (take.isNotEmpty()) take.take(3) + free.filter { it !in take }.take(1) else if (safe.isNotEmpty()) safe.take(14) else free.take(14)).map { intArrayOf(it) }
        }
        override fun moves() = ms
        override fun play(m: IntArray): Pos { val o = e.copyOf(); val b = box.copyOf(); o[m[0]] = side; var won = false; for (k in 0..24) if (b[k] == 0 && sides(k).all { o[it] != 0 }) { b[k] = side; won = true }; return P(o, b, if (won) side else -side) }
        override fun value() = box.sum() * 100 + (0..24).count { k -> box[k] == 0 && sides(k).count { e[it] != 0 } == 3 } * 40 * side
        override fun winner(): Int? = if (box.none { it == 0 }) kotlin.math.sign(box.sum().toFloat()).toInt() else null
    }
    private val u = 17f
    private fun X(c: Int) = 7.5f + c * u
    private fun Y(r: Int) = 32.5f + r * u
    init { begin() }
    override fun fresh(): Pos = P(IntArray(60), IntArray(25), 1)
    private fun mid(i: Int) = if (i < 30) floatArrayOf(X(i % 5) + u / 2, Y(i / 5)) else floatArrayOf(X((i - 30) % 6), Y((i - 30) / 6) + u / 2)
    override fun at(x: Float, y: Float) = (0..59).filter { (pos as P).e[it] == 0 }.minByOrNull { mid(it).let { m -> hypot(m[0] - x, m[1] - y) } }?.let { i -> if (mid(i).let { m -> hypot(m[0] - x, m[1] - y) } < 8.5f) i else -1 } ?: -1
    override fun status() = (pos as P).box.let { b -> "You ${b.count { it > 0 }}   Computer ${b.count { it < 0 }}" }
    override fun paint(p: Pen) { super.paint(p); p.rect(0f, 4f, 100f, 10f, 0xFF2B2B33.toInt()); p.text("Level $level of 6", 4f, 9f, 5f, WHITE, -1); p.text(status(), 96f, 9f, 5f, WHITE, 1) }
    override fun board(p: Pen) {
        val q = pos as P; for (k in 0..24) if (q.box[k] != 0) { p.rect(X(k % 5) + 1, Y(k / 5) + 1, u - 2, u - 2, if (q.box[k] > 0) 0xFFBFD7FF.toInt() else 0xFFFFCBC4.toInt(), 2f); p.text(if (q.box[k] > 0) "You" else "PC", X(k % 5) + u / 2, Y(k / 5) + u / 2, 4.6f, if (q.box[k] > 0) BLUE else RED) }
        for (i in 0..59) { val c = if (q.e[i] == 0) 0xFFDDD5C6.toInt() else if (i in last) INK else if (q.e[i] > 0) BLUE else RED; val w2 = if (q.e[i] == 0) 0.7f else 1.8f; if (i < 30) p.line(X(i % 5), Y(i / 5), X(i % 5 + 1), Y(i / 5), c, w2) else p.line(X((i - 30) % 6), Y((i - 30) / 6), X((i - 30) % 6), Y((i - 30) / 6 + 1), c, w2) }
        for (r in 0..5) for (c in 0..5) p.circle(X(c), Y(r), 1.9f, INK)
    }
}

/** Tigers and goats: the player has the twenty goats and must trap four tigers before five goats are eaten. */
class TigersGoats : BoardGame(0xFF1E3A2A.toInt(), "You are the goats. Place 20, then move. Trap all four tigers before they eat five goats", intArrayOf(1, 2, 2, 3, 4, 4), 6000) {
    private class P(val b: IntArray, side: Int, val hand: Int, val eaten: Int, val n: Int = 0) : Pos(side) {
        private val ms: List<IntArray> by lazy { val out = ArrayList<IntArray>()
            if (side > 0) { if (hand > 0) { for (i in 0..24) if (b[i] == 0) out.add(intArrayOf(i)) } else for (f in 0..24) if (b[f] == 1) for (t in A[f]) if (b[t] == 0) out.add(intArrayOf(f, t)) }
            else for (f in 0..24) if (b[f] == -1) for (t in A[f]) { if (b[t] == 0) out.add(intArrayOf(f, t)) else if (b[t] == 1) { val r = 2 * (t / 5) - f / 5; val c = 2 * (t % 5) - f % 5; if (r in 0..4 && c in 0..4 && b[r * 5 + c] == 0) out.add(0, intArrayOf(f, r * 5 + c)) } }
            out }
        override fun moves() = ms
        override fun play(m: IntArray): Pos { if (m.isEmpty()) return P(b, -side, hand, eaten, n + 1); val o = b.copyOf(); if (m.size == 1) { o[m[0]] = 1; return P(o, -side, hand - 1, eaten, n + 1) }; o[m[1]] = o[m[0]]; o[m[0]] = 0; val jump = side < 0 && (abs(m[0] / 5 - m[1] / 5) == 2 || abs(m[0] % 5 - m[1] % 5) == 2); if (jump) o[(m[0] / 5 + m[1] / 5) / 2 * 5 + (m[0] % 5 + m[1] % 5) / 2] = 0; return P(o, -side, hand, eaten + (if (jump) 1 else 0), n + 1) }
        override fun value(): Int { var stuck = 0; var open = 0; for (f in 0..24) if (b[f] == -1) { var k = 0; for (t in A[f]) { if (b[t] == 0) k++ else if (b[t] == 1) { val r = 2 * (t / 5) - f / 5; val c = 2 * (t % 5) - f % 5; if (r in 0..4 && c in 0..4 && b[r * 5 + c] == 0) { k += 2; open++ } } }; if (k == 0) stuck++ }; return stuck * 60 - eaten * 200 - open * 45 }
        override fun winner(): Int? = if (eaten >= 5) -1 else if (side < 0 && ms.isEmpty()) 1 else if (n > 240) 0 else if (side > 0 && ms.isEmpty()) -1 else null
    }
    init { begin() }
    override fun fresh(): Pos = P(IntArray(25).also { for (i in intArrayOf(0, 4, 20, 24)) it[i] = -1 }, 1, 20, 0)
    private fun X(i: Int) = 10f + i % 5 * 20
    private fun Y(i: Int) = 35f + i / 5 * 20
    override fun at(x: Float, y: Float) = (0..24).firstOrNull { hypot(X(it) - x, Y(it) - y) < 8.5f } ?: -1
    override fun status() = (pos as P).let { if (it.hand > 0) "To place ${it.hand}   Eaten ${it.eaten}" else "Eaten ${it.eaten} of 5" }
    override fun board(p: Pen) {
        p.rect(1f, 26f, 98f, 98f, 0xFFE2C48F.toInt(), 5f); for (f in 0..24) for (t in A[f]) if (t > f) p.line(X(f), Y(f), X(t), Y(t), 0xFF7A4B22.toInt(), 0.8f)
        val b = (pos as P).b; val n = next()
        for (i in 0..24) { val x = X(i); val y = Y(i)
            if (i in last) p.circle(x, y, 6.6f, 0x66FFFFFF)
            if (b[i] == 1) { p.circle(x, y, 5f, 0xFFFAF6EC.toInt()); p.poly(0xFF6B5B4A.toInt(), x - 3, y - 3.4f, x - 5, y - 8, x - 1, y - 4.4f); p.poly(0xFF6B5B4A.toInt(), x + 3, y - 3.4f, x + 5, y - 8, x + 1, y - 4.4f); p.circle(x - 1.7f, y - 0.8f, 0.7f, INK); p.circle(x + 1.7f, y - 0.8f, 0.7f, INK); p.rect(x - 1.4f, y + 1.4f, 2.8f, 2f, 0xFFE0A8A0.toInt(), 1f) }
            if (b[i] == -1) { p.circle(x - 4, y - 4.6f, 2.2f, 0xFFE07A1F.toInt()); p.circle(x + 4, y - 4.6f, 2.2f, 0xFFE07A1F.toInt()); p.circle(x, y, 6.4f, 0xFFF08A24.toInt()); for (k in -1..1) p.line(x + k * 2.4f, y - 6, x + k * 1.6f, y - 3.2f, INK, 0.9f); p.circle(x - 2.2f, y - 0.8f, 1f, INK); p.circle(x + 2.2f, y - 0.8f, 1f, INK); p.circle(x, y + 2.4f, 2.4f, WHITE); p.circle(x, y + 1.6f, 0.9f, INK) }
            if (i in pre) p.ring(x, y, 6.4f, YELLOW, 1f) else if (i in n && b[i] == 0 && pre.isNotEmpty()) p.circle(x, y, 2f, GREEN) }
    }
    companion object { val A = Array(25) { i -> val l = ArrayList<Int>(); for (dr in -1..1) for (dc in -1..1) if ((dr != 0 || dc != 0) && (dr == 0 || dc == 0 || (i / 5 + i % 5) % 2 == 0)) { val r = i / 5 + dr; val c = i % 5 + dc; if (r in 0..4 && c in 0..4) l.add(r * 5 + c) }; l.toList() } }
}

/** Ludo for one person and three computers. */
class Ludo : Game(0xFF223047.toInt(), "Tap the die, then a token. A six brings one out and rolls again. Get all four home first") {
    private val col = intArrayOf(0xFFE8402F.toInt(), 0xFF2FB573.toInt(), 0xFFE9B000.toInt(), 0xFF3D6BFF.toInt())
    private val loop = ArrayList<IntArray>()
    private val at = Array(4) { IntArray(4) { -1 } }
    private var turn = 0
    private var die = 0
    private var rolling = 0f
    private var wait = 0f
    private var sixes = 0
    private var goal = 0
    private var moving: IntArray? = null
    private val SAFE = setOf(0, 8, 13, 21, 26, 34, 39, 47)
    private var msg = "Roll the die"
    private val U = 6.4f
    init {
        fun go(rs: IntProgression, cs: IntProgression) { for (r in rs) for (c in cs) loop.add(intArrayOf(r, c)) }
        go(6..6, 1..5); go(5 downTo 0, 6..6); go(0..0, 7..7); go(0..5, 8..8); go(6..6, 9..14); go(7..7, 14..14); go(8..8, 14 downTo 9); go(9..14, 8..8); go(14..14, 7..7); go(14 downTo 9, 6..6); go(8..8, 5 downTo 0); go(7..7, 0..0); go(6..6, 0..0)
    }
    private fun rot(r: Int, c: Int, k: Int): IntArray { var a = r; var b = c; repeat(k) { val t = a; a = b; b = 14 - t }; return intArrayOf(a, b) }
    private fun cell(pl: Int, n: Int, j: Int): FloatArray {
        val q = when { n < 0 -> { val z = rot(0, 0, pl); val bx = if (z[1] == 0) 0 else 9; val by = if (z[0] == 0) 0 else 9; return floatArrayOf(2 + (bx + 2 + j % 2 * 2) * U, 27 + (by + 2 + j / 2 * 2) * U) }; n <= 50 -> loop[(n + 13 * pl) % 52]; n < 56 -> rot(7, n - 50, pl); else -> rot(7, 6, pl) }
        return floatArrayOf(2 + (q[1] + 0.5f) * U, 27 + (q[0] + 0.5f) * U)
    }
    private fun can(pl: Int, j: Int, d: Int) = at[pl][j].let { if (it < 0) d == 6 else it + d <= 56 }
    private fun roll() { if (rolling > 0 || die > 0) return; rolling = 0.5f }
    override fun tap(x: Float, y: Float) {
        if (turn != 0 || moving != null) return
        if (y > 124 && die == 0) { roll(); return }
        if (die == 0) { if (y > 120) roll(); return }
        val j = (0..3).filter { can(0, it, die) }.minByOrNull { cell(0, at[0][it], it).let { q -> hypot(q[0] - x, q[1] - y) } } ?: return
        if (cell(0, at[0][j], j).let { q -> hypot(q[0] - x, q[1] - y) } < 8) begin(0, j)
    }
    private fun begin(pl: Int, j: Int) { goal = if (at[pl][j] < 0) 0 else at[pl][j] + die; moving = intArrayOf(pl, j); wait = 0f }
    private fun nextTurn(again: Boolean) { if (!again) { turn = (turn + 1) % 4; sixes = 0 }; die = 0; wait = 0.5f; msg = if (turn == 0) (if (again) "Roll again" else "Roll the die") else arrayOf("", "Green", "Yellow", "Blue")[turn] + " plays" }
    private fun worth(pl: Int, j: Int): Float {
        val n = at[pl][j]; val t = if (n < 0) 0 else n + die; var s = t * 0.1f
        if (n < 0) s += 6; if (t == 56) s += 12; if (t in 51..55) s += 4
        if (t <= 50) { val q = (t + 13 * pl) % 52; for (o in 0..3) if (o != pl) for (k in 0..3) if (at[o][k] in 0..50) { val z = (at[o][k] + 13 * o) % 52; if (z == q && q !in SAFE) s += 14 + at[o][k] * 0.2f; val gap = (q - z + 52) % 52; if (gap in 1..6 && q !in SAFE) s -= 3 + t * 0.08f }; if (q in SAFE) s += 3 }
        if (n in 0..50) { val q = (n + 13 * pl) % 52; if (q !in SAFE && (0..3).any { o -> o != pl && (0..3).any { k -> at[o][k] in 0..50 && (q - (at[o][k] + 13 * o) % 52 + 52) % 52 in 1..6 } }) s += 4 }
        return s + r(0f, 2f)
    }
    override fun step(dt: Float) {
        moving?.let { (pl, j) -> wait -= dt; if (wait <= 0) { wait = 0.13f; at[pl][j]++; if (at[pl][j] >= goal) { moving = null; arrive(pl, j) } }; return }
        if (rolling > 0) { rolling -= dt; if (rolling <= 0) { die = 1 + ri(6); bump = true; if (die == 6) sixes++; val opts = (0..3).filter { can(turn, it, die) }; if (sixes == 3 || opts.isEmpty()) { msg = if (sixes == 3) "Three sixes" else "No move"; wait = 0.9f; if (opts.isNotEmpty()) die = -die } else if (turn == 0) { msg = "Pick a token"; if (opts.size == 1 || opts.map { at[0][it] }.distinct().size == 1) begin(0, opts[0]) } else wait = 0.35f }; return }
        val blocked = die < 0 || (die > 0 && (0..3).none { can(turn, it, die) })
        if (blocked) { wait -= dt; if (wait <= 0) nextTurn(false); return }
        if (turn == 0) return
        wait -= dt; if (wait > 0) return
        if (die == 0) roll() else begin(turn, (0..3).filter { can(turn, it, die) }.maxByOrNull { worth(turn, it) }!!)
    }
    private fun arrive(pl: Int, j: Int) {
        var again = die == 6; val n = at[pl][j]
        if (n <= 50) { val q = (n + 13 * pl) % 52; if (q !in SAFE) for (o in 0..3) if (o != pl) for (k in 0..3) if (at[o][k] in 0..50 && (at[o][k] + 13 * o) % 52 == q) { at[o][k] = -1; again = true; val s = cell(pl, n, j); burst(s[0], s[1], col[o], 16); shake = 0.5f; if (pl == 0) add(40, s[0], s[1], YELLOW) } }
        if (n == 56) { again = true; val s = cell(pl, n, j); burst(s[0], s[1], col[pl], 20); if (pl == 0) add(100, 50f, 75f, YELLOW); if (at[pl].all { it == 56 }) { over = true; if (pl == 0) score += 500; verdict = if (pl == 0) "You win" else arrayOf("", "Green", "Yellow", "Blue")[pl] + " wins"; return } }
        nextTurn(again)
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg); p.text(msg, 50f, 14f, 7f, WHITE)
        p.rect(1f, 26f, 98f, 98f, WHITE, 2f)
        for (k in 0..3) { val z = rot(0, 0, k); val x = 2 + (if (z[1] == 0) 0 else 9) * U; val y = 27 + (if (z[0] == 0) 0 else 9) * U; p.rect(x, y, 6 * U, 6 * U, col[k], 2f); p.rect(x + U, y + U, 4 * U, 4 * U, WHITE, 3f); for (j in 0..3) { val s = cell(k, -1, j); p.circle(s[0], s[1], 3.2f, Person.dark(col[k], 0.8f)) } }
        for ((i, q) in loop.withIndex()) { val k = i / 13; val x = 2 + q[1] * U; val y = 27 + q[0] * U; p.rect(x + 0.2f, y + 0.2f, U - 0.4f, U - 0.4f, if (i % 13 == 0) col[k] else if (i in SAFE) 0xFFD9DEE8.toInt() else 0xFFF3F4F7.toInt(), 0.8f) }
        for (k in 0..3) for (n in 1..5) { val q = rot(7, n, k); p.rect(2 + q[1] * U + 0.2f, 27 + q[0] * U + 0.2f, U - 0.4f, U - 0.4f, col[k], 0.8f) }
        val m = 2 + 7.5f * U; val my = 27 + 7.5f * U; val e = 1.5f * U
        for (k in 0..3) { val q = when (k) { 0 -> floatArrayOf(-e, -e, -e, e); 1 -> floatArrayOf(-e, -e, e, -e); 2 -> floatArrayOf(e, -e, e, e); else -> floatArrayOf(-e, e, e, e) }; p.poly(col[k], m, my, m + q[0], my + q[1], m + q[2], my + q[3]) }
        val seen = HashMap<Int, Int>()
        for (pl in 0..3) for (j in 0..3) { val s = cell(pl, at[pl][j], j); val key = (s[0] * 10).toInt() * 2000 + (s[1] * 10).toInt(); val k = seen.getOrDefault(key, 0); seen[key] = k + 1; val x = s[0] + (k % 3) * 1.5f - (if (k > 0) 0.8f else 0f); val y = s[1] - k * 0.7f; p.circle(x, y + 0.6f, 2.8f, 0x55000000); p.circle(x, y, 2.8f, Person.dark(col[pl], 0.7f)); p.circle(x, y - 0.3f, 2.2f, col[pl]); p.circle(x, y - 0.5f, 1f, WHITE); if (pl == 0 && turn == 0 && die > 0 && moving == null && can(0, j, die)) p.ring(x, y, 3.8f + sn(time * 8) * 0.5f, INK, 0.8f) }
        val dx = 50f; val dy = 137f; p.rect(dx - 9, dy - 9, 18f, 18f, if (turn == 0 && die == 0) WHITE else 0xFFD9DEE8.toInt(), 4f); p.rect(dx - 9, dy + 7.4f, 18f, 1.6f, col[turn], 0.8f)
        val d = if (rolling > 0) 1 + (time * 20).toInt() % 6 else abs(die); if (d > 0) for ((a, b) in listOf(emptyList(), listOf(0 to 0), listOf(-1 to -1, 1 to 1), listOf(-1 to -1, 0 to 0, 1 to 1), listOf(-1 to -1, 1 to 1, -1 to 1, 1 to -1), listOf(-1 to -1, 1 to 1, -1 to 1, 1 to -1, 0 to 0), listOf(-1 to -1, 1 to 1, -1 to 1, 1 to -1, -1 to 0, 1 to 0))[d]) p.circle(dx + a * 4.6f, dy - 1 + b * 4.4f, 1.6f, INK) else p.text("Roll", dx, dy - 1, 5f, INK)
    }
}

/** Find the hidden fleet before the computer finds yours. */
class SeaBattle : Game(0xFF123A5C.toInt(), "Tap the big sea to fire. Work out where the ships lie and sink them before yours are gone") {
    private val N = 9
    private var mine = IntArray(81)
    private var his = IntArray(81)
    private val hitMine = BooleanArray(81)
    private val hitHis = BooleanArray(81)
    private val SHIPS = intArrayOf(5, 4, 3, 3, 2)
    private var my = true
    private var wait = 0f
    private var level = 1
    private var end = 0f
    private var note = "Your shot"
    private val g = Grid(N, N, 9f, 18f, 9.2f)
    private val s = Grid(N, N, 29.5f, 106f, 4.6f)
    init { set() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 6) }
    private fun fleet(): IntArray { val b = IntArray(81); for ((k, n) in SHIPS.withIndex()) { while (true) { val d = ri(2); val r = ri(if (d == 1) N - n + 1 else N); val c = ri(if (d == 0) N - n + 1 else N); val l = (0 until n).map { (r + if (d == 1) it else 0) * N + c + if (d == 0) it else 0 }; if (l.any { i -> (-1..1).any { dr -> (-1..1).any { dc -> val rr = i / N + dr; val cc = i % N + dc; rr in 0 until N && cc in 0 until N && b[rr * N + cc] != 0 } } }) continue; for (i in l) b[i] = k + 1; break } }; return b }
    private fun set() { mine = fleet(); his = fleet(); hitMine.fill(false); hitHis.fill(false); my = true; end = 0f; note = "Your shot" }
    private fun sunk(b: IntArray, h: BooleanArray, k: Int) = b.indices.all { b[it] != k || h[it] }
    override fun tap(x: Float, y: Float) { if (!my || wait > 0 || end > 0) return; val i = g.at(x, y); if (i < 0 || hitHis[i]) return; hitHis[i] = true; bump = true; val k = his[i]
        if (k > 0) { burst(g.cx(i % N), g.cy(i / N), ORANGE, 14); add(20, g.cx(i % N), g.cy(i / N), YELLOW); if (sunk(his, hitHis, k)) { note = "Ship sunk"; add(60, 50f, 60f, YELLOW); shake = 0.5f } else note = "Hit. Fire again"; if (his.indices.all { his[it] == 0 || hitHis[it] }) { end = 2f; note = "Fleet destroyed"; add(200 * level, 50f, 50f, YELLOW) } } else { note = "Missed"; my = false; wait = 0.7f } }
    private fun aim(): Int {
        val open = hitMine.indices.filter { !hitMine[it] }
        val hot = hitMine.indices.filter { hitMine[it] && mine[it] > 0 && !sunk(mine, hitMine, mine[it]) }
        val afloat = SHIPS.indices.filter { !sunk(mine, hitMine, it + 1) }.map { SHIPS[it] }
        val w = IntArray(81)
        for (n in afloat) for (d in 0..1) for (r in 0 until N) for (c in 0 until N) { val l = (0 until n).map { (r + if (d == 1) it else 0) to (c + if (d == 0) it else 0) }; if (l.last().first >= N || l.last().second >= N) continue; val q = l.map { it.first * N + it.second }; if (q.any { hitMine[it] && it !in hot }) continue; val k = q.count { it in hot }; if (hot.isNotEmpty() && k == 0) continue; for (i in q) if (!hitMine[i]) w[i] += 1 + k * 12 }
        if (chance((0.34f - level * 0.06f).coerceAtLeast(0f)) && hot.isEmpty()) return open[ri(open.size)]
        return open.shuffled(rnd).maxByOrNull { w[it] }!!
    }
    override fun step(dt: Float) {
        wait -= dt
        if (end > 0) { end -= dt; if (end <= 0) { if (his.indices.all { his[it] == 0 || hitHis[it] }) { level = minOf(6, level + 1); reached = level; set() } else { over = true; verdict = "Your fleet is gone" } }; return }
        if (!my && wait <= 0) { val i = aim(); hitMine[i] = true; if (mine[i] > 0) { burst(s.cx(i % N), s.cy(i / N), RED, 10, 25f); note = if (sunk(mine, hitMine, mine[i])) "Your ship is sunk" else "You are hit"; wait = 0.8f; shake = 0.4f; if (mine.indices.all { mine[it] == 0 || hitMine[it] }) { end = 2f } } else { note = "Your shot"; my = true } }
    }
    private fun sea(p: Pen, g: Grid, b: IntArray, h: BooleanArray, show: Boolean) { val q = g.s; for (i in 0..80) { val x = g.x + i % N * q; val y = g.y + i / N * q; val k = b[i]; val down = k > 0 && sunk(b, h, k); p.rect(x + q * 0.04f, y + q * 0.04f, q * 0.92f, q * 0.92f, if (k > 0 && (show || down)) (if (down) 0xFF5A2A2A.toInt() else 0xFF8C98A8.toInt()) else if ((i + i / N) % 2 == 0) 0xFF2A77AE.toInt() else 0xFF2F80B8.toInt(), q * 0.12f); if (h[i]) { if (k > 0) { p.circle(x + q / 2, y + q / 2, q * 0.28f, RED); p.circle(x + q / 2, y + q / 2, q * 0.13f, YELLOW) } else p.circle(x + q / 2, y + q / 2, q * 0.14f, 0xCCFFFFFF.toInt()) } } }
    override fun paint(p: Pen) { p.rect(-60f, -80f, 220f, 330f, bg); p.text("Level $level", 4f, 9f, 5f, WHITE, -1); p.text(note, 96f, 9f, 5f, WHITE, 1); sea(p, g, his, hitHis, end > 0); sea(p, s, mine, hitMine, true); p.text("Your fleet", 15f, 112f, 4f, WHITE); for ((k, n) in SHIPS.withIndex()) for (j in 0 until n) p.rect(76f + j * 4.2f, 110f + k * 6, 3.8f, 3.6f, if (sunk(his, hitHis, k + 1)) 0x44FFFFFF else WHITE, 0.8f) }
}

/** Cards drawn with shapes: suit 0 spade, 1 heart, 2 club, 3 diamond. */
object Cards {
    fun suit(p: Pen, s: Int, x: Float, y: Float, q: Float) {
        val c = if (s % 2 == 1) 0xFFD6283B.toInt() else INK
        when (s) {
            0 -> { p.poly(c, x, y - q, x + q * 0.9f, y + q * 0.35f, x - q * 0.9f, y + q * 0.35f); p.circle(x - q * 0.45f, y + q * 0.25f, q * 0.48f, c); p.circle(x + q * 0.45f, y + q * 0.25f, q * 0.48f, c); p.poly(c, x, y, x + q * 0.35f, y + q, x - q * 0.35f, y + q) }
            1 -> { p.circle(x - q * 0.43f, y - q * 0.3f, q * 0.5f, c); p.circle(x + q * 0.43f, y - q * 0.3f, q * 0.5f, c); p.poly(c, x - q * 0.9f, y - q * 0.12f, x + q * 0.9f, y - q * 0.12f, x, y + q) }
            2 -> { p.circle(x, y - q * 0.45f, q * 0.46f, c); p.circle(x - q * 0.5f, y + q * 0.2f, q * 0.46f, c); p.circle(x + q * 0.5f, y + q * 0.2f, q * 0.46f, c); p.poly(c, x, y - q * 0.2f, x + q * 0.35f, y + q, x - q * 0.35f, y + q) }
            else -> p.poly(c, x, y - q, x + q * 0.75f, y, x, y + q, x - q * 0.75f, y)
        }
    }
    fun face(p: Pen, s: Int, rank: String, x: Float, y: Float, w: Float, h: Float, lit: Boolean = false) {
        p.rect(x, y, w, h, 0xFF9AA3B2.toInt(), w * 0.12f); p.rect(x + 0.3f, y + 0.3f, w - 0.6f, h - 0.6f, if (lit) 0xFFFFF3C4.toInt() else WHITE, w * 0.11f)
        p.text(rank, x + w * 0.3f, y + w * 0.3f, w * 0.42f, if (s % 2 == 1) 0xFFD6283B.toInt() else INK); suit(p, s, x + w * 0.72f, y + w * 0.3f, w * 0.16f); suit(p, s, x + w * 0.5f, y + h * 0.66f, w * 0.27f)
    }
    fun back(p: Pen, x: Float, y: Float, w: Float, h: Float) { p.rect(x, y, w, h, WHITE, w * 0.12f); p.rect(x + 0.6f, y + 0.6f, w - 1.2f, h - 1.2f, 0xFF2E4A8F.toInt(), w * 0.1f); p.circle(x + w / 2, y + h / 2, w * 0.2f, 0xFF5B79C4.toInt()) }
}

/** Klondike. A tap sends a card to the best place it fits. */
class Solitaire : Game(0xFF14532F.toInt(), "Tap a card to move it. Build down in turns of red and black, and the four suits up from the ace") {
    private val cols = Array(7) { ArrayList<Int>() }
    private val down = IntArray(7)
    private val stock = ArrayList<Int>()
    private val waste = ArrayList<Int>()
    private val found = IntArray(4)
    private var moves = 0
    private class Snap(val c: List<List<Int>>, val d: IntArray, val s: List<Int>, val w: List<Int>, val f: IntArray, val sc: Int)
    private val back = ArrayList<Snap>()
    private val W = 13f
    private val R = arrayOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")
    init { deal() }
    private fun deal() { val d = (0..51).shuffled(rnd).toMutableList(); for (i in 0..6) { cols[i].clear(); repeat(i + 1) { cols[i].add(d.removeAt(0)) }; down[i] = i }; stock.clear(); stock.addAll(d); waste.clear(); found.fill(0); back.clear() }
    private fun red(c: Int) = c / 13 % 2 == 1
    private fun x(i: Int) = 1.5f + i * 14f
    private fun gap(i: Int, k: Int): Float { val n = cols[i].size; val room = minOf(1f, 84f / (maxOf(1, down[i]) * 2.6f + (n - down[i]) * 6f + 14)); return (if (k < down[i]) 2.6f else 6f) * room }
    private fun y(i: Int, k: Int): Float { var t = 40f; for (j in 0 until k) t += gap(i, j); return t }
    private fun fits(c: Int, t: Int) = cols[t].lastOrNull().let { l -> if (l == null) c % 13 == 12 else down[t] < cols[t].size && l % 13 == c % 13 + 1 && red(l) != red(c) }
    private fun keep() { back.add(Snap(cols.map { it.toList() }, down.copyOf(), stock.toList(), waste.toList(), found.copyOf(), score)); if (back.size > 100) back.removeAt(0) }
    private fun undo() { val s = back.removeLastOrNull() ?: return; for (i in 0..6) { cols[i].clear(); cols[i].addAll(s.c[i]) }; s.d.copyInto(down); stock.clear(); stock.addAll(s.s); waste.clear(); waste.addAll(s.w); s.f.copyInto(found); score = s.sc }
    private fun flip(i: Int) { if (cols[i].isNotEmpty() && down[i] >= cols[i].size) { down[i] = cols[i].size - 1; score += 5 } }
    private fun done() { if (found.all { it == 13 }) { over = true; score += maxOf(0, 600 - time.toInt()); verdict = "Solved in ${time.toInt() / 60} min ${time.toInt() % 60} s" } }
    private fun send(c: Int, single: Boolean, from: Int): Int { if (single && found[c / 13] == c % 13) return 10 + c / 13; return (0..6).filter { it != from && fits(c, it) && !(cols[it].isEmpty() && from >= 0 && cols[from].indexOf(c) == 0) }.maxByOrNull { cols[it].size } ?: -1 }
    override fun tap(x: Float, y: Float) {
        if (y > 137) { if (x < 40) undo() else if (x > 60) { deal() }; return }
        if (y < 36) {
            if (x > x(6) - 1) { keep(); if (stock.isEmpty()) { stock.addAll(waste.reversed()); waste.clear() } else waste.add(stock.removeAt(stock.size - 1)); moves++; bump = true; return }
            if (x > x(5) - 1 && waste.isNotEmpty()) { val c = waste.last(); val t = send(c, true, -1); if (t < 0) { shake = 0.3f; return }; keep(); waste.removeAt(waste.size - 1); put(t, listOf(c)); score += 5 }
            else { val f = ((x - 1.5f) / 14).toInt(); if (f in 0..3 && found[f] > 0) { val c = f * 13 + found[f] - 1; val t = (0..6).firstOrNull { fits(c, it) } ?: return; keep(); found[f]--; score = maxOf(0, score - 10); cols[t].add(c) } }
            return
        }
        val i = ((x - 1.5f) / 14).toInt().coerceIn(0, 6); val k = cols[i].indices.lastOrNull { y >= y(i, it) } ?: return
        if (k < down[i] || y > y(i, cols[i].size - 1) + 20) return
        val run = cols[i].subList(k, cols[i].size).toList(); val t = send(run[0], run.size == 1, i); if (t < 0) { shake = 0.3f; return }
        keep(); repeat(run.size) { cols[i].removeAt(cols[i].size - 1) }; put(t, run); flip(i); moves++
    }
    private fun put(t: Int, run: List<Int>) { bump = true; if (t >= 10) { found[t - 10]++; score += 10; burst(x(t - 10) + W / 2, 26f, YELLOW, 8, 25f); done() } else cols[t].addAll(run) }
    override fun step(dt: Float) {}
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg)
        for (f in 0..3) { p.rect(x(f), 16f, W, 19f, 0x33000000, 1.6f); if (found[f] > 0) Cards.face(p, f, R[found[f] - 1], x(f), 16f, W, 19f) else Cards.suit(p, f, x(f) + W / 2, 25f, 3f) }
        if (waste.isNotEmpty()) waste.last().let { Cards.face(p, it / 13, R[it % 13], x(5), 16f, W, 19f) }
        if (stock.isNotEmpty()) Cards.back(p, x(6), 16f, W, 19f) else { p.rect(x(6), 16f, W, 19f, 0x33000000, 1.6f); p.ring(x(6) + W / 2, 25f, 3.4f, 0x99FFFFFF.toInt(), 1f) }
        for (i in 0..6) { p.rect(x(i), 40f, W, 19f, 0x22000000, 1.6f); for ((k, c) in cols[i].withIndex()) if (k < down[i]) Cards.back(p, x(i), y(i, k), W, 19f) else Cards.face(p, c / 13, R[c % 13], x(i), y(i, k), W, 19f) }
        p.rect(4f, 139f, 34f, 9f, 0xFF0E3B21.toInt(), 3f); p.text("Undo", 21f, 143.5f, 4.6f, WHITE); p.rect(62f, 139f, 34f, 9f, 0xFF0E3B21.toInt(), 3f); p.text("New deal", 79f, 143.5f, 4.6f, WHITE)
    }
}

/** Call Break: four players, thirteen tricks, spades are trumps, say how many you will take. */
class CallBreak : Game(0xFF3B1620.toInt(), "Say how many tricks you will win, then win them. Follow suit, beat the card if you can. Spades are trumps") {
    private val hands = Array(4) { ArrayList<Int>() }
    private val bid = IntArray(4)
    private val won = IntArray(4)
    private val total = FloatArray(4)
    private val table = ArrayList<IntArray>()
    private var lead = 0
    private var turn = 0
    private var round = 1
    private var wait = 0f
    private var phase = 0
    private var msg = ""
    private val R = arrayOf("2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K", "A")
    private val NAMES = arrayOf("You", "Meera", "Kabir", "Zoya")
    init { deal() }
    private fun deal() {
        do { val d = (0..51).shuffled(rnd); for (i in 0..3) { hands[i].clear(); hands[i].addAll(d.subList(i * 13, i * 13 + 13).sortedWith(compareBy({ it / 13 }, { -it }))) } } while (hands.any { h -> h.none { it < 13 } })
        won.fill(0); table.clear(); for (i in 1..3) bid[i] = guess(hands[i]); bid[0] = 0; phase = 0; lead = (round - 1) % 4; turn = lead; msg = "How many will you win?"
    }
    private fun guess(h: List<Int>): Int { var t = 0f; for (c in h) { val rank = c % 13; if (c < 13) t += if (rank >= 10) 1f else if (rank >= 7) 0.6f else 0.35f else { val n = h.count { it / 13 == c / 13 }; t += when (rank) { 12 -> if (n < 6) 0.95f else 0.6f; 11 -> if (n in 2..5) 0.65f else 0.35f; 10 -> if (n in 3..4) 0.3f else 0.1f; else -> 0f } } }; return t.toInt().coerceIn(1, 8) }
    private fun beats(a: Int, b: Int) = if (a / 13 == b / 13) a % 13 > b % 13 else a < 13
    private fun top(): IntArray? = table.reduceOrNull { x, y -> if (beats(y[1], x[1])) y else x }
    private fun legal(h: List<Int>): List<Int> {
        if (table.isEmpty()) return h; val s = table[0][1] / 13; val t = top()!![1]; val same = h.filter { it / 13 == s }
        if (same.isNotEmpty()) { val up = same.filter { beats(it, t) }; return up.ifEmpty { same } }
        val sp = h.filter { it < 13 && beats(it, t) }; return sp.ifEmpty { h }
    }
    private fun choose(i: Int): Int {
        val l = legal(hands[i]); val t = top(); val need = won[i] < bid[i]
        if (t == null) { val sure = l.filter { c -> c >= 13 && c % 13 == 12 }; if (sure.isNotEmpty()) return sure[0]; if (need && l.any { it == 12 }) return 12; return l.filter { it >= 13 }.ifEmpty { l }.minByOrNull { it % 13 }!! }
        val up = l.filter { beats(it, t[1]) }
        if (up.isEmpty()) return l.minByOrNull { (if (it < 13) 20 else 0) + it % 13 }!!
        return if (table.size == 3) up.minByOrNull { it % 13 + (if (it < 13) 0 else 1) }!! else up.maxByOrNull { if (it < 13) -(it % 13) else it % 13 }!!
    }
    private fun put(i: Int, c: Int) { hands[i].remove(c); table.add(intArrayOf(i, c)); turn = (i + 1) % 4; wait = if (table.size == 4) 1.1f else 0.55f; bump = i == 0 }
    private fun spot(k: Int): FloatArray { val n = hands[0].size; val row = if (n > 7) k / 7 else 0; val inRow = if (n > 7) (if (row == 0) 7 else n - 7) else n; val j = if (n > 7) k % 7 else k; return floatArrayOf(50f - inRow * 7f + j * 14f + 0.5f, 106f + row * 21f) }
    override fun tap(x: Float, y: Float) {
        if (phase == 0) { for (b in 1..8) { val bx = 14f + (b - 1) % 4 * 24; val by = 52f + (b - 1) / 4 * 20; if (hypot(x - bx, y - by) < 10) { bid[0] = b; phase = 1; wait = 0.5f; msg = "" } }; return }
        if (phase != 1 || turn != 0 || table.size == 4) return
        for (k in hands[0].indices.reversed()) { val s = spot(k); if (x in s[0]..s[0] + 13 && y in s[1]..s[1] + 20) { val c = hands[0][k]; if (c in legal(hands[0])) put(0, c) else shake = 0.3f; return } }
    }
    override fun step(dt: Float) {
        wait -= dt; if (wait > 0) return
        if (phase == 2) { round++; if (round > 5) { over = true; val b = (0..3).maxByOrNull { total[it] }!!; score = maxOf(0, (total[0] * 10).toInt()) + (if (b == 0) 200 else 0); verdict = if (b == 0) "You win the match" else "${NAMES[b]} wins the match" } else deal(); return }
        if (phase != 1) return
        if (table.size == 4) { val w = top()!![0]; won[w]++; table.clear(); lead = w; turn = w; if (w == 0) burst(50f, 78f, YELLOW, 10); if (hands[0].isEmpty()) { for (i in 0..3) total[i] += if (won[i] >= bid[i]) bid[i] + (won[i] - bid[i]) * 0.1f else -bid[i].toFloat(); phase = 2; wait = 3.5f; score = maxOf(0, (total[0] * 10).toInt()) }; return }
        if (turn != 0) put(turn, choose(turn))
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg); p.circle(50f, 60f, 36f, 0xFF541F2D.toInt())
        val at = arrayOf(floatArrayOf(50f, 98f), floatArrayOf(12f, 60f), floatArrayOf(50f, 18f), floatArrayOf(88f, 60f)); p.text("Round $round of 5", 4f, 8f, 4.4f, WHITE, -1)
        for (i in 0..3) { if (phase == 0 && i % 2 == 1) continue; val a = at[i]; p.text(NAMES[i], a[0], a[1] - 3, 4.6f, if (turn == i && phase == 1) YELLOW else WHITE); p.text(if (phase == 0 && i == 0) "" else "${won[i]} of ${bid[i]}", a[0], a[1] + 2.6f, 4.6f, 0xFFE9C6CD.toInt()) }
        val cs0 = arrayOf(floatArrayOf(43.5f, 68f), floatArrayOf(27f, 50f), floatArrayOf(43.5f, 32f), floatArrayOf(60f, 50f)); for ((i, c) in table) Cards.face(p, c / 13, R[c % 13], cs0[i][0], cs0[i][1], 13f, 20f)
        val l = if (phase == 1 && turn == 0 && table.size < 4) legal(hands[0]) else emptyList()
        for ((k, c) in hands[0].withIndex()) { val s = spot(k); Cards.face(p, c / 13, R[c % 13], s[0], s[1] - if (c in l) 1.5f else 0f, 13f, 20f, c in l); if (phase == 1 && turn == 0 && c !in l) p.rect(s[0], s[1], 13f, 20f, 0x77000000, 1.6f) }
        if (phase == 0) { p.text(msg, 50f, 38f, 6f, WHITE); for (b in 1..8) { val bx = 14f + (b - 1) % 4 * 24; val by = 52f + (b - 1) / 4 * 20; p.circle(bx, by, 8f, WHITE); p.text("$b", bx, by, 8f, INK) } }
        if (phase == 2) { p.rect(16f, 34f, 68f, 50f, WHITE, 4f); for (i in 0..3) { p.text(NAMES[i], 22f, 43f + i * 10, 5.6f, INK, -1); p.text("${won[i]} of ${bid[i]}", 56f, 43f + i * 10, 5f, GREY); p.text("%.1f".format(total[i]), 78f, 43f + i * 10, 5.6f, INK, 1) } }
    }
}
