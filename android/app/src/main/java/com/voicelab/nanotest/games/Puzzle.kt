package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class Merge2048 : Game(0xFFF6EFE6.toInt(), "Swipe to slide. Equal tiles join.") {
    private val g = Grid(4, 4, 6f, 32f, 22f); private var b = IntArray(16); private val pop = FloatArray(16)
    private val cols = intArrayOf(0xFFEADFCF.toInt(), 0xFFFFE3A3.toInt(), 0xFFFFC93C.toInt(), 0xFFFFA23C.toInt(), 0xFFFF7A2F.toInt(), 0xFFF0473E.toInt(), 0xFFF25C9A.toInt(), 0xFF7A4FE0.toInt(), 0xFF3D6BFF.toInt(), 0xFF1FA7A0.toInt(), 0xFF2FB573.toInt(), 0xFF18233F.toInt())
    init { spawn(); spawn() }
    private fun spawn() { val f = b.indices.filter { b[it] == 0 }; if (f.isNotEmpty()) { val i = f[ri(f.size)]; b[i] = if (chance(0.9f)) 1 else 2; pop[i] = 1f } }
    private fun slide(sx: Int, sy: Int, t: IntArray, gain: IntArray? = null): IntArray { val o = IntArray(16); for (l in 0..3) { val idx = (0..3).map { k -> val q = if (sx + sy > 0) 3 - k else k; if (sx != 0) l * 4 + q else q * 4 + l }; val v = idx.map { t[it] }.filter { it > 0 }.toMutableList(); var i = 0; while (i < v.size - 1) { if (v[i] == v[i + 1]) { v[i]++; v.removeAt(i + 1); gain?.let { it[0] += 1 shl v[i] } }; i++ }; for ((k, x) in v.withIndex()) o[idx[k]] = x }; return o }
    override fun swipe(sx: Int, sy: Int) { val gain = intArrayOf(0); val n = slide(sx, sy, b, gain); if (n.contentEquals(b)) return; b = n; if (gain[0] > 0) { add(gain[0], 50f, 24f, INK); bump = true }; spawn(); if (listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).all { slide(it.first, it.second, b).contentEquals(b) }) over = true }
    override fun step(dt: Float) { for (i in pop.indices) pop[i] = max(0f, pop[i] - dt * 7) }
    override fun paint(p: Pen) { p.rect(3f, 29f, 94f, 94f, 0xFFD9CBB8.toInt(), 5f); for (i in 0..15) { val x = g.cx(i % 4); val y = g.cy(i / 4); p.rect(x - 10, y - 10, 20f, 20f, 0xFFE7DBCA.toInt(), 3f); if (b[i] > 0) { val s = 10 * (1 - pop[i] * 0.5f); p.rect(x - s, y - s, s * 2, s * 2, cols[min(b[i], 11)], 3f); val t = "${1 shl b[i]}"; p.text(t, x, y, if (t.length > 3) 6f else if (t.length > 2) 7.6f else 9.5f, if (b[i] < 5) INK else WHITE) } } }
}

class MemoryPairs : Game(0xFFE4ECFF.toInt(), "Find the pairs before the time runs out.") {
    private val g = Grid(4, 5, 4f, 22f, 23f); private var v = IntArray(20); private val up = FloatArray(20); private val open = ArrayList<Int>(); private val done = BooleanArray(20); private var wait = 0f
    init { left = 60f; deal() }
    private fun deal() { v = (0..19).map { it / 2 }.shuffled(rnd).toIntArray(); done.fill(false); open.clear() }
    override fun tap(x: Float, y: Float) { val i = g.at(x, y); if (i < 0 || done[i] || i in open || wait > 0) return; open.add(i); if (open.size == 2) wait = if (v[open[0]] == v[open[1]]) 0.35f else 0.75f }
    override fun step(dt: Float) { for (i in up.indices) up[i] += ((if (done[i] || i in open) 1f else 0f) - up[i]) * min(1f, dt * 12); if (wait > 0) { wait -= dt; if (wait <= 0) { if (v[open[0]] == v[open[1]]) { for (i in open) { done[i] = true; burst(g.cx(i % 4), g.cy(i / 4), BRIGHT[v[i] % 6], 6) }; add(1, 50f, 14f, INK); bump = true; if (done.all { it }) { add(10, 50f, 80f, GREEN); left += 25; deal() } }; open.clear() } } }
    private fun face(p: Pen, k: Int, x: Float, y: Float) { val c = BRIGHT[k % 6]; when (k) { 0 -> p.circle(x, y, 6f, c); 1 -> p.rect(x - 5.5f, y - 5.5f, 11f, 11f, c, 1f); 2 -> p.poly(c, x, y - 7, x + 7, y + 5, x - 7, y + 5); 3 -> { p.rect(x - 2, y - 7, 4f, 14f, c, 1f); p.rect(x - 7, y - 2, 14f, 4f, c, 1f) } 4 -> p.poly(c, x, y - 7, x + 6, y, x, y + 7, x - 6, y); 5 -> p.ring(x, y, 5f, c, 3f); 6 -> { p.circle(x - 3, y - 2, 4f, RED); p.circle(x + 3, y - 2, 4f, RED); p.poly(RED, x - 6.8f, y, x + 6.8f, y, x, y + 7) } 7 -> for (i in 0..2) p.circle(x + (i - 1) * 5f, y + abs(i - 1) * 4f - 2, 3f, c); 8 -> { p.circle(x, y, 6f, YELLOW); p.circle(x + 3, y - 2, 5f, WHITE) } else -> { p.line(x - 5, y - 5, x + 5, y + 5, c, 3f); p.line(x + 5, y - 5, x - 5, y + 5, c, 3f) } } }
    override fun paint(p: Pen) { for (i in 0..19) { val x = g.cx(i % 4); val y = g.cy(i / 4); val s = abs(up[i] - 0.5f) * 2 * 10; if (up[i] > 0.5f) { p.rect(x - s, y - 10, s * 2, 20f, WHITE, 3f); if (s > 7) face(p, v[i], x, y) } else { p.rect(x - s, y - 10, s * 2, 20f, BLUE, 3f); p.ring(x, y, s * 0.4f, 0x55FFFFFF, 1f) } } }
}

