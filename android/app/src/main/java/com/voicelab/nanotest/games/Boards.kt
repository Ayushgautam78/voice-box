package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sign

/** The rules of chess. White pieces are positive: 1 pawn, 2 knight, 3 bishop, 4 rook, 5 queen, 6 king. Square 0 is a8. */
class ChessRules {
    val b = IntArray(64)
    var white = true
    /** Castling still allowed: 1 K, 2 Q, 4 k, 8 q. */
    var castle = 15
    var ep = -1
    init { val back = intArrayOf(4, 2, 3, 5, 6, 3, 2, 4); for (i in 0..7) { b[i] = -back[i]; b[8 + i] = -1; b[48 + i] = 1; b[56 + i] = back[i] } }
    fun copy() = ChessRules().also { o -> b.copyInto(o.b); o.white = white; o.castle = castle; o.ep = ep }

    fun attacked(s: Int, byWhite: Boolean): Boolean {
        val r = s / 8; val c = s % 8; val g = if (byWhite) 1 else -1
        for (dc in intArrayOf(-1, 1)) { val rr = r + g; if (rr in 0..7 && c + dc in 0..7 && b[rr * 8 + c + dc] == g) return true }
        for (k in 0..7) { val rr = r + KN[k * 2]; val cc = c + KN[k * 2 + 1]; if (rr in 0..7 && cc in 0..7 && b[rr * 8 + cc] == 2 * g) return true }
        for (k in 0..7) { var rr = r + D[k * 2]; var cc = c + D[k * 2 + 1]; var n = 0; while (rr in 0..7 && cc in 0..7) { val p = b[rr * 8 + cc]; n++; if (p != 0) { val q = p * g; if (q == 5 || (q == 6 && n == 1) || (q == 4 && k < 4) || (q == 3 && k >= 4)) return true; break }; rr += D[k * 2]; cc += D[k * 2 + 1] } }
        return false
    }
    fun king(w: Boolean) = b.indexOf(if (w) 6 else -6)
    fun inCheck(w: Boolean = white) = king(w).let { it >= 0 && attacked(it, !w) }

    /** Moves as from + to * 64 + promotion * 4096. */
    fun moves(captures: Boolean = false): List<Int> {
        val out = ArrayList<Int>(48); val g = if (white) 1 else -1
        for (s in 0..63) { val p = b[s] * g; if (p <= 0) continue; val r = s / 8; val c = s % 8
            fun put(t: Int) { out.add(s + t * 64) }
            when (p) {
                1 -> { fun pawn(t: Int) { if (t / 8 == 0 || t / 8 == 7) { out.add(s + t * 64 + 5 * 4096); if (!captures) for (q in 2..4) out.add(s + t * 64 + q * 4096) } else put(t) }
                    val f = s - 8 * g; if (f in 0..63 && b[f] == 0) { if (!captures || f / 8 == 0 || f / 8 == 7) pawn(f); if (!captures && r == (if (white) 6 else 1) && b[f - 8 * g] == 0) put(f - 8 * g) }
                    for (dc in intArrayOf(-1, 1)) if (c + dc in 0..7 && f in 0..63) { val t = f + dc; if (b[t] * g < 0 || (t == ep && b[t] == 0)) pawn(t) } }
                2, 6 -> { val m = if (p == 2) KN else D; for (k in 0..7) { val rr = r + m[k * 2]; val cc = c + m[k * 2 + 1]; if (rr in 0..7 && cc in 0..7) { val q = b[rr * 8 + cc] * g; if (q < 0 || (q == 0 && !captures)) put(rr * 8 + cc) } }
                    if (p == 6 && !captures && !inCheck()) { val h = if (white) 56 else 0; val bits = if (white) castle else castle shr 2
                        if (bits and 1 != 0 && b[h + 5] == 0 && b[h + 6] == 0 && b[h + 7] == 4 * g && !attacked(h + 5, !white)) put(h + 6)
                        if (bits and 2 != 0 && b[h + 1] == 0 && b[h + 2] == 0 && b[h + 3] == 0 && b[h] == 4 * g && !attacked(h + 3, !white)) put(h + 2) } }
                else -> for (k in (if (p == 3) 4..7 else if (p == 4) 0..3 else 0..7)) { var rr = r + D[k * 2]; var cc = c + D[k * 2 + 1]; while (rr in 0..7 && cc in 0..7) { val q = b[rr * 8 + cc] * g; if (q < 0 || (q == 0 && !captures)) put(rr * 8 + cc); if (q != 0) break; rr += D[k * 2]; cc += D[k * 2 + 1] } }
            } }
        return out
    }