class Echo : Game(0xFF20232E.toInt(), "Watch, then repeat the colours.") {
    private val seq = ArrayList<Int>(); private var show = 0; private var t = 0.6f; private var at = 0; private var lit = -1; private var litT = 0f; private val cols = intArrayOf(RED, BLUE, GREEN, YELLOW); private val dim = intArrayOf(0xFF7A2A26.toInt(), 0xFF24386F.toInt(), 0xFF1D5B3E.toInt(), 0xFF7D6420.toInt())
    init { seq.add(ri(4)) }
    override fun down(x: Float, y: Float) { if (show < seq.size || t > 0) return; if (y < 27 || y > 123) return; val i = (if (x > 50) 1 else 0) + (if (y > 75) 2 else 0); lit = i; litT = 0.25f; bump = true; if (i != seq[at]) { over = true; shake = 1f; return }; at++; if (at == seq.size) { add(1, 50f, 75f); seq.add(ri(4)); show = 0; at = 0; t = 0.9f } }
    override fun step(dt: Float) { litT -= dt; if (litT <= 0) lit = -1; if (show < seq.size) { t -= dt; if (t <= 0) { lit = seq[show]; val s = (0.5f - seq.size * 0.02f).coerceAtLeast(0.22f); litT = s; t = s + 0.14f; show++ } } else if (t > 0) t -= dt }
    override fun paint(p: Pen) { for (i in 0..3) p.rect(4f + i % 2 * 47, 28f + i / 2 * 48, 45f, 46f, if (lit == i) cols[i] else dim[i], 8f); p.circle(50f, 75f, 13f, 0xFF20232E.toInt()); p.text(if (show < seq.size || t > 0) "Watch" else "Go", 50f, 75f, 6f, WHITE) }
}

class Noughts : Game(0xFFFFF5E9.toInt(), "Get three in a row.") {
    private val g = Grid(3, 3, 8f, 34f, 28f); private var b = IntArray(9); private var wait = 0f; private var mine = true; private var round = 0; private var msg = ""; private var win: List<Int>? = null
    init { lives = 3 }
    private val lines = listOf(listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8), listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8), listOf(0, 4, 8), listOf(2, 4, 6))
    override fun tap(x: Float, y: Float) { val i = g.at(x, y); if (i >= 0 && b[i] == 0 && mine && wait <= 0) { b[i] = 1; bump = true; mine = false; wait = 0.4f; check() } }
    private fun line(p: Int) = lines.firstOrNull { l -> l.all { b[it] == p } }
    private fun check() { val w = line(1) ?: line(2); if (w != null || b.all { it > 0 }) { win = w; wait = 1.2f; if (w == null) { add(1, 50f, 24f, INK); msg = "Draw" } else if (b[w[0]] == 1) { add(3, 50f, 24f, GREEN); msg = "You win" } else { msg = "Lost"; hurt() } } }
    override fun step(dt: Float) { if (wait > 0) { wait -= dt; if (wait <= 0) { if (msg != "") { b = IntArray(9); msg = ""; win = null; round++; mine = round % 2 == 0; if (!mine) wait = 0.4f } else if (!mine) { ai(); mine = true; check() } } } }
    private fun ai() { val free = b.indices.filter { b[it] == 0 }; fun fin(p: Int) = free.firstOrNull { b[it] = p; val w = line(p) != null; b[it] = 0; w }
        val i = (if (chance(0.9f)) fin(2) else null) ?: (if (chance(0.75f + score * 0.01f)) fin(1) else null) ?: (if (b[4] == 0 && chance(0.6f)) 4 else free[ri(free.size)]); b[i] = 2 }
    override fun paint(p: Pen) { for (i in 0..8) { val x = g.cx(i % 3); val y = g.cy(i / 3); p.rect(x - 13, y - 13, 26f, 26f, if (win?.contains(i) == true) 0xFFFFE08A.toInt() else WHITE, 5f); if (b[i] == 1) { p.line(x - 7, y - 7, x + 7, y + 7, BLUE, 3.6f); p.line(x + 7, y - 7, x - 7, y + 7, BLUE, 3.6f) } else if (b[i] == 2) p.ring(x, y, 7.5f, RED, 3.6f) }; if (msg != "") p.text(msg, 50f, 132f, 9f, INK) }
}

class FourRow : Game(0xFFDCE9FF.toInt(), "Tap a column. Connect four.") {
    private val g = Grid(7, 6, 5f, 38f, 12.86f); private var b = IntArray(42); private var mine = true; private var wait = 0f; private var msg = ""; private var last = -1; private var drop = 0f; private var round = 0; private var win: List<Int>? = null
    init { lives = 3 }
    private fun row(c: Int) = (5 downTo 0).firstOrNull { b[it * 7 + c] == 0 }
    private fun four(p: Int): List<Int>? { for (r in 0..5) for (c in 0..6) for ((dr, dc) in listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)) { val l = (0..3).map { (r + dr * it) to (c + dc * it) }; if (l.all { it.first in 0..5 && it.second in 0..6 && b[it.first * 7 + it.second] == p }) return l.map { it.first * 7 + it.second } }; return null }
    private fun put(c: Int, p: Int) { val r = row(c) ?: return; b[r * 7 + c] = p; last = r * 7 + c; drop = 1f; val w = four(p); if (w != null || b.all { it > 0 }) { win = w; wait = 1.5f; if (w == null) { msg = "Draw"; add(1, 50f, 26f, INK) } else if (p == 1) { msg = "You win"; add(3, 50f, 26f, GREEN) } else { msg = "Lost"; hurt() } } else wait = 0.55f }
    override fun tap(x: Float, y: Float) { val c = ((x - 5) / 12.86f).toInt(); if (c in 0..6 && mine && wait <= 0 && row(c) != null) { bump = true; mine = false; put(c, 1) } }
    override fun step(dt: Float) { drop = max(0f, drop - dt * 4); if (wait > 0) { wait -= dt; if (wait <= 0) { if (msg != "") { b = IntArray(42); msg = ""; win = null; last = -1; round++; mine = round % 2 == 0; if (!mine) wait = 0.4f } else if (!mine) { mine = true; put(ai(), 2); if (msg == "") wait = 0f } } } }
    private fun ai(): Int { val ok = (0..6).filter { row(it) != null }; fun fin(p: Int, cs: List<Int> = ok) = cs.firstOrNull { c -> val r = row(c)!!; b[r * 7 + c] = p; val w = four(p) != null; b[r * 7 + c] = 0; w }
        fin(2)?.let { return it }; if (chance(0.92f)) fin(1)?.let { return it }
        val safe = ok.filter { c -> val r = row(c)!!; b[r * 7 + c] = 2; val bad = r > 0 && run { b[(r - 1) * 7 + c] = 1; val w = four(1) != null; b[(r - 1) * 7 + c] = 0; w }; b[r * 7 + c] = 0; !bad }.ifEmpty { ok }; return safe.minByOrNull { abs(it - 3) + ri(4) }!! }
    override fun paint(p: Pen) { p.rect(3f, 36f, 94f, 81f, BLUE, 5f); for (i in 0..41) { val x = g.cx(i % 7); val y = g.cy(i / 7); p.circle(x, y, 5.2f, 0xFF2746B0.toInt()); if (b[i] > 0) { val dy = if (i == last) -drop * drop * (y - 30) else 0f; p.circle(x, y + dy, 5.2f, if (b[i] == 1) YELLOW else RED); p.ring(x, y + dy, 3.4f, 0x33000000, 0.9f); if (win?.contains(i) == true) p.ring(x, y, 5.6f, WHITE, 1.2f) } }; p.text(if (msg != "") msg else if (mine) "Your turn" else "Thinking", 50f, 129f, 7.4f, INK) }
}