    fun play(m: Int): ChessRules {
        val o = copy(); val f = m and 63; val t = m shr 6 and 63; val pr = m shr 12; val g = if (white) 1 else -1; val p = b[f]
        o.b[t] = if (pr > 0) pr * g else p; o.b[f] = 0; o.ep = -1
        if (abs(p) == 1) { if (t == ep && b[t] == 0 && f % 8 != t % 8) o.b[t + 8 * g] = 0; if (abs(t - f) == 16) o.ep = (f + t) / 2 }
        if (abs(p) == 6 && abs(t - f) == 2) { if (t > f) { o.b[t - 1] = o.b[t + 1]; o.b[t + 1] = 0 } else { o.b[t + 1] = o.b[t - 2]; o.b[t - 2] = 0 } }
        for (s in intArrayOf(f, t)) when (s) { 60 -> o.castle = o.castle and 12; 4 -> o.castle = o.castle and 3; 63 -> o.castle = o.castle and 14; 56 -> o.castle = o.castle and 13; 7 -> o.castle = o.castle and 11; 0 -> o.castle = o.castle and 7 }
        o.white = !white
        return o
    }
    fun legal() = moves().filter { !play(it).inCheck(white) }

    /** From the side to move. */
    fun eval(): Int {
        var s = 0; var q = 0
        for (i in 0..63) if (abs(b[i]) in 2..5) q += V[abs(b[i])]
        for (i in 0..63) { val p = b[i]; if (p == 0) continue; val a = abs(p); val r = if (p > 0) 7 - i / 8 else i / 8; val c = i % 8; val mid = 6 - (abs(2 * c - 7) + abs(2 * r - 7)) / 2
            val pos = when (a) { 1 -> r * r * 2 + (if (c in 2..5) r * 3 else 0); 2 -> mid * 8 - 14; 3 -> mid * 4; 4 -> (if (r == 6) 18 else 0) + mid; 5 -> mid * 2; else -> if (q > 2600) (if (r == 0) (if (c == 6 || c == 2) 36 else if (c == 4) 8 else 0) else -22 * r) else mid * 8 }
            s += (V[a] + pos) * sign(p.toFloat()).toInt() }
        return if (white) s else -s
    }
    companion object { val D = intArrayOf(-1, 0, 1, 0, 0, -1, 0, 1, -1, -1, -1, 1, 1, -1, 1, 1); val KN = intArrayOf(-2, -1, -2, 1, -1, -2, -1, 2, 1, -2, 1, 2, 2, -1, 2, 1); val V = intArrayOf(0, 100, 320, 330, 500, 900, 20000) }
}

class ChessMind(private val rnd: java.util.Random, private val room: Int) {
    private var n = 0
    private fun order(g: ChessRules, l: List<Int>) = l.sortedByDescending { m -> val v = abs(g.b[m shr 6 and 63]); (if (v > 0) ChessRules.V[v] * 10 - ChessRules.V[abs(g.b[m and 63])] / 10 else 0) + (m shr 12) * 100 }
    private fun quiet(g: ChessRules, a0: Int, b: Int, left: Int): Int { n++; var a = maxOf(a0, g.eval()); if (a >= b || left == 0) return a; for (m in order(g, g.moves(true))) { if (abs(g.b[m shr 6 and 63]) == 6) return 30000; val s = -quiet(g.play(m), -b, -a, left - 1); if (s >= b) return s; if (s > a) a = s }; return a }
    private fun search(g: ChessRules, d: Int, a0: Int, b: Int): Int {
        if (g.king(g.white) < 0) return -30000 - d
        if (d <= 0 || n > room) return quiet(g, a0, b, 4)
        n++; var a = a0; var any = false; var best = -40000
        for (m in order(g, g.moves())) { val q = g.play(m); if (q.inCheck(g.white)) continue; any = true; val s = -search(q, d - 1, -b, -a); if (s > best) best = s; if (s > a) a = s; if (a >= b) return a }
        return if (any) best else if (g.inCheck()) -29000 - d else 0
    }
    fun pick(g: ChessRules, depth: Int, slip: Float): Int? {
        n = 0; val l = order(g, g.legal()); if (l.isEmpty()) return null
        if (rnd.nextFloat() < slip) return l[rnd.nextInt(l.size)]
        var best = l[0]; var top = -99999
        for (m in l) { val s = -search(g.play(m), depth - 1, -99999, -top + 12) + rnd.nextInt(12); if (s > top) { top = s; best = m } }
        return best
    }
}