class Mines : Game(0xFFE8F0E4.toInt(), "Tap to open, hold to flag.") {
    private val n = 8; private val m = 10; private val g = Grid(n, m, 4f, 18f, 11.5f); private var bomb = BooleanArray(80); private var open = BooleanArray(80); private var flag = BooleanArray(80); private var first = true; private var t = 0f; private var used = false; private var level = 0; private var boom = -1
    init { deal() }
    private fun deal() { bomb = BooleanArray(80); open = BooleanArray(80); flag = BooleanArray(80); first = true; level++ }
    private fun near(i: Int) = (-1..1).flatMap { r -> (-1..1).map { c -> (i / n + r) to (i % n + c) } }.filter { it.first in 0 until m && it.second in 0 until n && it.first * n + it.second != i }.map { it.first * n + it.second }
    override fun down(x: Float, y: Float) { t = 0f; used = false }
    override fun tap(x: Float, y: Float) { if (used) return; val i = g.at(x, y); if (i < 0 || open[i] || flag[i]) return
        if (first) { first = false; val safe = near(i) + i; (0 until 80).filter { it !in safe }.shuffled(rnd).take(min(8 + level * 2, 18)).forEach { bomb[it] = true } }
        if (bomb[i]) { boom = i; over = true; shake = 1f; bump = true; burst(g.cx(i % n), g.cy(i / n), ORANGE, 30, 60f); return }
        val q = ArrayDeque(listOf(i)); while (q.isNotEmpty()) { val k = q.removeFirst(); if (open[k]) continue; open[k] = true; flag[k] = false; score++; if (near(k).none { bomb[it] }) q.addAll(near(k).filter { !open[it] }) }
        if ((0 until 80).all { open[it] || bomb[it] }) { add(30, 50f, 70f, GREEN); say("Cleared", 50f, 58f, GREEN); bump = true; deal() } }
    override fun step(dt: Float) { if (held && !used) { t += dt; if (t > 0.35f) { used = true; val i = g.at(px, py); if (i >= 0 && !open[i]) { flag[i] = !flag[i]; bump = true } } } }
    override fun paint(p: Pen) { for (i in 0 until 80) { val x = g.cx(i % n); val y = g.cy(i / n); if (open[i]) { p.rect(x - 5.4f, y - 5.4f, 10.8f, 10.8f, 0xFFD6E0D0.toInt(), 1.5f); val k = near(i).count { bomb[it] }; if (k > 0) p.text("$k", x, y, 6.6f, intArrayOf(BLUE, GREEN, RED, PURPLE, BROWN, TEAL, INK, INK)[k - 1]) } else { p.rect(x - 5.4f, y - 5.4f, 10.8f, 10.8f, if ((i % n + i / n) % 2 == 0) 0xFF6CBF6A.toInt() else 0xFF62B460.toInt(), 1.5f); if (flag[i]) { p.line(x - 1.5f, y - 3.5f, x - 1.5f, y + 3.5f, INK, 0.8f); p.poly(RED, x - 1.5f, y - 3.5f, x + 3.4f, y - 1.6f, x - 1.5f, y + 0.4f) } }; if (over && bomb[i]) { p.circle(x, y, 3.2f, if (i == boom) RED else INK); p.circle(x - 1, y - 1, 0.8f, WHITE) } }; p.text("${max(0, bomb.count { it } - flag.count { it })} mines", 50f, 140f, 5.4f, INK) }
}

class MatchThree : Game(0xFF2B2350.toInt(), "Swap two neighbours to line up three.") {
    private val n = 7; private val g = Grid(n, 8, 4f, 22f, 13.14f); private var b = IntArray(56); private val off = FloatArray(56); private var sel = -1; private var phase = 0f; private var combo = 0
    init { left = 60f; do { b = IntArray(56) { ri(6) } } while (runs().isNotEmpty()) }
    private fun runs(): Set<Int> { val s = HashSet<Int>(); for (i in 0 until 56) { val c = i % n; if (b[i] < 0) continue; if (c < n - 2 && b[i] == b[i + 1] && b[i] == b[i + 2]) s.addAll(listOf(i, i + 1, i + 2)); if (i + 2 * n < 56 && b[i] == b[i + n] && b[i] == b[i + 2 * n]) s.addAll(listOf(i, i + n, i + 2 * n)) }; return s }
    private fun swap(a: Int, c: Int) { if (phase > 0) return; val t = b[a]; b[a] = b[c]; b[c] = t; if (runs().isEmpty()) { b[c] = b[a]; b[a] = t; shake = 0.3f } else { phase = 0.15f; combo = 0 }; sel = -1 }
    override fun down(x: Float, y: Float) { val i = g.at(x, y); if (i < 0) return; if (sel >= 0 && (abs(sel - i) == n || abs(sel - i) == 1 && sel / n == i / n)) swap(sel, i) else sel = i }
    override fun swipe(sx: Int, sy: Int) { val i = sel; if (i < 0) return; val c = i % n + sx; val r = i / n + sy; if (c in 0 until n && r in 0..7) swap(i, r * n + c) }
    override fun step(dt: Float) {
        for (i in off.indices) off[i] = max(0f, off[i] - dt * 70)
        if (phase > 0) { phase -= dt; if (phase <= 0) { val s = runs(); if (s.isNotEmpty()) { combo++; add(s.size * combo, g.cx(s.first() % n), g.cy(s.first() / n), YELLOW); bump = true; for (i in s) { burst(g.cx(i % n), g.cy(i / n), BRIGHT[b[i]], 4); b[i] = -1 }
            for (c in 0 until n) { val keep = (7 downTo 0).map { it * n + c }.filter { b[it] >= 0 }; val vals = keep.map { b[it] to it / n }; for (k in 0..7) { val i = (7 - k) * n + c; if (k < vals.size) { b[i] = vals[k].first; off[i] = max(off[i], (i / n - vals[k].second) * 13.14f) } else { b[i] = ri(6); off[i] = (8 - vals.size) * 13.14f } } }; phase = 0.32f } } }
        if (phase <= 0 && stuck()) { do { b.shuffleIn() } while (runs().isNotEmpty() || stuck()); say("Shuffle", 50f, 75f) }
    }
    private fun IntArray.shuffleIn() { for (i in indices) this[i] = ri(6) }
    private fun stuck(): Boolean { for (i in 0 until 56) for (j in intArrayOf(i + 1, i + n)) { if (j >= 56 || j == i + 1 && j % n == 0) continue; val t = b[i]; b[i] = b[j]; b[j] = t; val ok = runs().isNotEmpty(); b[j] = b[i]; b[i] = t; if (ok) return false }; return true }
    override fun paint(p: Pen) { p.rect(2f, 20f, 96f, 109f, 0xFF3A3168.toInt(), 5f); for (i in 0 until 56) { val x = g.cx(i % n); val y = g.cy(i / n) - off[i]; if (b[i] < 0 || y < 18) continue; if (i == sel) p.rect(x - 6.4f, y - 6.4f, 12.8f, 12.8f, 0x55FFFFFF, 3f); val c = BRIGHT[b[i]]; when (b[i]) { 0 -> p.rect(x - 4.6f, y - 4.6f, 9.2f, 9.2f, c, 2f); 1 -> p.circle(x, y, 5f, c); 2 -> p.poly(c, x, y - 5.6f, x + 5.4f, y + 4.4f, x - 5.4f, y + 4.4f); 3 -> p.poly(c, x, y - 6, x + 5, y, x, y + 6, x - 5, y); 4 -> p.poly(c, x - 3, y - 5, x + 3, y - 5, x + 5.6f, y, x + 3, y + 5, x - 3, y + 5, x - 5.6f, y); else -> { p.poly(c, x, y - 6, x + 5.6f, y - 1.6f, x + 3.6f, y + 5, x - 3.6f, y + 5, x - 5.6f, y - 1.6f) } }; p.circle(x - 1.6f, y - 1.2f, 1.1f, 0x88FFFFFF.toInt()) } }
}

class LightsOut : Game(0xFF171A24.toInt(), "Turn every light off. Each tap flips its neighbours too.") {
    private val g = Grid(5, 5, 7.5f, 32f, 17f); private var b = BooleanArray(25); private var level = 0; private var taps = 0; private var allowed = 0; private var wait = 0f
    init { left = 120f; next() }
    private fun flip(i: Int) { for ((r, c) in listOf(0 to 0, 1 to 0, -1 to 0, 0 to 1, 0 to -1)) { val y = i / 5 + r; val x = i % 5 + c; if (y in 0..4 && x in 0..4) b[y * 5 + x] = !b[y * 5 + x] } }
    private fun next() { level++; taps = 0; do { b = BooleanArray(25); (0..24).shuffled(rnd).take(min(1 + level, 12)).forEach { flip(it) } } while (b.none { it }); allowed = min(1 + level, 12) }
    override fun tap(x: Float, y: Float) { val i = g.at(x, y); if (i < 0 || wait > 0) return; flip(i); taps++; bump = true; if (b.none { it }) { add(level + if (taps <= allowed) 3 else 0, 50f, 24f, YELLOW); say(if (taps <= allowed) "Perfect" else "Cleared", 50f, 132f, YELLOW); left += 10; wait = 0.7f } }
    override fun step(dt: Float) { if (wait > 0) { wait -= dt; if (wait <= 0) next() } }
    override fun paint(p: Pen) { for (i in 0..24) { val x = g.cx(i % 5); val y = g.cy(i / 5); p.rect(x - 7.4f, y - 7.4f, 14.8f, 14.8f, if (b[i]) YELLOW else 0xFF2C3142.toInt(), 4f); if (b[i]) p.rect(x - 4.4f, y - 4.4f, 8.8f, 8.8f, 0xFFFFE08A.toInt(), 2.6f) }; p.text("Level $level · $taps taps", 50f, 128f, 5f, WHITE) }
}