/** Chess against the computer, which gets stronger each time it is beaten. */
class Chess : Game(0xFF2B2A33.toInt(), "You are white. Tap a piece, then where it goes. The computer gets stronger every time you win") {
    private var g = ChessRules()
    private var level = 1
    private var sel = -1
    private var can = emptyList<Int>()
    private var last = -1
    private var wait = 0f
    private var end = 0f
    private var endText = ""
    private var won = false
    private val taken = ArrayList<Int>()
    private val seen = HashMap<String, Int>()
    private val grid = Grid(8, 8, 2f, 27f, 12f)
    private var slide = 0f
    @Volatile private var reply: Int? = null
    @Volatile private var thinking = false

    override fun startAt(n: Int) { level = n.coerceIn(1, 6) }

    private fun fresh() { g = ChessRules(); sel = -1; can = emptyList(); last = -1; taken.clear(); seen.clear(); end = 0f; reply = null; thinking = false }

    private fun make(m: Int) {
        val t = m shr 6 and 63; if (g.b[t] != 0) { taken.add(g.b[t]); if (g.white) add(ChessRules.V[abs(g.b[t])] / 10, grid.cx(t % 8), grid.cy(t / 8), YELLOW) }
        g = g.play(m); last = m; slide = 0.18f; bump = true
        val key = g.b.joinToString(",") + g.white; val times = (seen[key] ?: 0) + 1; seen[key] = times
        val none = g.legal().isEmpty(); val pieces = g.b.filter { it != 0 && abs(it) != 6 }
        if (none && g.inCheck()) { won = !g.white; endText = if (won) "Checkmate. You win" else "Checkmate"; end = 2.6f; if (won) { add(200 * level, 50f, 70f, YELLOW) } }
        else if (none || times >= 3 || pieces.isEmpty() || (pieces.size == 1 && abs(pieces[0]) in 2..3)) { won = false; endText = "A draw"; end = 2.6f; score += 50 }
    }

    override fun tap(x: Float, y: Float) {
        if (!g.white || end > 0) return
        val s = grid.at(x, y); if (s < 0) { sel = -1; can = emptyList(); return }
        val m = can.filter { it shr 6 and 63 == s }.maxOrNull()
        if (m != null) { sel = -1; can = emptyList(); make(m); wait = 0.45f; return }
        if (g.b[s] > 0) { sel = s; can = g.legal().filter { it and 63 == s } } else { sel = -1; can = emptyList() }
    }