class FallingBlocks : Game(0xFF161A2B.toInt(), "Drag to move, tap to turn, swipe down to drop.") {
    private val n = 10; private val m = 17; private val s = 7.4f; private val ox = 13f; private val oy = 12f; private val b = IntArray(n * m) { -1 }
    private val shapes = arrayOf(intArrayOf(0, 1, 1, 1, 2, 1, 3, 1), intArrayOf(0, 0, 0, 1, 1, 1, 2, 1), intArrayOf(2, 0, 0, 1, 1, 1, 2, 1), intArrayOf(1, 0, 2, 0, 1, 1, 2, 1), intArrayOf(1, 0, 2, 0, 0, 1, 1, 1), intArrayOf(1, 0, 0, 1, 1, 1, 2, 1), intArrayOf(0, 0, 1, 0, 1, 1, 2, 1))
    private val cols = intArrayOf(0xFF3DC8E8.toInt(), BLUE, ORANGE, YELLOW, GREEN, PURPLE, RED); private var k = 0; private var cells = IntArray(8); private var x = 3; private var y = 0; private var t = 0f; private var lines = 0; private var nxt = ri(7); private var ax = 0f; private var fast = false
    init { take() }
    private fun take() { k = nxt; nxt = ri(7); cells = shapes[k].copyOf(); x = 3; y = 0; fast = false; if (!fits(cells, x, y)) { over = true; shake = 1f; bump = true } }
    private fun fits(c: IntArray, px: Int, py: Int) = (0..3).all { val cx = c[it * 2] + px; val cy = c[it * 2 + 1] + py; cx in 0 until n && cy < m && (cy < 0 || b[cy * n + cx] < 0) }
    override fun down(x: Float, y: Float) { ax = x }
    override fun move(x: Float, y: Float) { while (abs(x - ax) > 7 && !fast) { val d = if (x > ax) 1 else -1; ax += d * 7; if (fits(cells, this.x + d, this.y)) this.x += d } }
    override fun swipe(sx: Int, sy: Int) { if (sy > 0) fast = true }
    override fun tap(x: Float, y: Float) { if (k == 3) return; val w = if (k == 0) 3 else 2; val c = IntArray(8); for (i in 0..3) { c[i * 2] = w - cells[i * 2 + 1]; c[i * 2 + 1] = cells[i * 2] }; for (d in intArrayOf(0, -1, 1, -2, 2)) if (fits(c, this.x + d, this.y)) { cells = c; this.x += d; bump = true; return } }
    override fun step(dt: Float) { t -= if (fast) dt * 60 else dt; if (t > 0) return; t = (0.62f - lines * 0.016f).coerceAtLeast(0.11f); if (fits(cells, x, y + 1)) { y++; return }
        for (i in 0..3) { val c = (cells[i * 2 + 1] + y) * n + cells[i * 2] + x; if (c in b.indices) b[c] = k }
        val full = (0 until m).filter { r -> (0 until n).all { b[r * n + it] >= 0 } }; for (r in full) { for (c in 0 until n) burst(ox + c * s + 3, oy + r * s + 3, cols[b[r * n + c]], 1); for (q in r downTo 1) for (c in 0 until n) b[q * n + c] = b[(q - 1) * n + c]; for (c in 0 until n) b[c] = -1 }
        if (full.isNotEmpty()) { lines += full.size; add(intArrayOf(0, 10, 30, 60, 100)[full.size], 50f, oy + full[0] * s, YELLOW); bump = true } else score++
        take() }
    private fun cell(p: Pen, c: Int, r: Int, col: Int) { if (r >= 0) { p.rect(ox + c * s + 0.3f, oy + r * s + 0.3f, s - 0.6f, s - 0.6f, col, 1.2f); p.rect(ox + c * s + 1.2f, oy + r * s + 1.2f, s - 3.4f, 1.1f, 0x44FFFFFF, 0.5f) } }
    override fun paint(p: Pen) { p.rect(ox - 1.4f, oy - 1.4f, n * s + 2.8f, m * s + 2.8f, 0xFF232842.toInt(), 2f); for (i in b.indices) if (b[i] >= 0) cell(p, i % n, i / n, cols[b[i]]); var gy = y; while (fits(cells, x, gy + 1)) gy++; if (!over) for (i in 0..3) { val cx = cells[i * 2] + x; p.rect(ox + cx * s + 0.6f, oy + (cells[i * 2 + 1] + gy) * s + 0.6f, s - 1.2f, s - 1.2f, 0x22FFFFFF, 1f); cell(p, cx, cells[i * 2 + 1] + y, cols[k]) }; for (i in 0..3) p.rect(40f + shapes[nxt][i * 2] * 4, 141f + shapes[nxt][i * 2 + 1] * 4 - 1, 3.6f, 3.6f, cols[nxt], 0.6f) }
}