    override fun step(dt: Float) {
        slide -= dt
        if (end > 0) { end -= dt; if (end <= 0) { if (won) { level = minOf(6, level + 1); reached = level; fresh() } else { over = true; verdict = endText } }; return }
        if (g.white) return
        wait -= dt; if (wait > 0) return
        if (!thinking) { thinking = true; val at = g; val lv = level; val seed = rnd.nextLong(); Thread { reply = ChessMind(java.util.Random(seed), 25000).pick(at, intArrayOf(1, 2, 2, 3, 3, 4)[lv - 1], floatArrayOf(0.35f, 0.22f, 0.08f, 0.04f, 0f, 0f)[lv - 1]) ?: -1 }.apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 }.start() }
        reply?.let { m -> reply = null; thinking = false; if (m >= 0 && !over) make(m) }
    }

    private fun piece(p: Pen, v: Int, x: Float, y: Float, s: Float) {
        val c1 = if (v > 0) 0xFFF7F0E1.toInt() else 0xFF26222B.toInt(); val o = if (v > 0) 0xFF6E5A46.toInt() else 0xFFBDA98C.toInt()
        fun body(c: Int, g: Float) {
            p.rect(x - s * 0.34f - g, y + s * 0.26f - g, s * 0.68f + 2 * g, s * 0.16f + 2 * g, c, s * 0.06f)
            when (abs(v)) {
                1 -> { p.poly(c, x - s * 0.2f - g, y + s * 0.28f, x - s * 0.08f - g, y - s * 0.04f, x + s * 0.08f + g, y - s * 0.04f, x + s * 0.2f + g, y + s * 0.28f); p.circle(x, y - s * 0.14f, s * 0.16f + g, c) }
                2 -> p.poly(c, x - s * 0.24f - g, y + s * 0.28f + g, x - s * 0.16f - g, y - s * 0.02f, x - s * 0.02f, y - s * 0.06f, x - s * 0.22f - g, y + s * 0.06f, x - s * 0.34f - g, y + s * 0.0f, x - s * 0.12f, y - s * 0.32f, x - s * 0.04f, y - s * 0.44f - g, x + s * 0.06f, y - s * 0.34f - g, x + s * 0.26f + g, y - s * 0.12f, x + s * 0.28f + g, y + s * 0.28f + g)
                3 -> { p.poly(c, x - s * 0.2f - g, y + s * 0.28f, x - s * 0.1f - g, y + s * 0.02f, x + s * 0.1f + g, y + s * 0.02f, x + s * 0.2f + g, y + s * 0.28f); p.poly(c, x - s * 0.18f - g, y - s * 0.02f, x, y - s * 0.38f - g, x + s * 0.18f + g, y - s * 0.02f, x, y + s * 0.1f + g); p.circle(x, y - s * 0.4f, s * 0.06f + g, c) }
                4 -> { p.rect(x - s * 0.2f - g, y - s * 0.16f, s * 0.4f + 2 * g, s * 0.46f, c); for (i in -1..1) p.rect(x + i * s * 0.2f - s * 0.07f - g, y - s * 0.36f - g, s * 0.14f + 2 * g, s * 0.16f + g, c); p.rect(x - s * 0.27f - g, y - s * 0.24f - g, s * 0.54f + 2 * g, s * 0.12f + 2 * g, c) }
                5 -> { p.poly(c, x - s * 0.24f - g, y + s * 0.28f + g, x - s * 0.36f - g, y - s * 0.24f, x - s * 0.16f, y - s * 0.02f, x, y - s * 0.34f - g, x + s * 0.16f, y - s * 0.02f, x + s * 0.36f + g, y - s * 0.24f, x + s * 0.24f + g, y + s * 0.28f + g); for (i in -1..1) p.circle(x + i * s * 0.36f, y - s * (if (i == 0) 0.38f else 0.28f), s * 0.07f + g, c) }
                else -> { p.poly(c, x - s * 0.2f - g, y + s * 0.28f + g, x - s * 0.34f - g, y - s * 0.12f, x - s * 0.1f, y - s * 0.2f, x, y - s * 0.06f, x + s * 0.1f, y - s * 0.2f, x + s * 0.34f + g, y - s * 0.12f, x + s * 0.2f + g, y + s * 0.28f + g); p.rect(x - s * 0.045f - g, y - s * 0.46f - g, s * 0.09f + 2 * g, s * 0.32f + g, c); p.rect(x - s * 0.13f - g, y - s * 0.39f - g, s * 0.26f + 2 * g, s * 0.09f + 2 * g, c) }
            }
        }
        body(o, s * 0.045f); body(c1, 0f)
        if (abs(v) == 2) p.circle(x - s * 0.06f, y - s * 0.2f, s * 0.035f, o)
    }

    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg)
        p.text("Level $level of 6", 3f, 9f, 5f, WHITE, -1); p.text(if (end > 0) endText else if (g.white) (if (g.inCheck()) "Check. Your move" else "Your move") else "Thinking", 97f, 9f, 5f, if (g.inCheck()) YELLOW else WHITE, 1)
        for ((i, v) in taken.filter { it < 0 }.withIndex()) piece(p, v, 5f + i * 6, 19.5f, 7f); for ((i, v) in taken.filter { it > 0 }.withIndex()) piece(p, v, 5f + i * 6, 131f, 7f)
        p.rect(0.4f, 25.4f, 99.2f, 99.2f, 0xFF5B3A26.toInt(), 1.6f)
        for (s in 0..63) { val x = grid.x + s % 8 * 12; val y = grid.y + s / 8 * 12; p.rect(x, y, 12f, 12f, if ((s / 8 + s % 8) % 2 == 0) 0xFFEBD8B4.toInt() else 0xFFAD7B4F.toInt()); if (last >= 0 && (s == last and 63 || s == (last shr 6 and 63))) p.rect(x, y, 12f, 12f, 0x66FFD34D); if (s == sel) p.rect(x, y, 12f, 12f, 0x8840C070.toInt()) }
        if (g.inCheck()) { val k = g.king(g.white); p.circle(grid.cx(k % 8), grid.cy(k / 8), 6f, 0x88F0473E.toInt()) }
        for (s in 0..63) if (g.b[s] != 0) { var x = grid.cx(s % 8); var y = grid.cy(s / 8); if (slide > 0 && last >= 0 && s == (last shr 6 and 63)) { val f = last and 63; val q = slide / 0.18f; x += (grid.cx(f % 8) - x) * q; y += (grid.cy(f / 8) - y) * q }; piece(p, g.b[s], x, y, 11f) }
        for (m in can) { val t = m shr 6 and 63; if (g.b[t] != 0) p.ring(grid.cx(t % 8), grid.cy(t / 8), 5.2f, 0xCC2FB573.toInt(), 0.9f) else p.circle(grid.cx(t % 8), grid.cy(t / 8), 1.7f, 0xCC2FB573.toInt()) }
    }
}