class OddOneOut : Game(0xFFF5F5FB.toInt(), "Tap the square with the different shade.") {
    private var n = 2; private var odd = 0; private var c = BLUE; private var d = 0
    init { left = 30f; next() }
    private fun shade(c: Int, k: Int): Int { fun q(s: Int) = (((c shr s) and 255) + k).coerceIn(0, 255) shl s
        return (255 shl 24) or q(16) or q(8) or q(0) }
    private fun next() { n = min(7, 2 + score / 2); odd = ri(n * n); val rr = 60 + ri(140); val gg = 60 + ri(140); val bb = 60 + ri(140); c = (255 shl 24) or (rr shl 16) or (gg shl 8) or bb; d = max(10, 46 - score * 2) * (if (chance(0.5f)) 1 else -1) }
    override fun tap(x: Float, y: Float) { val i = Grid(n, n, 6f, 31f, 88f / n).at(x, y); if (i < 0) return; if (i == odd) { add(1, x, y - 8, INK); bump = true; left = min(45f, left + 1.2f); next() } else { left = max(0.1f, left - 3); shake = 0.8f; say("-3 s", x, y - 8, RED) } }
    override fun step(dt: Float) {}
    override fun paint(p: Pen) { val s = 88f / n; for (i in 0 until n * n) p.rect(6f + i % n * s + 0.8f, 31f + i / n * s + 0.8f, s - 1.6f, s - 1.6f, if (i == odd) shade(c, d) else c, 3f); if (over) p.ring(6f + odd % n * s + s / 2, 31f + odd / n * s + s / 2, s * 0.35f, WHITE, 1.4f) }
}

class NumberRush : Game(0xFFE6F7F1.toInt(), "Tap the numbers in order.") {
    private val g = Grid(4, 5, 6f, 24f, 22f); private var v = IntArray(20); private var want = 1; private val gone = FloatArray(20); private var set = 0
    init { left = 35f; deal() }
    private fun deal() { v = (1..20).shuffled(rnd).toIntArray(); want = 1; gone.fill(0f) }
    override fun down(x: Float, y: Float) { val i = g.at(x, y); if (i < 0 || v[i] < want) return; if (v[i] == want) { want++; gone[i] = 1f; score++; bump = true; burst(g.cx(i % 4), g.cy(i / 4), TEAL, 5); if (want == 21) { set++; add(10, 50f, 70f, GREEN); left += 22 - min(8, set * 2); deal() } } else { left = max(0.1f, left - 1.5f); shake = 0.5f } }
    override fun step(dt: Float) {}
    override fun paint(p: Pen) { for (i in 0..19) { val x = g.cx(i % 4); val y = g.cy(i / 4); if (v[i] >= want) { p.rect(x - 10, y - 10, 20f, 20f, BRIGHT[v[i] % 6], 5f); p.text("${v[i]}", x, y, 9f, if (BRIGHT[v[i] % 6] == YELLOW) INK else WHITE) } else p.rect(x - 10, y - 10, 20f, 20f, 0x11000000, 5f) } }
}

class Maze : Game(0xFFFFF3E2.toInt(), "Swipe to slide through the maze.") {
    private var n = 7; private var m = 9; private var open = IntArray(0); private var at = 0; private var fx = 0f; private var fy = 0f; private var level = 0; private var star = HashSet<Int>()
    private val dx = intArrayOf(1, 0, -1, 0); private val dy = intArrayOf(0, 1, 0, -1)
    init { left = 45f; next() }
    private fun next() { level++; n = min(5 + level, 10); m = min(7 + level, 13); open = IntArray(n * m); val seen = BooleanArray(n * m); val st = ArrayDeque(listOf(0)); seen[0] = true
        while (st.isNotEmpty()) { val c = st.last(); val o = (0..3).filter { val x = c % n + dx[it]; val y = c / n + dy[it]; x in 0 until n && y in 0 until m && !seen[y * n + x] }; if (o.isEmpty()) st.removeLast() else { val d = o[ri(o.size)]; val k = c + dy[d] * n + dx[d]; open[c] = open[c] or (1 shl d); open[k] = open[k] or (1 shl ((d + 2) % 4)); seen[k] = true; st.addLast(k) } }
        at = 0; fx = 0f; fy = 0f; star = HashSet((1 until n * m - 1).shuffled(rnd).take(3)) }
    private var cx = 0f; private var cy = 0f
    override fun down(x: Float, y: Float) { cx = x; cy = y }
    override fun move(x: Float, y: Float) { val ex = x - cx; val ey = y - cy; if (abs(ex) > 9 || abs(ey) > 9) { cx = x; cy = y; slide(if (abs(ex) > abs(ey)) (if (ex > 0) 0 else 2) else (if (ey > 0) 1 else 3)) } }
    private fun slide(d: Int) { var moved = false; while (open[at] and (1 shl d) != 0) { at += dy[d] * n + dx[d]; moved = true; if (star.remove(at)) { add(2, s() * (at % n) + 8, oy() + s() * (at / n), ORANGE) }; if (at == n * m - 1) { add(5, 50f, 20f, GREEN); bump = true; left += 12; next(); return }; val ways = Integer.bitCount(open[at]); if (ways != 2 || open[at] and (1 shl d) == 0) break }; if (moved) bump = true }
    private fun s() = min(92f / n, 118f / m)
    private fun oy() = 75f - s() * m / 2 + 3
    override fun step(dt: Float) { fx += (at % n - fx) * min(1f, dt * 16); fy += (at / n - fy) * min(1f, dt * 16) }
    override fun paint(p: Pen) { val s = s(); val ox = 50 - s * n / 2; val oy = oy(); p.rect(ox - 1.5f, oy - 1.5f, s * n + 3, s * m + 3, WHITE, 2f); p.rect(ox + s * (n - 1), oy + s * (m - 1), s, s, 0xFFB9F0CF.toInt()); p.text("★", ox + s * (n - 0.5f), oy + s * (m - 0.5f), s * 0.6f, GREEN)
        for (i in 0 until n * m) { val x = ox + i % n * s; val y = oy + i / n * s; if (open[i] and 1 == 0) p.line(x + s, y, x + s, y + s, NAVY, 1.1f); if (open[i] and 2 == 0) p.line(x, y + s, x + s, y + s, NAVY, 1.1f); if (i % n == 0) p.line(x, y, x, y + s, NAVY, 1.1f); if (i < n) p.line(x, y, x + s, y, NAVY, 1.1f); if (i in star) p.circle(x + s / 2, y + s / 2, s * 0.17f, YELLOW) }
        p.circle(ox + (fx + 0.5f) * s, oy + (fy + 0.5f) * s, s * 0.32f, RED) }
}

class ColourWords : Game(0xFF1F2230.toInt(), "Does the ink match the word?") {
    private val names = arrayOf("Red", "Yellow", "Green", "Blue", "Purple", "Orange"); private var word = 0; private var ink = 0; private var t = 1f
    init { lives = 3; next() }
    private fun next() { word = ri(6); ink = if (chance(0.5f)) word else ri(6); t = 1f }
    private fun answer(yes: Boolean) { if (yes == (word == ink)) { add(1, 50f, 40f); bump = true } else { say("No", 50f, 40f, RED); hurt() }; next() }
    override fun tap(x: Float, y: Float) { if (y > 100) answer(x > 50) }
    override fun step(dt: Float) { t -= dt / (2.6f - score * 0.04f).coerceAtLeast(0.95f); if (t <= 0) { say("Too slow", 50f, 40f, RED); hurt(); next() } }
    override fun paint(p: Pen) { p.rect(10f, 26f, 80f, 3f, 0x33FFFFFF, 1.5f); p.rect(10f, 26f, 80f * max(0f, t), 3f, WHITE, 1.5f); p.text(names[word], 50f, 66f, 19f, BRIGHT[ink]); p.rect(5f, 106f, 43f, 32f, RED, 8f); p.rect(52f, 106f, 43f, 32f, GREEN, 8f); p.text("No", 26.5f, 122f, 10f, WHITE); p.text("Yes", 73.5f, 122f, 10f, WHITE) }
}

class QuickMaths : Game(0xFFFFF0F4.toInt(), "Tap the right answer.") {
    private var q = ""; private var right = 0; private var a = IntArray(4); private var t = 1f
    init { lives = 3; next() }
    private fun next() { val m = 5 + score; var x = 2 + ri(m); var y = 2 + ri(m); when (ri(if (score > 4) 3 else 2)) { 0 -> { q = "$x + $y"; right = x + y } 1 -> { if (y > x) { val z = x; x = y; y = z }; q = "$x − $y"; right = x - y } else -> { x = 2 + ri(min(11, 3 + score / 3)); y = 2 + ri(9); q = "$x × $y"; right = x * y } }
        val s = linkedSetOf(right); while (s.size < 4) s.add(max(0, right + ri(11) - 5)); a = s.shuffled(rnd).toIntArray(); t = 1f }
    override fun tap(x: Float, y: Float) { if (y < 76 || y > 140) return; val i = (if (x > 50) 1 else 0) + (if (y > 108) 2 else 0); if (a[i] == right) { add(1, 50f, 30f, INK); bump = true } else { say("$q = $right", 50f, 73f, RED); hurt() }; next() }
    override fun step(dt: Float) { t -= dt / (6f - score * 0.07f).coerceAtLeast(2.6f); if (t <= 0) { say("$q = $right", 50f, 73f, RED); hurt(); next() } }
    override fun paint(p: Pen) { p.rect(10f, 24f, 80f, 3f, 0x1A000000, 1.5f); p.rect(10f, 24f, 80f * max(0f, t), 3f, PINK, 1.5f); p.text(q, 50f, 50f, 18f, INK); for (i in 0..3) { p.rect(5f + i % 2 * 47, 77f + i / 2 * 32, 43f, 29f, intArrayOf(BLUE, PURPLE, TEAL, ORANGE)[i], 7f); p.text("${a[i]}", 26.5f + i % 2 * 47, 91.5f + i / 2 * 32, 12f, WHITE) } }
}