/** A carrom board against the computer. You play white; the queen must be covered. */
class Carrom : Game(0xFF3A2418.toInt(), "Slide the striker along your line, pull back from it to aim, let go to strike") {
    private class Disc(@JvmField var x: Float, @JvmField var y: Float, @JvmField val k: Int) { @JvmField var vx = 0f; @JvmField var vy = 0f; @JvmField var inPocket = false; val r get() = if (k == 3) 3.3f else 2.6f; val m get() = if (k == 3) 1.6f else 1f }
    private val L = 7f
    private val R = 93f
    private val TT = 28f
    private val BB = 114f
    private val PR = 4.6f
    private var discs = ArrayList<Disc>()
    private var striker = Disc(50f, 99f, 3)
    private var mine = true
    private var moving = false
    private var aiming = false
    private var ax = 0f
    private var ay = 0f
    private var think = 0f
    private var potted = ArrayList<Disc>()
    private var level = 1
    private var queen = 0
    private var owed = false
    private var end = 0f
    private var note = "Your turn"
    private var myScore = 0
    private var itScore = 0

    init { rack() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 8) }

    private fun rack() {
        discs.clear(); val cx = 50f; val cy = 71f; discs.add(Disc(cx, cy, 2))
        for (i in 0 until 6) discs.add(Disc(cx + cs(i * pi / 3) * 5.25f, cy + sn(i * pi / 3) * 5.25f, i % 2))
        for (i in 0 until 12) { val a = i * pi / 6 + pi / 12; val d = if (i % 2 == 0) 10.3f else 10.3f; discs.add(Disc(cx + cs(a) * d, cy + sn(a) * d, if (i % 4 < 2) 0 else 1)) }
        while (discs.count { it.k == 0 } > 9) discs.remove(discs.last { it.k == 0 }); while (discs.count { it.k == 1 } > 9) discs.remove(discs.last { it.k == 1 })
        queen = 0; owed = false; mine = true; home()
    }
    private fun base(me: Boolean) = if (me) 101f else 41f
    private fun home() { striker = Disc(50f, base(mine), 3); moving = false; aiming = false; think = 0.9f; note = if (mine) "Your turn" else "Computer" }
    private fun count(k: Int) = discs.count { it.k == k && !it.inPocket }

    private fun hop(list: List<Disc>, dt: Float, live: Boolean): Boolean {
        var any = false
        for (d in list) if (!d.inPocket) {
            d.x += d.vx * dt; d.y += d.vy * dt; val v = hypot(d.vx, d.vy); if (v > 0.4f) { val q = maxOf(0f, v - 46 * dt) / v; d.vx *= q; d.vy *= q; any = true } else { d.vx = 0f; d.vy = 0f }
            for (px in floatArrayOf(L + 2, R - 2)) for (py in floatArrayOf(TT + 2, BB - 2)) if (hypot(d.x - px, d.y - py) < PR) { d.inPocket = true; d.vx = 0f; d.vy = 0f; if (live) { potted.add(d); burst(px, py, if (d.k == 3) RED else YELLOW, 8, 25f); bump = true } }
            if (d.inPocket) continue
            if (d.x < L + d.r) { d.x = L + d.r; d.vx = abs(d.vx) * 0.78f }; if (d.x > R - d.r) { d.x = R - d.r; d.vx = -abs(d.vx) * 0.78f }; if (d.y < TT + d.r) { d.y = TT + d.r; d.vy = abs(d.vy) * 0.78f }; if (d.y > BB - d.r) { d.y = BB - d.r; d.vy = -abs(d.vy) * 0.78f }
        }
        for (i in list.indices) { val a = list[i]; if (a.inPocket) continue; for (j in i + 1 until list.size) { val b = list[j]; if (b.inPocket) continue; val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy); val m = a.r + b.r; if (d < m && d > 0.001f) { val nx = dx / d; val ny = dy / d; val o = (m - d) / (a.m + b.m); a.x -= nx * o * b.m; a.y -= ny * o * b.m; b.x += nx * o * a.m; b.y += ny * o * a.m; val rv = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny; if (rv < 0) { val imp = -1.9f * rv / (1 / a.m + 1 / b.m); a.vx -= imp * nx / a.m; a.vy -= imp * ny / a.m; b.vx += imp * nx / b.m; b.vy += imp * ny / b.m } } } }
        return any
    }

    private fun strike(vx: Float, vy: Float) { striker.vx = vx; striker.vy = vy; moving = true; potted.clear(); note = "" }

    override fun down(x: Float, y: Float) { if (!mine || moving || end > 0) return; aiming = hypot(x - striker.x, y - striker.y) < 9; ax = x; ay = y; if (!aiming && abs(y - striker.y) < 22) slide(x) }
    private fun slide(x: Float) { striker.x = x.coerceIn(20f, 80f) }
    override fun move(x: Float, y: Float) { if (!mine || moving || end > 0) return; if (aiming) { ax = x; ay = y } else if (abs(y - striker.y) < 26) slide(x) }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) {
        if (!mine || moving || end > 0 || !aiming) return
        aiming = false; val px = striker.x - x; val py = striker.y - y; val d = hypot(px, py); if (d < 6) return
        val v = minOf(1f, d / 34) * 175; strike(px / d * v, py / d * v)
    }

    private fun shot(): FloatArray {
        var best = floatArrayOf(50f, 0f, 120f); var top = -999f; val own = discs.filter { !it.inPocket && (it.k == 1 || (it.k == 2 && count(1) < 9)) }
        val tries = ArrayList<FloatArray>()
        for (d in own) for (px in floatArrayOf(L + 2, R - 2)) for (py in floatArrayOf(TT + 2, BB - 2)) for (sx in floatArrayOf(24f, 37f, 50f, 63f, 76f)) {
            val a = hypot(px - d.x, py - d.y); if (a < 1) continue; val gx = d.x - (px - d.x) / a * (d.r + 3.3f); val gy = d.y - (py - d.y) / a * (d.r + 3.3f)
            val q = hypot(gx - sx, gy - base(false)); if (q < 1) continue; val cut = ((gx - sx) * (px - d.x) + (gy - base(false)) * (py - d.y)) / (q * a); if (cut > 0.35f) tries.add(floatArrayOf(sx, (gx - sx) / q, (gy - base(false)) / q, 60 + (q + a) * 1.0f, cut))
        }
        tries.sortByDescending { it[4] }
        for (t in tries.take(10 + level * 5)) {
            val sim = discs.filter { !it.inPocket }.map { Disc(it.x, it.y, it.k) } + Disc(t[0], base(false), 3).also { it.vx = t[1] * t[3]; it.vy = t[2] * t[3] }
            var n = 0; while (n++ < 160 && hop(sim, 0.016f, false)) {}
            var s = 0f; for (d in sim) if (d.inPocket) s += when (d.k) { 1 -> 10f; 2 -> 12f; 3 -> -16f; else -> -7f }; s += t[4]
            if (s > top) { top = s; best = floatArrayOf(t[0], t[1] * t[3], t[2] * t[3]) }
        }
        val e = (0.10f - level * 0.011f).coerceAtLeast(0.01f); val k = r(-e, e); val c = cs(k); val s = sn(k)
        return floatArrayOf(best[0], best[1] * c - best[2] * s, best[1] * s + best[2] * c)
    }

    private fun settle() {
        val me = if (mine) 0 else 1; val own = potted.count { it.k == me }; val other = potted.count { it.k == 1 - me }; val foul = potted.any { it.k == 3 }; val q = potted.any { it.k == 2 }
        var again = own > 0 && !foul
        if (mine && own > 0) add(own * 20, 50f, 60f, YELLOW)
        fun back(k: Int) { discs.lastOrNull { it.k == k && it.inPocket }?.let { it.inPocket = false; var a = 0f; it.x = 50f; it.y = 71f; while (discs.any { o -> o !== it && !o.inPocket && hypot(o.x - it.x, o.y - it.y) < 5.4f } && a < 30) { a += 0.7f; it.x = 50 + cs(a) * a * 0.8f; it.y = 71 + sn(a) * a * 0.8f } } }
        if (foul) { back(me); note = "Foul" }
        if (owed && !q) { owed = false; if (own > 0 && !foul) { queen = me + 1; if (mine) add(50, 50f, 50f, YELLOW); say("QUEEN COVERED", 50f, 52f) } else { back(2); say("QUEEN BACK", 50f, 52f) } }
        if (q) { if (own > 0 && !foul) { queen = me + 1; if (mine) add(50, 50f, 50f, YELLOW); say("QUEEN", 50f, 52f) } else if (foul) back(2) else { owed = true; again = true } }
        for (k in 0..1) if (count(k) == 0 && count(2) > 0 && !owed) { back(k) } // the queen must go before the last coin
        if (count(0) == 0 || count(1) == 0) { val win = count(0) == 0; end = 2.4f; if (win) { val pts = count(1) + (if (queen == 1) 3 else 0); myScore += pts; add(100 + pts * 10, 50f, 60f, YELLOW); note = "You win the board" } else { itScore++; note = "Computer wins" }; return }
        if (!again) mine = !mine
        home(); if (owed) note = "Cover the queen"
    }

    override fun step(dt: Float) {
        if (end > 0) { end -= dt; if (end <= 0) { if (count(0) == 0) { level = minOf(8, level + 1); reached = level; rack() } else { over = true; verdict = note } }; return }
        if (moving) { val all = discs + striker; var go = false; repeat(4) { go = hop(all, dt / 4, true) }; if (!go) settle(); return }
        if (!mine) { think -= dt; if (think <= 0) { val s = shot(); striker.x = s[0]; if (hypot(s[1], s[2]) < 5) strike(r(-30f, 30f), 130f) else strike(s[1], s[2]) } }
    }

    private fun coin(p: Pen, d: Disc) {
        p.circle(d.x + 0.4f, d.y + 0.6f, d.r, 0x55000000)
        when (d.k) { 0 -> { p.circle(d.x, d.y, d.r, 0xFFF3E6C8.toInt()); p.ring(d.x, d.y, d.r * 0.62f, 0xFFCFB98C.toInt(), 0.4f); p.circle(d.x, d.y, 0.6f, 0xFFCFB98C.toInt()) }; 1 -> { p.circle(d.x, d.y, d.r, 0xFF2A2320.toInt()); p.ring(d.x, d.y, d.r * 0.62f, 0xFF5E5048.toInt(), 0.4f); p.circle(d.x, d.y, 0.6f, 0xFF5E5048.toInt()) }; 2 -> { p.circle(d.x, d.y, d.r, 0xFFD6283B.toInt()); p.ring(d.x, d.y, d.r * 0.6f, 0xFFFF8A94.toInt(), 0.4f) }; else -> { p.circle(d.x, d.y, d.r, 0xFF2E6BFF.toInt()); p.circle(d.x, d.y, d.r * 0.72f, 0xFFEAF0FF.toInt()); p.circle(d.x, d.y, d.r * 0.3f, 0xFF2E6BFF.toInt()) } }
    }

    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg); p.rect(0f, 21f, 100f, 100f, 0xFF5A2E18.toInt(), 4f); p.rect(1.4f, 22.4f, 97.2f, 97.2f, 0xFF6F3B20.toInt(), 3f); p.rect(L, TT, R - L, BB - TT, 0xFFE9C58C.toInt())
        for (px in floatArrayOf(L + 2, R - 2)) for (py in floatArrayOf(TT + 2, BB - 2)) { p.circle(px, py, PR, 0xFF1A0F0A.toInt()); p.ring(px, py, PR, 0xFF8A5A30.toInt(), 0.6f) }
        for (y in floatArrayOf(base(true), base(false))) { p.line(20f, y - 2.4f, 80f, y - 2.4f, 0xFF7A3B1E.toInt(), 0.4f); p.line(20f, y + 2.4f, 80f, y + 2.4f, 0xFF7A3B1E.toInt(), 0.4f); p.circle(20f, y, 2.4f, 0xFFD6283B.toInt()); p.circle(80f, y, 2.4f, 0xFFD6283B.toInt()) }
        for (x in floatArrayOf(20f, 80f)) { p.line(x - 2.4f, 47f, x - 2.4f, 95f, 0xFF7A3B1E.toInt(), 0.4f); p.line(x + 2.4f, 47f, x + 2.4f, 95f, 0xFF7A3B1E.toInt(), 0.4f) }
        p.ring(50f, 71f, 14f, 0xFF7A3B1E.toInt(), 0.5f); p.ring(50f, 71f, 2.8f, 0xFFD6283B.toInt(), 0.5f); for (i in 0..7) { val a = i * pi / 4; p.line(50 + cs(a) * 3, 71 + sn(a) * 3, 50 + cs(a) * 13, 71 + sn(a) * 13, 0x44D6283B, 0.5f) }
        for (d in discs) if (!d.inPocket) coin(p, d)
        if (!striker.inPocket) coin(p, striker)
        if (aiming) { val px = striker.x - ax; val py = striker.y - ay; val d = hypot(px, py); if (d > 6) { val f = minOf(1f, d / 34); for (i in 1..9) { val q = i * 6.5f * f + 2; p.circle(striker.x + px / d * q, striker.y + py / d * q, 0.8f, 0xCCFFFFFF.toInt()) }; p.ring(striker.x, striker.y, 5f, if (f > 0.8f) RED else GREEN, 0.8f); Scene.bar(p, 35f, 124f, 30f, f, if (f > 0.8f) RED else GREEN) } }
        p.text("Level $level", 3f, 8f, 5f, WHITE, -1); p.text(note, 97f, 8f, 5f, WHITE, 1)
        for (i in 0 until 9) { p.circle(6f + i * 4.6f, 15.5f, 1.8f, if (i < 9 - count(0)) 0xFFF3E6C8.toInt() else 0x33FFFFFF); p.circle(57f + i * 4.6f, 15.5f, 1.8f, if (i < 9 - count(1)) 0xFF8D7F74.toInt() else 0x33000000) }
        if (queen > 0) p.circle(if (queen == 1) 48f else 52.5f, 15.5f, 1.8f, 0xFFD6283B.toInt())
    }
}
