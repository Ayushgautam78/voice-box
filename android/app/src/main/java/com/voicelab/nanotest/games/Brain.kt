package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.hypot

/** A puzzle with endless levels; every one is made so that it can be solved. */
abstract class LevelPuzzle(bg: Int, hint: String, private val ink: Int = WHITE) : Game(bg, hint) {
    protected var level = 1
    protected var moves = 0
    protected var won = 0f
    protected abstract fun build()
    protected abstract fun press1(x: Float, y: Float)
    protected abstract fun show(p: Pen)
    protected open fun reset() {}
    protected open fun undo() {}
    protected open val buttons: List<String> get() = listOf("Restart")
    protected open fun note() = "Moves $moves"
    protected open fun go(dt: Float) {}
    override fun startAt(n: Int) { level = n.coerceAtLeast(1); begin() }
    protected fun begin() { moves = 0; won = 0f; build() }
    protected fun solve() { if (won > 0) return; won = 1.6f; bump = true; add(100 + level * 10, 50f, 60f, YELLOW); say("SOLVED", 50f, 48f, YELLOW); burst(50f, 70f, YELLOW, 30, 70f) }
    override fun tap(x: Float, y: Float) { if (won > 0) return; if (y > 136 && buttons.isNotEmpty()) { val w0 = 100f / buttons.size; when (buttons[(x / w0).toInt().coerceIn(0, buttons.size - 1)]) { "Restart" -> { moves = 0; reset() }; "Undo" -> undo(); "New puzzle" -> begin(); else -> press1(x, y) } } else press1(x, y) }
    override fun step(dt: Float) { if (won > 0) { won -= dt; if (won <= 0) { level++; reached = level; begin() } } else go(dt) }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg); p.text("Level $level", 4f, 9f, 5f, ink, -1); p.text(note(), 96f, 9f, 5f, ink, 1); show(p)
        val w0 = 100f / maxOf(1, buttons.size); for ((i, b) in buttons.withIndex()) { p.rect(i * w0 + 3, 138f, w0 - 6, 9.5f, Person.dark(bg, 0.8f), 3f); p.text(b, i * w0 + w0 / 2, 142.8f, if (buttons.size > 2) 4f else 4.6f, ink) }
    }
}

class Sudoku : LevelPuzzle(0xFFF4F1EA.toInt(), "Every row, column and box holds 1 to 9 once. Three mistakes and it is over", INK) {
    private var sol = IntArray(81)
    private var cur = IntArray(81)
    private var given = BooleanArray(81)
    private val marks = IntArray(81)
    private var sel = -1
    private var notes = false
    private val g = Grid(9, 9, 5f, 18f, 10f)
    init { lives = 3; begin() }
    override val buttons get() = listOf(if (notes) "Notes on" else "Notes off", "New puzzle")
    override fun note() = "${cur.count { it == 0 }} left"
    private fun count(b: IntArray, max: Int): Int { var best = -1; var bm = 0; var bn = 10; for (i in 0..80) if (b[i] == 0) { var m = 0x1FF; for (k in 0..8) { val a = b[i / 9 * 9 + k]; if (a > 0) m = m and (1 shl a - 1).inv(); val c = b[k * 9 + i % 9]; if (c > 0) m = m and (1 shl c - 1).inv(); val d = b[(i / 27 * 3 + k / 3) * 9 + i % 9 / 3 * 3 + k % 3]; if (d > 0) m = m and (1 shl d - 1).inv() }; val n = Integer.bitCount(m); if (n < bn) { bn = n; bm = m; best = i; if (n < 2) break } }
        if (best < 0) return 1; var t = 0; for (v in 1..9) if (bm and (1 shl v - 1) != 0) { b[best] = v; t += count(b, max - t); b[best] = 0; if (t >= max) return t }; return t }
    override fun build() {
        fun mix() = (0..2).shuffled(rnd).flatMap { a -> (0..2).shuffled(rnd).map { a * 3 + it } }
        val r = mix(); val c = mix(); val d = (1..9).shuffled(rnd); sol = IntArray(81) { i -> val rr = r[i / 9]; val cc = c[i % 9]; d[(rr * 3 + rr / 3 + cc) % 9] }
        cur = sol.copyOf(); var left = 81; val goal = maxOf(27, 46 - level * 2)
        for (i in (0..80).shuffled(rnd)) { if (left <= goal) break; val v = cur[i]; cur[i] = 0; if (count(cur.copyOf(), 2) != 1) cur[i] = v else left-- }
        given = BooleanArray(81) { cur[it] > 0 }; marks.fill(0); sel = -1
    }
    override fun press1(x: Float, y: Float) {
        if (y > 136) { if (x < 50) notes = !notes; return }
        if (y > 112 && sel >= 0 && cur[sel] == 0) { val v = ((x - 2) / 10.7f).toInt() + 1; if (v !in 1..9) return; if (notes) { marks[sel] = marks[sel] xor (1 shl v); return }
            if (sol[sel] == v) { cur[sel] = v; score += 5; bump = true; for (k in 0..80) if (k / 9 == sel / 9 || k % 9 == sel % 9 || (k / 27 == sel / 27 && k % 9 / 3 == sel % 9 / 3)) marks[k] = marks[k] and (1 shl v).inv(); if (cur.none { it == 0 }) solve() } else { say("$v", g.cx(sel % 9), g.cy(sel / 9), RED); hurt() }; return }
        val i = g.at(x, y); if (i >= 0) sel = i
    }
    override fun show(p: Pen) {
        p.rect(4.2f, 17.2f, 91.6f, 91.6f, INK, 1f); val sv = if (sel >= 0) cur[sel] else 0
        for (i in 0..80) { val x = g.x + i % 9 * 10; val y = g.y + i / 9 * 10; val l = if (i % 9 % 3 == 0) 0.5f else 0.2f; val t = if (i / 9 % 3 == 0) 0.5f else 0.2f
            p.rect(x + l, y + t, 10 - l - 0.2f, 10 - t - 0.2f, if (i == sel) 0xFFFFD98A.toInt() else if (sv > 0 && cur[i] == sv) 0xFFFFEBC2.toInt() else if (sel >= 0 && (i / 9 == sel / 9 || i % 9 == sel % 9)) 0xFFF0ECE2.toInt() else WHITE)
            if (cur[i] > 0) p.text("${cur[i]}", x + 5, y + 5, 6.4f, if (given[i]) INK else BLUE) else for (v in 1..9) if (marks[i] shr v and 1 == 1) p.text("$v", x + 2 + (v - 1) % 3 * 3, y + 2 + (v - 1) / 3 * 3, 2.6f, GREY) }
        for (v in 1..9) { val n = cur.count { it == v }; p.rect(2.4f + (v - 1) * 10.7f, 115f, 9.8f, 17f, if (n == 9) 0xFFE6E1D6.toInt() else WHITE, 2.4f); p.text("$v", 7.3f + (v - 1) * 10.7f, 123.5f, 8f, if (n == 9) 0xFFC9C2B2.toInt() else BLUE) }
    }
}

class BoxPush : LevelPuzzle(0xFF3A3027.toInt(), "Push every box onto a mark. You can push but never pull. Swipe, or tap the side you want to go") {
    private val N = 9
    private var wall = BooleanArray(81)
    private var goals = setOf<Int>()
    private var boxes = setOf<Int>()
    private var me = 0
    private var first = Pair(setOf<Int>(), 0)
    private val past = ArrayList<Pair<Set<Int>, Int>>()
    private var face = 1
    private val D = intArrayOf(1, -1, 9, -9)
    private val g = Grid(N, N, 5f, 24f, 10f)
    init { begin() }
    override val buttons get() = listOf("Undo", "Restart", "New puzzle")
    private fun reach(from: Int, b: Set<Int>): BooleanArray { val s = BooleanArray(81); val q = ArrayDeque<Int>(); q.add(from); s[from] = true; while (q.isNotEmpty()) { val c = q.removeFirst(); for (d in D) { val t = c + d; if (!wall[t] && !s[t] && t !in b) { s[t] = true; q.add(t) } } }; return s }
    /** Solved position first, then boxes are pulled back as far as a search finds. */
    override fun build() {
        val n = minOf(5, 2 + level / 3)
        for (attempt in 0..25) {
            wall = BooleanArray(81) { it / 9 == 0 || it / 9 == 8 || it % 9 == 0 || it % 9 == 8 }; repeat(11 + ri(6)) { wall[(1 + ri(7)) * 9 + 1 + ri(7)] = true }
            val open = (0..80).filter { !wall[it] }; val area = reach(open[ri(open.size)], emptySet()); for (i in 0..80) if (!area[i]) wall[i] = true
            val cells = (0..80).filter { !wall[it] }; if (cells.size < 22) continue
            goals = cells.shuffled(rnd).take(n).toSet(); val start = cells.filter { it !in goals }.randomOrNull(kotlin.random.Random(rnd.nextInt())) ?: continue
            val seen = HashSet<String>(); val q = ArrayDeque<Triple<Set<Int>, Int, Int>>(); q.add(Triple(goals, start, 0)); var best = q.first(); var k = 0
            while (q.isNotEmpty() && k++ < 2000) { val (b, m, d) = q.removeFirst(); val r = reach(m, b); val key = b.sorted().joinToString(",") + "/" + r.indexOf(true); if (!seen.add(key)) continue; if (d > best.third && b.none { it in goals }) best = Triple(b, m, d)
                for (x in b) for (dd in D) { val a = x + dd; val z = x + 2 * dd; if (a in 0..80 && z in 0..80 && r[a] && !wall[a] && !wall[z] && a !in b && z !in b) q.add(Triple(b - x + a, z, d + 1)) } }
            if (best.third >= 4 + minOf(12, level) || (attempt > 6 && best.third > 2)) { boxes = best.first; me = best.second; first = Pair(boxes, me); past.clear(); return }
        }
        wall = BooleanArray(81) { it / 9 == 0 || it / 9 == 8 || it % 9 == 0 || it % 9 == 8 }; goals = setOf(40); boxes = setOf(39); me = 37; first = Pair(boxes, me); past.clear()
    }
    private fun walk(d: Int) { if (won > 0) return; face = d; val t = me + d; if (wall[t]) return; if (t in boxes) { val z = t + d; if (wall[z] || z in boxes) { shake = 0.2f; return }; past.add(Pair(boxes, me)); boxes = boxes - t + z; me = t; bump = true; if (z in goals) burst(g.cx(z % 9), g.cy(z / 9), GREEN, 8, 25f); moves++; if (boxes == goals) solve() } else { past.add(Pair(boxes, me)); me = t; moves++ } }
    override fun swipe(sx: Int, sy: Int) = walk(sx + sy * 9)
    override fun press1(x: Float, y: Float) { val dx = x - g.cx(me % 9); val dy = y - g.cy(me / 9); walk(if (abs(dx) > abs(dy)) (if (dx > 0) 1 else -1) else if (dy > 0) 9 else -9) }
    override fun undo() { past.removeLastOrNull()?.let { boxes = it.first; me = it.second } }
    override fun reset() { boxes = first.first; me = first.second; past.clear() }
    override fun show(p: Pen) {
        for (i in 0..80) { val x = g.x + i % 9 * 10; val y = g.y + i / 9 * 10; if (wall[i]) { if (D.any { val t = i + it; t in 0..80 && !wall[t] } || D.any { a -> D.any { b -> val t = i + a + b; t in 0..80 && !wall[t] && abs(t % 9 - i % 9) < 2 } }) { p.rect(x, y, 10.1f, 10.1f, 0xFF7C6A55.toInt()); p.rect(x + 0.6f, y + 0.6f, 8.8f, 6.6f, 0xFF94806A.toInt(), 1f) } } else { p.rect(x, y, 10.1f, 10.1f, if ((i / 9 + i % 9) % 2 == 0) 0xFFD9C8A6.toInt() else 0xFFD2C09C.toInt()); if (i in goals) { p.circle(x + 5, y + 5, 2.6f, 0xFFE8604C.toInt()); p.circle(x + 5, y + 5, 1.2f, WHITE) } } }
        for (b in boxes) { val x = g.x + b % 9 * 10; val y = g.y + b / 9 * 10; val ok = b in goals; p.rect(x + 0.8f, y + 0.8f, 8.4f, 8.4f, if (ok) 0xFF2F8F5B.toInt() else 0xFF9A5F2A.toInt(), 1.2f); p.rect(x + 1.8f, y + 1.8f, 6.4f, 6.4f, if (ok) 0xFF5CC48A.toInt() else 0xFFC98A4B.toInt(), 0.8f); p.line(x + 2, y + 2, x + 8, y + 8, if (ok) 0xFF2F8F5B.toInt() else 0xFF9A5F2A.toInt(), 1f) }
        Person.draw(p, g.cx(me % 9), g.cy(me / 9) + 4.6f, 10f, if (face == -1) -1 else 1, Look(top = BLUE, legs = NAVY, helmet = true, hair = YELLOW), 0f, false)
    }
}

class TrafficJam : LevelPuzzle(0xFF2E3440.toInt(), "Slide the cars out of the way and drive the red car out of the right side") {
    private class Car(val line: Int, val len: Int, val across: Boolean, val c: Int)
    private var cars = listOf<Car>()
    private var at = IntArray(0)
    private var first = IntArray(0)
    private var grab = -1
    private var off = 0f
    private val U = 15f
    private val X0 = 5f
    private val Y0 = 28f
    private var need = 0
    init { begin() }
    override fun note() = "Moves $moves of $need"
    override val buttons get() = listOf("Restart", "New puzzle")
    private fun grid(a: IntArray): IntArray { val g = IntArray(36) { -1 }; for ((i, q) in cars.withIndex()) for (k in 0 until q.len) g[if (q.across) q.line * 6 + a[i] + k else (a[i] + k) * 6 + q.line] = i; return g }
    private fun next(a: IntArray): List<IntArray> { val g = grid(a); val out = ArrayList<IntArray>(); for ((i, q) in cars.withIndex()) for (s in intArrayOf(-1, 1)) { var n = a[i]; while (true) { n += s; val e = if (s < 0) n else n + q.len - 1; if (e !in 0..5 || g[if (q.across) q.line * 6 + e else e * 6 + q.line] >= 0) break; out.add(a.copyOf().also { it[i] = n }) } }; return out }
    private fun key(a: IntArray): Long { var k = 0L; for (v in a) k = k * 5 + v; return k }
    /** Random cars, every position that can be reached from there, then the one furthest from the exit. */
    override fun build() {
        var bestCars = cars; var bestAt = at; var bestD = -1; val goal = minOf(26, 5 + level)
        for (attempt in 0..7) {
            val l = arrayListOf(Car(2, 2, true, 0xFFE8402F.toInt())); val a = arrayListOf(ri(4)); cars = l
            val colors = intArrayOf(0xFF3D6BFF.toInt(), 0xFF2FB573.toInt(), 0xFFE9B000.toInt(), 0xFF7A4FE0.toInt(), 0xFF1FA7A0.toInt(), 0xFFFF7A2F.toInt(), 0xFFF25C9A.toInt(), 0xFF8C93A3.toInt())
            var tries = 0; while (l.size < minOf(12, 7 + level / 3) && tries++ < 80) { val ac = chance(0.45f); val ln = if (chance(0.3f)) 3 else 2; val q = Car(ri(6), ln, ac, colors[l.size % 8]); if (ac && q.line == 2) continue; val v = ri(7 - ln); val g = grid(a.toIntArray()); if ((0 until ln).any { k -> g[if (ac) q.line * 6 + v + k else (v + k) * 6 + q.line] >= 0 }) continue; l.add(q); a.add(v) }
            val ids = HashMap<Long, Int>(); val all = ArrayList<IntArray>(); ids[key(a.toIntArray())] = 0; all.add(a.toIntArray()); var h = 0
            while (h < all.size && all.size < 2000) for (n in next(all[h++])) { val k = key(n); if (k !in ids) { ids[k] = all.size; all.add(n) } }
            val d = IntArray(all.size) { -1 }; val q = ArrayDeque<Int>(); for (i in all.indices) if (all[i][0] == 4) { d[i] = 0; q.add(i) }
            var far = -1; while (q.isNotEmpty()) { val i = q.removeFirst(); far = i; for (n in next(all[i])) { val j = ids[key(n)] ?: continue; if (d[j] < 0) { d[j] = d[i] + 1; q.add(j) } } }
            if (far >= 0 && d[far] > 0) { val want = d.indices.filter { d[it] == minOf(d[far], goal) }; val pickI = want[ri(want.size)]; if (d[pickI] > bestD) { bestD = d[pickI]; bestCars = l.toList(); bestAt = all[pickI] } }
            if (bestD >= goal) break
        }
        cars = bestCars; at = bestAt.copyOf(); first = bestAt.copyOf(); need = bestD + 1; grab = -1
    }
    override fun reset() { at = first.copyOf() }
    private fun span(i: Int): IntRange { val q = cars[i]; val g = grid(at); var lo = at[i]; var hi = at[i]; while (lo > 0 && g[if (q.across) q.line * 6 + lo - 1 else (lo - 1) * 6 + q.line] < 0) lo--; while (hi + q.len < 6 && g[if (q.across) q.line * 6 + hi + q.len else (hi + q.len) * 6 + q.line] < 0) hi++; return lo..hi }
    private var from = 0f
    override fun down(x: Float, y: Float) { if (won > 0) return; val c = ((x - X0) / U).let { kotlin.math.floor(it).toInt() }; val r = ((y - Y0) / U).let { kotlin.math.floor(it).toInt() }; grab = if (c in 0..5 && r in 0..5) grid(at)[r * 6 + c] else -1; if (grab >= 0) from = if (cars[grab].across) x else y; off = 0f }
    override fun move(x: Float, y: Float) { if (grab < 0 || won > 0) return; val s = span(grab); off = (((if (cars[grab].across) x else y) - from) / U).coerceIn((s.first - at[grab]).toFloat(), (s.last - at[grab]).toFloat()) }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { if (grab < 0) return; val n = at[grab] + Math.round(off); if (n != at[grab]) { at[grab] = n; moves++; bump = true; if (grab == 0 && n == 4) solve() }; grab = -1; off = 0f }
    override fun press1(x: Float, y: Float) {}
    override fun show(p: Pen) {
        p.rect(X0 - 2.5f, Y0 - 2.5f, 95f, 95f, 0xFF1B1F27.toInt(), 3f); p.rect(X0, Y0, 90f, 90f, 0xFF4A5160.toInt()); p.rect(X0 + 90, Y0 + 2 * U + 1, 12f, U - 2, 0xFF4A5160.toInt()); for (i in 1..5) for (j in 1..5) p.circle(X0 + i * U, Y0 + j * U, 0.5f, 0x55FFFFFF)
        p.poly(0x66FFFFFF, X0 + 84, Y0 + 2.2f * U, X0 + 89, Y0 + 2.5f * U, X0 + 84, Y0 + 2.8f * U)
        for ((i, q) in cars.withIndex()) { val a = at[i] + (if (i == grab) off else 0f) + (if (won > 0 && i == 0) (1.6f - won) * 3 else 0f); val x = X0 + (if (q.across) a else q.line.toFloat()) * U + 0.9f; val y = Y0 + (if (q.across) q.line.toFloat() else a) * U + 0.9f; val ww = (if (q.across) q.len * U else U) - 1.8f; val hh = (if (q.across) U else q.len * U) - 1.8f
            p.rect(x, y, ww, hh, Person.dark(q.c, 0.6f), 3.4f); p.rect(x + 0.6f, y + 0.6f, ww - 1.2f, hh - 1.8f, q.c, 3f); if (q.across) { p.rect(x + ww * 0.22f, y + 2, ww * 0.13f, hh - 4.6f, 0xFF1D2733.toInt(), 1f); p.rect(x + ww * 0.64f, y + 2, ww * 0.16f, hh - 4.6f, 0xFF1D2733.toInt(), 1f); p.rect(x + ww - 1.6f, y + 2, 1.2f, 2.4f, 0xFFFFE9A8.toInt()); p.rect(x + ww - 1.6f, y + hh - 5f, 1.2f, 2.4f, 0xFFFFE9A8.toInt()) } else { p.rect(x + 2, y + hh * 0.2f, ww - 4, hh * 0.16f, 0xFF1D2733.toInt(), 1f); p.rect(x + 2, y + hh * 0.66f, ww - 4, hh * 0.12f, 0xFF1D2733.toInt(), 1f); p.rect(x + 2, y + 0.6f, 2.4f, 1.2f, 0xFFFFE9A8.toInt()); p.rect(x + ww - 4.4f, y + 0.6f, 2.4f, 1.2f, 0xFFFFE9A8.toInt()) } }
    }
}

class PictureCross : LevelPuzzle(0xFFEAF0F4.toInt(), "The numbers tell how many squares in a row to fill. Work out the hidden picture", INK) {
    private var n = 5
    private var pic = BooleanArray(25)
    private var cur = IntArray(25)
    private var rows = listOf<List<Int>>()
    private var cols = listOf<List<Int>>()
    private var cross = false
    private var paint1 = -1
    init { begin() }
    override val buttons get() = listOf(if (cross) "Mark X" else "Fill", "Restart", "New puzzle")
    override fun note() = if (cross) "Marking" else "Filling"
    private fun runs(l: List<Boolean>): List<Int> { val o = ArrayList<Int>(); var k = 0; for (v in l) if (v) k++ else if (k > 0) { o.add(k); k = 0 }; if (k > 0) o.add(k); return o }
    private fun line(clue: List<Int>, known: IntArray): IntArray? { var on = -1; var off = -1; val m = known.size; fun rec(i: Int, pos: Int, bits: Int) { if (i == clue.size) { for (k in 0 until m) { val v = bits shr k and 1; if (known[k] == 1 && v == 0 || known[k] == 2 && v == 1) return }; on = if (on == -1) bits else on and bits; off = if (off == -1) bits.inv() else off and bits.inv(); return }; for (s in pos..m - clue[i]) rec(i + 1, s + clue[i] + 1, bits or (((1 shl clue[i]) - 1) shl s)) }
        rec(0, 0, 0); if (on == -1 && off == -1) return null; return IntArray(m) { k -> if (on shr k and 1 == 1) 1 else if (off shr k and 1 == 1) 2 else known[k] } }
    private fun logical(): Boolean { val b = IntArray(n * n); var ch = true; while (ch) { ch = false; for (r in 0 until n) { val o = line(rows[r], IntArray(n) { b[r * n + it] }) ?: return false; for (k in 0 until n) if (o[k] != b[r * n + k]) { b[r * n + k] = o[k]; ch = true } }; for (c in 0 until n) { val o = line(cols[c], IntArray(n) { b[it * n + c] }) ?: return false; for (k in 0 until n) if (o[k] != b[k * n + c]) { b[k * n + c] = o[k]; ch = true } } }; return b.none { it == 0 } }
    override fun build() {
        n = if (level < 3) 5 else if (level < 7) 8 else 10
        for (t in 0..400) { pic = BooleanArray(n * n); for (r in 0 until n) for (c in 0..(n - 1) / 2) { val v = chance(0.58f); pic[r * n + c] = v; pic[r * n + n - 1 - c] = v }; rows = (0 until n).map { r -> runs((0 until n).map { pic[r * n + it] }) }; cols = (0 until n).map { c -> runs((0 until n).map { pic[it * n + c] }) }; if (rows.any { it.isEmpty() } || cols.any { it.isEmpty() }) continue; if (logical()) break }
        cur = IntArray(n * n)
    }
    override fun reset() { cur = IntArray(n * n) }
    private val s get() = 70f / n
    private fun cell(x: Float, y: Float): Int { val c = kotlin.math.floor((x - 27) / s).toInt(); val r = kotlin.math.floor((y - 45) / s).toInt(); return if (r in 0 until n && c in 0 until n) r * n + c else -1 }
    override fun down(x: Float, y: Float) { if (won > 0) return; val i = cell(x, y); if (i < 0) { paint1 = -1; return }; val v = if (cross) 2 else 1; paint1 = if (cur[i] == v) 0 else v; move(x, y) }
    override fun move(x: Float, y: Float) { if (paint1 < 0 || won > 0) return; val i = cell(x, y); if (i >= 0 && cur[i] != paint1 && (paint1 == 0 || cur[i] == 0 )) { cur[i] = paint1; moves++; if ((0 until n).all { r -> runs((0 until n).map { cur[r * n + it] == 1 }) == rows[r] } && (0 until n).all { c -> runs((0 until n).map { cur[it * n + c] == 1 }) == cols[c] }) solve() } }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { paint1 = -1 }
    override fun press1(x: Float, y: Float) { if (y > 136 && x < 34) cross = !cross }
    override fun show(p: Pen) {
        val ts = minOf(4.4f, s * 0.6f)
        for (r in 0 until n) { val ok = runs((0 until n).map { cur[r * n + it] == 1 }) == rows[r]; for ((k, v) in rows[r].reversed().withIndex()) p.text("$v", 24f - k * 4.4f, 45 + (r + 0.5f) * s, ts, if (ok) 0xFFB5BEC8.toInt() else INK) }
        for (c in 0 until n) { val ok = runs((0 until n).map { cur[it * n + c] == 1 }) == cols[c]; for ((k, v) in cols[c].reversed().withIndex()) p.text("$v", 27 + (c + 0.5f) * s, 41.5f - k * 4.8f, ts, if (ok) 0xFFB5BEC8.toInt() else INK) }
        p.rect(26.4f, 44.4f, 71.2f, 71.2f, INK, 1f); for (i in 0 until n * n) { val x = 27 + i % n * s; val y = 45 + i / n * s; p.rect(x + 0.2f, y + 0.2f, s - 0.4f, s - 0.4f, if (cur[i] == 1) (if (won > 0) BRIGHT[i % n % 6] else 0xFF2B4A6F.toInt()) else WHITE, 0.6f); if (cur[i] == 2 && won <= 0) { p.line(x + s * 0.3f, y + s * 0.3f, x + s * 0.7f, y + s * 0.7f, GREY, 0.6f); p.line(x + s * 0.7f, y + s * 0.3f, x + s * 0.3f, y + s * 0.7f, GREY, 0.6f) } }
    }
}

class WordGuess : Game(0xFF1C1F26.toInt(), "Find the hidden word in six tries. Green is the right place, yellow is in the word") {
    private val rows = ArrayList<String>()
    private var typed = ""
    private var word = ""
    private var wait = 0f
    private var streak = 0
    private val keys = listOf("QWERTYUIOP", "ASDFGHJKL", "<ZXCVBNM>")
    private val WORDS = ("ABOUT ABOVE ACTOR ADULT AFTER AGAIN ALARM ALBUM ALERT ALIVE ALLOW ALONE ANGEL ANGER ANGRY APPLE ARGUE ARISE ASIDE AVOID AWARD BASIC BEACH BEARD BEGIN BELOW BENCH BIRTH BLACK BLAME BLANK BLEND BLIND BLOCK BLOOD BOARD BOAST BOOST BRAIN BRAND BRAVE BREAD BREAK BRICK BRIDE BRIEF BRING BROAD BROWN BRUSH BUILD BUNCH BURST CABIN CABLE CANDY CARRY CATCH CAUSE CHAIN CHAIR CHALK CHARM CHASE CHEAP CHECK CHEEK CHEST CHIEF CHILD CHILL CHOIR CLAIM CLASS CLEAN CLEAR CLERK CLIMB CLOCK CLOSE CLOTH CLOUD COACH COAST COUCH COULD COUNT COURT COVER CRACK CRASH CRAZY CREAM CRIME CROSS CROWD CROWN CURVE CYCLE DAILY DANCE DEALT DEATH DELAY DEPTH DIARY DIRTY DOUBT DRAFT DRAMA DREAM DRESS DRINK DRIVE EAGER EARLY EARTH EIGHT EMPTY ENEMY ENJOY ENTER EQUAL ERROR EVENT EXACT EXTRA FAINT FAITH FALSE FANCY FAVOR FEAST FENCE FEVER FIELD FIGHT FINAL FLAME FLASH FLEET FLOAT FLOOR FLOUR FOCUS FORCE FRAME FRESH FRONT FROST FRUIT FUNNY GHOST GIANT GLASS GLOBE GLORY GRACE GRADE GRAIN GRAND GRANT GRAPE GRASS GREAT GREEN GREET GRIND GROUP GUARD GUESS GUEST GUIDE HABIT HAPPY HEART HEAVY HOBBY HONEY HORSE HOTEL HOUSE HUMAN HUMOR HURRY IDEAL IMAGE INNER ISSUE JELLY JEWEL JOINT JUDGE JUICE KNIFE KNOCK LABEL LARGE LAUGH LAYER LEARN LEMON LEVEL LIGHT LIMIT LOCAL LOGIC LOOSE LUCKY LUNCH MAGIC MAJOR MANGO MARCH MATCH MAYOR MEDAL METAL MIGHT MINOR MODEL MONEY MONTH MOUNT MOUSE MOUTH MOVIE MUSIC NAVAL NERVE NEVER NIGHT NOISE NORTH NOVEL NURSE OCEAN OFFER OFTEN ONION ORDER OTHER OUTER PAINT PANEL PAPER PARTY PATCH PAUSE PEACE PEARL PHASE PHONE PHOTO PIANO PIECE PILOT PITCH PLACE PLAIN PLANE PLANT PLATE POINT POUND POWER PRESS PRICE PRIDE PRIME PRINT PRIZE PROOF PROUD QUEEN QUICK QUIET RADIO RAISE RANGE RAPID REACH READY RIGHT RIVAL RIVER ROAST ROBOT ROUGH ROUND ROUTE ROYAL SALAD SAUCE SCALE SCARE SCENE SCORE SENSE SERVE SEVEN SHADE SHAKE SHARE SHARP SHEEP SHELF SHELL SHINE SHIRT SHOCK SHORE SHORT SHOUT SIGHT SKILL SLEEP SLICE SMALL SMART SMILE SMOKE SNAKE SOLID SOUND SOUTH SPACE SPARK SPEAK SPEED SPICE SPOON SPORT STAGE STAIR STAMP STAND START STEAM STEEL STICK STONE STORE STORM STORY STOVE STUDY SUGAR SWEET SWING TABLE TASTE TEACH THANK THICK THIEF THING THINK THREE THROW TIGER TIGHT TIRED TITLE TOAST TODAY TOOTH TOTAL TOUCH TOUGH TOWER TRACK TRADE TRAIN TREAT TRUCK TRUST TRUTH TWIST UNCLE UNDER UNITY UPPER URBAN USUAL VALUE VIDEO VISIT VOICE WASTE WATCH WATER WHEEL WHITE WHOLE WOMAN WORLD WORRY WORTH WOUND WRITE WRONG YOUNG").split(" ")
    init { next() }
    private fun next() { word = WORDS[ri(WORDS.size)]; rows.clear(); typed = "" }
    private fun colors(g: String): IntArray { val o = IntArray(5); val pool = HashMap<Char, Int>(); for (i in 0..4) if (g[i] == word[i]) o[i] = 2 else pool[word[i]] = pool.getOrDefault(word[i], 0) + 1; for (i in 0..4) if (o[i] == 0 && pool.getOrDefault(g[i], 0) > 0) { o[i] = 1; pool[g[i]] = pool[g[i]]!! - 1 }; return o }
    private fun kx(r: Int, i: Int) = 50 - keys[r].length * 4.9f + i * 9.8f
    override fun tap(x: Float, y: Float) {
        if (wait > 0) return; val r = ((y - 106) / 14).let { kotlin.math.floor(it).toInt() }; if (r !in 0..2) return; val i = ((x - kx(r, 0)) / 9.8f).toInt(); val ch = keys[r].getOrNull(i) ?: return
        when (ch) { '>' -> typed = typed.dropLast(1); '<' -> if (typed.length == 5) { rows.add(typed); typed = ""; bump = true; if (rows.last() == word) { streak++; reached = streak + 1; add((7 - rows.size) * 50 + streak * 10, 50f, 50f, YELLOW); wait = 1.8f } else if (rows.size == 6) wait = 2.4f } else shake = 0.3f; else -> if (typed.length < 5) typed += ch }
    }
    override fun step(dt: Float) { if (wait > 0) { wait -= dt; if (wait <= 0) { if (rows.last() == word) next() else { over = true; verdict = "The word was $word" } } } }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg); val best = HashMap<Char, Int>()
        for (r in 0..5) { val w0 = rows.getOrNull(r) ?: if (r == rows.size) typed else ""; val c = rows.getOrNull(r)?.let { colors(it) }; for (i in 0..4) { val x = 13.5f + i * 15; val y = 12f + r * 15; val k = c?.get(i) ?: -1; p.rect(x, y, 13.4f, 13.4f, when (k) { 2 -> 0xFF2FB573.toInt(); 1 -> 0xFFE0A800.toInt(); 0 -> 0xFF4A505C.toInt(); else -> 0xFF2A2F39.toInt() }, 2f); w0.getOrNull(i)?.let { p.text("$it", x + 6.7f, y + 6.9f, 8f, WHITE); if (k >= 0) best[it] = maxOf(best.getOrDefault(it, 0), k) } } }
        for (r in 0..2) for ((i, ch) in keys[r].withIndex()) { val x = kx(r, i); p.rect(x + 0.4f, 106f + r * 14, 9f, 12.6f, if (ch == '<') GREEN else when (best[ch]) { 2 -> 0xFF2FB573.toInt(); 1 -> 0xFFE0A800.toInt(); 0 -> 0xFF24282F.toInt(); else -> 0xFF6B7280.toInt() }, 1.6f); p.text(if (ch == '<') "OK" else if (ch == '>') "Del" else "$ch", x + 4.9f, 112.4f + r * 14, if (ch == '<' || ch == '>') 3.8f else 5f, WHITE) }
        if (wait > 0 && rows.last() != word) p.text(word, 50f, 6f, 7f, YELLOW)
    }
}

class WordSearch : LevelPuzzle(0xFFFFF6E5.toInt(), "Drag across the letters to mark every word in the list", INK) {
    private val T = listOf("Fruits" to "MANGO APPLE GRAPE PAPAYA GUAVA ORANGE LEMON BANANA CHERRY LYCHEE", "Animals" to "TIGER HORSE CAMEL ZEBRA MONKEY RABBIT DONKEY GOAT SHEEP BEAR", "Cities" to "DELHI MUMBAI PARIS TOKYO LONDON CAIRO JAIPUR DUBAI ROME SURAT", "Space" to "EARTH MARS VENUS SATURN COMET ROCKET ORBIT MOON STAR GALAXY", "Kitchen" to "SPOON PLATE STOVE KETTLE KNIFE BOWL FRYER GLASS OVEN TRAY", "Sports" to "CRICKET HOCKEY TENNIS KABADDI CHESS BOXING RUGBY GOLF JUDO POLO", "Music" to "TABLA SITAR GUITAR FLUTE DRUMS PIANO VIOLIN SONG TUNE BASS", "Weather" to "CLOUD STORM RAIN THUNDER SUNNY WINDY FROST SNOW HAIL HEAT", "Colours" to "PURPLE YELLOW ORANGE GREEN BLACK WHITE INDIGO BROWN PINK BLUE", "Jobs" to "DOCTOR PILOT FARMER TEACHER NURSE TAILOR ARTIST BAKER JUDGE GUARD")
    private val N = 10
    private var b = CharArray(100)
    private var words = listOf<String>()
    private val found = HashMap<String, IntArray>()
    private var theme = ""
    private var a0 = -1
    private var a1 = -1
    private val g = Grid(N, N, 3f, 16f, 9.4f)
    init { begin() }
    override val buttons get() = listOf("New puzzle")
    override fun note() = theme
    override fun build() {
        val t = T[(level - 1) % T.size]; theme = t.first; found.clear(); val want = t.second.split(" ").shuffled(rnd).take(minOf(8, 5 + level / 2))
        while (true) { b = CharArray(100) { ' ' }; var ok = true
            for (w0 in want.sortedByDescending { it.length }) { var done = false; for (k in 0..150) { val d = listOf(0 to 1, 1 to 0, 1 to 1, -1 to 1, 0 to -1, -1 to 0)[ri(if (level < 3) 2 else if (level < 6) 4 else 6)]; val r = ri(N); val c = ri(N); val er = r + d.first * (w0.length - 1); val ec = c + d.second * (w0.length - 1); if (er !in 0 until N || ec !in 0 until N) continue; val l = w0.indices.map { (r + d.first * it) * N + c + d.second * it }; if (l.withIndex().any { (i, s) -> b[s] != ' ' && b[s] != w0[i] }) continue; for ((i, s) in l.withIndex()) b[s] = w0[i]; done = true; break }; if (!done) { ok = false; break } }
            if (ok) break }
        words = want; for (i in b.indices) if (b[i] == ' ') b[i] = 'A' + ri(26)
    }
    private fun line(): List<Int> { if (a0 < 0 || a1 < 0) return emptyList(); val dr = a1 / N - a0 / N; val dc = a1 % N - a0 % N; val n = maxOf(abs(dr), abs(dc)); if (n == 0) return listOf(a0); if (dr != 0 && dc != 0 && abs(dr) != abs(dc)) return emptyList(); return (0..n).map { (a0 / N + dr / n * it) * N + a0 % N + dc / n * it } }
    override fun down(x: Float, y: Float) { a0 = g.at(x, y); a1 = a0 }
    override fun move(x: Float, y: Float) { val i = g.at(x, y); if (i >= 0) a1 = i }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { val l = line(); val s = l.map { b[it] }.joinToString(""); val w0 = words.firstOrNull { (it == s || it == s.reversed()) && it !in found }; if (w0 != null && won <= 0) { found[w0] = l.toIntArray(); add(w0.length * 5, g.cx(a1 % N), g.cy(a1 / N), GREEN); bump = true; if (found.size == words.size) solve() }; a0 = -1; a1 = -1 }
    override fun press1(x: Float, y: Float) {}
    override fun show(p: Pen) {
        p.rect(2f, 15f, 96f, 96f, WHITE, 3f)
        for ((k, l) in found.values.withIndex()) p.line(g.cx(l.first() % N), g.cy(l.first() / N), g.cx(l.last() % N) + 0.01f, g.cy(l.last() / N), (BRIGHT[k % 6] and 0xFFFFFF) or 0x66000000, 7f)
        line().let { l -> if (l.isNotEmpty()) p.line(g.cx(l.first() % N), g.cy(l.first() / N), g.cx(l.last() % N) + 0.01f, g.cy(l.last() / N), 0x883D6BFF.toInt(), 7f) }
        for (i in b.indices) p.text("${b[i]}", g.cx(i % N), g.cy(i / N), 5.4f, INK)
        for ((k, w0) in words.withIndex()) { val x = 14f + k % 4 * 24; val y = 118f + k / 4 * 9; p.text(w0, x, y, 4.2f, if (w0 in found) 0xFFC2B79E.toInt() else INK); if (w0 in found) p.line(x - w0.length * 1.5f, y, x + w0.length * 1.5f, y, GREEN, 0.7f) }
    }
}

class Pipes : LevelPuzzle(0xFF1F2E3A.toInt(), "Tap pipes to turn them. Bring water to every drop without a leak") {
    private var W = 5
    private var H = 5
    private var t = IntArray(25)
    private var spin = FloatArray(25)
    private var src = 12
    private val D = arrayOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
    init { begin() }
    override val buttons get() = listOf("New puzzle")
    private fun rot(v: Int) = (v shl 1 or (v shr 3)) and 15
    override fun build() {
        W = minOf(8, 4 + level / 2); H = minOf(10, 5 + level / 2); t = IntArray(W * H); spin = FloatArray(W * H); src = H / 2 * W + W / 2; val seen = hashSetOf(src); val front = arrayListOf(src)
        while (front.isNotEmpty()) { val i = front[if (chance(0.7f)) front.size - 1 else ri(front.size)]; val o = (0..3).filter { d -> val x = i % W + D[d].first; val y = i / W + D[d].second; x in 0 until W && y in 0 until H && y * W + x !in seen && Integer.bitCount(t[i]) < 3 }; if (o.isEmpty()) { front.remove(i); continue }; val d = o[ri(o.size)]; val j = i + D[d].first + D[d].second * W; t[i] = t[i] or (1 shl d); t[j] = t[j] or (1 shl (d + 2) % 4); seen.add(j); front.add(j) }
        do { for (i in t.indices) repeat(ri(4)) { t[i] = rot(t[i]) } } while (wet().count { it } == t.size)
    }
    private fun wet(): BooleanArray { val w0 = BooleanArray(t.size); val q = ArrayDeque<Int>(); q.add(src); w0[src] = true; while (q.isNotEmpty()) { val i = q.removeFirst(); for (d in 0..3) if (t[i] shr d and 1 == 1) { val x = i % W + D[d].first; val y = i / W + D[d].second; if (x !in 0 until W || y !in 0 until H) continue; val j = y * W + x; if (!w0[j] && t[j] shr (d + 2) % 4 and 1 == 1) { w0[j] = true; q.add(j) } } }; return w0 }
    private val s get() = minOf(94f / W, 116f / H)
    private val gx get() = 50 - W * s / 2
    private val gy get() = 74 - H * s / 2
    override fun press1(x: Float, y: Float) { val c = kotlin.math.floor((x - gx) / s).toInt(); val r = kotlin.math.floor((y - gy) / s).toInt(); if (c !in 0 until W || r !in 0 until H) return; val i = r * W + c; t[i] = rot(t[i]); spin[i] = 90f; moves++; bump = true; if (wet().all { it }) solve() }
    override fun go(dt: Float) { for (i in spin.indices) spin[i] = maxOf(0f, spin[i] - dt * 700) }
    override fun show(p: Pen) {
        val w0 = wet(); for (i in t.indices) { val x = gx + (i % W + 0.5f) * s; val y = gy + (i / W + 0.5f) * s; p.rect(x - s / 2 + 0.3f, y - s / 2 + 0.3f, s - 0.6f, s - 0.6f, 0xFF2B3E4D.toInt(), 1.6f); val c = if (w0[i]) 0xFF45B8F0.toInt() else 0xFF8795A1.toInt()
            p.turn(-spin[i], x, y) { for (d in 0..3) if (t[i] shr d and 1 == 1) p.line(x, y, x + D[d].first * s * 0.46f, y + D[d].second * s * 0.46f, c, s * 0.26f); if (i == src) { p.circle(x, y, s * 0.3f, 0xFF45B8F0.toInt()); p.circle(x, y, s * 0.16f, WHITE) } else if (Integer.bitCount(t[i]) == 1) p.circle(x, y, s * 0.27f, if (w0[i]) YELLOW else 0xFF5B6975.toInt()) else p.circle(x, y, s * 0.13f, c) } }
    }
}

class FlowLines : LevelPuzzle(0xFF15171E.toInt(), "Join the matching dots. Lines may not cross and every square must be filled") {
    private var n = 5
    private var ends = IntArray(25)
    private var paths = ArrayList<ArrayList<Int>>()
    private var cur = -1
    private val C = intArrayOf(0xFFE8402F.toInt(), 0xFF3D6BFF.toInt(), 0xFF2FB573.toInt(), 0xFFFFC93C.toInt(), 0xFFFF7A2F.toInt(), 0xFF7A4FE0.toInt(), 0xFF45D6E8.toInt(), 0xFFF25C9A.toInt(), 0xFFB9C0C9.toInt(), 0xFF9A6236.toInt())
    init { begin() }
    override val buttons get() = listOf("Restart", "New puzzle")
    private fun near(a: Int, b: Int) = abs(a / n - b / n) + abs(a % n - b % n) == 1
    /** A path through every square, mixed by folding its ends, then cut into pieces. */
    override fun build() {
        n = minOf(9, 5 + (level - 1) / 3); var path = (0 until n * n).map { i -> val r = i / n; r * n + if (r % 2 == 0) i % n else n - 1 - i % n }.toMutableList()
        repeat(n * n * 12) { if (chance(0.5f)) path.reverse(); val e = path[0]; val nb = path.indices.filter { it > 1 && near(path[it], e) }; if (nb.isNotEmpty()) { val k = nb[ri(nb.size)]; path = (path.subList(0, k).reversed() + path.subList(k, path.size)).toMutableList() } }
        val k = minOf(C.size, n - 1 + ri(2)); val cuts = ArrayList<Int>(); while (true) { cuts.clear(); cuts.addAll((1 until k).map { 3 + ri(n * n - 5) }.distinct().sorted()); val b = listOf(0) + cuts + (n * n); if (cuts.size == k - 1 && b.zipWithNext().all { it.second - it.first >= 3 }) break }
        val b = listOf(0) + cuts + (n * n); ends = IntArray(n * n) { -1 }; paths = ArrayList(); for (j in 0 until k) { ends[path[b[j]]] = j; ends[path[b[j + 1] - 1]] = j; paths.add(ArrayList()) }; cur = -1
    }
    override fun reset() { for (q in paths) q.clear() }
    private val s get() = 94f / n
    private fun cell(x: Float, y: Float): Int { val c = kotlin.math.floor((x - 3) / s).toInt(); val r = kotlin.math.floor((y - 26) / s).toInt(); return if (c in 0 until n && r in 0 until n) r * n + c else -1 }
    override fun down(x: Float, y: Float) { if (won > 0) return; val i = cell(x, y); cur = -1; if (i < 0) return; if (ends[i] >= 0) { cur = ends[i]; paths[cur].clear(); paths[cur].add(i); moves++ } else { val j = paths.indexOfFirst { i in it }; if (j >= 0) { cur = j; while (paths[j].last() != i) paths[j].removeAt(paths[j].size - 1) } } }
    override fun move(x: Float, y: Float) { if (cur < 0 || won > 0) return; val i = cell(x, y); if (i < 0) return; val q = paths[cur]; var guard = 0
        while (q.isNotEmpty() && q.last() != i && guard++ < 20) { val l = q.last(); if (i in q) { while (q.last() != i) q.removeAt(q.size - 1); return }; if (q.size > 1 && ends[l] == cur) return
            val dr = i / n - l / n; val dc = i % n - l % n; val t = if (abs(dc) > abs(dr)) l + (if (dc > 0) 1 else -1) else l + (if (dr > 0) n else -n); if (t in q) { while (q.last() != t) q.removeAt(q.size - 1); continue }; if (ends[t] >= 0 && ends[t] != cur) return
            for (o in paths) if (o !== q && t in o) while (o.isNotEmpty() && t in o) o.removeAt(o.size - 1); q.add(t) }
        if (paths.withIndex().all { (j, o) -> o.size > 1 && ends[o.first()] == j && ends[o.last()] == j } && paths.sumOf { it.size } == n * n) solve() }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { cur = -1 }
    override fun press1(x: Float, y: Float) {}
    override fun note() = "Filled ${paths.sumOf { it.size } * 100 / (n * n)}%"
    override fun show(p: Pen) {
        for (i in 0 until n * n) p.rect(3 + i % n * s + 0.3f, 26 + i / n * s + 0.3f, s - 0.6f, s - 0.6f, 0xFF232731.toInt(), 1.4f)
        for ((j, q) in paths.withIndex()) { for (i in q) p.rect(3 + i % n * s + 0.3f, 26 + i / n * s + 0.3f, s - 0.6f, s - 0.6f, (C[j] and 0xFFFFFF) or 0x33000000, 1.4f); for ((a, b) in q.zipWithNext()) p.line(3 + (a % n + 0.5f) * s, 26 + (a / n + 0.5f) * s, 3 + (b % n + 0.5f) * s, 26 + (b / n + 0.5f) * s, C[j], s * 0.34f) }
        for (i in 0 until n * n) if (ends[i] >= 0) p.circle(3 + (i % n + 0.5f) * s, 26 + (i / n + 0.5f) * s, s * 0.36f, C[ends[i]])
    }
}

class WaterSort : LevelPuzzle(0xFF2B2140.toInt(), "Pour until every tube holds one colour. Water only goes on the same colour or into an empty tube") {
    private var tubes = ArrayList<ArrayList<Int>>()
    private var first = listOf<List<Int>>()
    private val past = ArrayList<List<List<Int>>>()
    private var sel = -1
    init { begin() }
    private val C = intArrayOf(0xFFE8402F.toInt(), 0xFF3D6BFF.toInt(), 0xFF2FB573.toInt(), 0xFFFFC93C.toInt(), 0xFFFF7A2F.toInt(), 0xFFA46BFF.toInt(), 0xFF45D6E8.toInt(), 0xFFF78FBF.toInt(), 0xFF9AA3B2.toInt(), 0xFF8A5A3B.toInt())
    override val buttons get() = listOf("Undo", "Restart", "New puzzle")
    private fun can(a: List<Int>, b: List<Int>) = a.isNotEmpty() && b.size < 4 && (b.isEmpty() || b.last() == a.last())
    private fun pour(l: List<List<Int>>, a: Int, b: Int): List<List<Int>> { val x = l[a].toMutableList(); val y = l[b].toMutableList(); val c = x.last(); while (x.isNotEmpty() && x.last() == c && y.size < 4) y.add(x.removeAt(x.size - 1)); return l.mapIndexed { i, q -> if (i == a) x else if (i == b) y else q } }
    private fun done(l: List<List<Int>>) = l.all { it.isEmpty() || (it.size == 4 && it.distinct().size == 1) }
    private fun solvable(s: List<List<Int>>): Boolean { val seen = HashSet<String>(); val st = ArrayList<List<List<Int>>>(); st.add(s); var n = 0; while (st.isNotEmpty() && n++ < 6000) { val l = st.removeAt(st.size - 1); if (done(l)) return true; if (!seen.add(l.map { it.joinToString("") { c -> "${'a' + c}" } }.sorted().joinToString("/"))) continue; for (a in l.indices) { if (l[a].isEmpty() || (l[a].size == 4 && l[a].distinct().size == 1)) continue; var empty = false; for (b in l.indices) if (a != b && can(l[a], l[b])) { if (l[b].isEmpty()) { if (empty || l[a].distinct().size == 1) continue; empty = true }; st.add(pour(l, a, b)) } } }; return false }
    override fun build() { val n = minOf(10, 3 + level / 2); for (t in 0..30) { val d = (0 until n * 4).map { it / 4 }.shuffled(rnd); val l = d.chunked(4) + listOf(emptyList(), emptyList()); if (l.any { it.size == 4 && it.distinct().size == 1 }) continue; if (solvable(l)) { first = l; break } else first = (0 until n).map { i -> listOf(i, i, (i + 1) % n, (i + 1) % n) } + listOf(emptyList(), emptyList()) }; reset() }
    override fun reset() { tubes = ArrayList(first.map { ArrayList(it) }); past.clear(); sel = -1 }
    override fun undo() { past.removeLastOrNull()?.let { l -> tubes = ArrayList(l.map { ArrayList(it) }) }; sel = -1 }
    private val per get() = if (tubes.size > 6) (tubes.size + 1) / 2 else tubes.size
    private fun spot(i: Int): FloatArray { val row = i / per; val k = if (row == 0) per else tubes.size - per; return floatArrayOf(50 + (i % per - (k - 1) / 2f) * minOf(16f, 96f / per), if (tubes.size > 6) 46f + row * 56 else 72f) }
    override fun press1(x: Float, y: Float) { val i = tubes.indices.firstOrNull { val s = spot(it); abs(s[0] - x) < minOf(16f, 96f / per) / 2 && abs(s[1] - y) < 27 } ?: return; if (sel < 0) { if (tubes[i].isNotEmpty()) sel = i } else if (sel == i) sel = -1 else if (can(tubes[sel], tubes[i])) { past.add(tubes.map { it.toList() }); tubes = ArrayList(pour(tubes, sel, i).map { ArrayList(it) }); sel = -1; moves++; bump = true; if (done(tubes)) solve() } else { sel = if (tubes[i].isNotEmpty()) i else -1 } }
    override fun show(p: Pen) { for (i in tubes.indices) { val s = spot(i); val y = s[1] - (if (i == sel) 4 else 0); p.rect(s[0] - 5.2f, y - 21, 10.4f, 43f, 0x55FFFFFF, 5f); p.rect(s[0] - 4.2f, y - 20, 8.4f, 41f, 0xFF1C1530.toInt(), 4.2f); for ((k, c) in tubes[i].withIndex()) p.rect(s[0] - 4.2f, y + 12 - k * 9.4f - (if (k == 0) 0f else 0.2f), 8.4f, if (k == 0) 9f else 9.6f, C[c], if (k == 0) 4f else 0.6f); p.rect(s[0] - 6.2f, y - 22, 12.4f, 2.2f, 0x88FFFFFF.toInt(), 1.1f) } }
}

class SlidePuzzle : LevelPuzzle(0xFF2E3B4E.toInt(), "Slide the tiles until the numbers are in order") {
    private var n = 3
    private var b = IntArray(9)
    private var first = IntArray(9)
    init { begin() }
    override val buttons get() = listOf("Restart", "New puzzle")
    override fun build() { n = if (level < 3) 3 else if (level < 7) 4 else 5; b = IntArray(n * n) { (it + 1) % (n * n) }; var e = n * n - 1; var last = -1; repeat(20 + level * 12) { val o = listOf(e - 1, e + 1, e - n, e + n).filter { it in b.indices && it != last && abs(it % n - e % n) + abs(it / n - e / n) == 1 }; val t = o[ri(o.size)]; b[e] = b[t]; b[t] = 0; last = e; e = t }; if (b.indices.all { b[it] == (it + 1) % (n * n) }) build() else first = b.copyOf() }
    override fun reset() { b = first.copyOf() }
    private val s get() = 92f / n
    override fun press1(x: Float, y: Float) { val c = kotlin.math.floor((x - 4) / s).toInt(); val r = kotlin.math.floor((y - 28) / s).toInt(); if (c !in 0 until n || r !in 0 until n) return; val e = b.indexOf(0); val er = e / n; val ec = e % n; if ((r == er) == (c == ec)) return
        if (r == er) { var k = ec; val d = if (c > ec) 1 else -1; while (k != c) { b[r * n + k] = b[r * n + k + d]; k += d } } else { var k = er; val d = if (r > er) 1 else -1; while (k != r) { b[k * n + c] = b[(k + d) * n + c]; k += d } }
        b[r * n + c] = 0; moves++; bump = true; if (b.indices.all { b[it] == (it + 1) % (n * n) }) solve() }
    override fun show(p: Pen) { p.rect(2.6f, 26.6f, 94.8f, 94.8f, 0xFF1B2432.toInt(), 3f); for (i in b.indices) if (b[i] > 0) { val x = 4 + i % n * s; val y = 28 + i / n * s; val ok = b[i] == i + 1; p.rect(x + 0.6f, y + 0.6f, s - 1.2f, s - 1.2f, if (ok) 0xFF2FB573.toInt() else 0xFFF0B429.toInt(), 3f); p.rect(x + 0.6f, y + 0.6f, s - 1.2f, s - 2.6f, if (ok) 0xFF46CC8A.toInt() else 0xFFFFCB52.toInt(), 3f); p.text("${b[i]}", x + s / 2, y + s / 2 - 0.4f, s * 0.42f, INK) } }
}

class CodeBreaker : LevelPuzzle(0xFF33261F.toInt(), "Crack the colour code. A black peg is the right colour in the right place, a white peg the right colour elsewhere") {
    private var n = 4
    private var colors = 6
    private var code = IntArray(4)
    private val rows = ArrayList<IntArray>()
    private var cur = IntArray(4) { -1 }
    private var lost = 0f
    private val C = intArrayOf(0xFFE8402F.toInt(), 0xFF3D6BFF.toInt(), 0xFF2FB573.toInt(), 0xFFFFC93C.toInt(), 0xFFA46BFF.toInt(), 0xFFFF8A2F.toInt(), 0xFF45D6E8.toInt(), 0xFFF78FBF.toInt())
    init { begin() }
    override val buttons get() = listOf("Clear", "Check")
    override fun note() = "${8 - rows.size} tries left"
    override fun build() { n = if (level < 5) 4 else 5; colors = minOf(8, 5 + level / 2); code = IntArray(n) { ri(colors) }; rows.clear(); cur = IntArray(n) { -1 }; lost = 0f }
    private fun rate(g: IntArray): Pair<Int, Int> { val b = g.indices.count { g[it] == code[it] }; return b to (0 until colors).sumOf { c -> minOf(g.count { it == c }, code.count { it == c }) } - b }
    override fun press1(x: Float, y: Float) { if (lost > 0) return; if (y > 136) { if (x < 50) cur.fill(-1) else if (cur.all { it >= 0 }) { rows.add(cur); bump = true; val r = rate(cur); cur = IntArray(n) { -1 }; if (r.first == n) { score += (8 - rows.size) * 20; solve() } else if (rows.size == 8) lost = 2.6f } else shake = 0.3f; return }
        if (y > 120) { val c = ((x - 2) / (96f / colors)).toInt().coerceIn(0, colors - 1); val i = cur.indexOf(-1); if (i >= 0) cur[i] = c } else { val i = ((x - 8) / 13).toInt(); if (abs(y - (112 - rows.size * 12.4f)) < 7 && i in 0 until n) cur[i] = -1 } }
    override fun go(dt: Float) { if (lost > 0) { lost -= dt; if (lost <= 0) { over = true; verdict = "The code stayed locked" } } }
    override fun show(p: Pen) {
        for (r in 0..7) { val y = 112 - r * 12.4f; p.rect(4f, y - 5.6f, 92f, 11.2f, if (r == rows.size) 0xFF5B4436.toInt() else 0xFF46352B.toInt(), 3f); val g = rows.getOrNull(r) ?: if (r == rows.size) cur else null
            for (i in 0 until n) { val x = 14f + i * 13; val c = g?.get(i) ?: -1; p.circle(x, y, 4.4f, if (c < 0) 0xFF2A1F19.toInt() else C[c]); if (c >= 0) p.circle(x - 1.2f, y - 1.4f, 1f, 0x88FFFFFF.toInt()) }
            rows.getOrNull(r)?.let { val q = rate(it); for (k in 0 until n) p.circle(78f + k % 3 * 5.4f, y - 2.4f + k / 3 * 4.8f, 1.8f, if (k < q.first) INK else if (k < q.first + q.second) WHITE else 0xFF2A1F19.toInt()) } }
        if (lost > 0) for (i in 0 until n) p.circle(50 + (i - (n - 1) / 2f) * 13, 17f, 5f, C[code[i]])
        for (c in 0 until colors) p.circle(2 + (c + 0.5f) * 96f / colors, 128f, 4.8f, C[c])
    }
}

class PegJump : LevelPuzzle(0xFF4A2E1B.toInt(), "Jump one peg over another to take it away. Leave just one") {
    private val ok = BooleanArray(49) { (it / 7 in 2..4) || (it % 7 in 2..4) }
    private var b = BooleanArray(49)
    private var first = BooleanArray(49)
    private val past = ArrayList<BooleanArray>()
    private var sel = -1
    private val g = Grid(7, 7, 4f, 28f, 13.1f)
    init { begin() }
    override val buttons get() = listOf("Undo", "Restart", "New puzzle")
    override fun note() = "${b.count { it }} pegs"
    private fun over2(a: Int, t: Int): Int { val dr = t / 7 - a / 7; val dc = t % 7 - a % 7; return if ((abs(dr) == 2 && dc == 0) || (abs(dc) == 2 && dr == 0)) (a + t) / 2 else -1 }
    override fun build() { while (true) { b = BooleanArray(49); b[(0..48).filter { ok[it] }.let { it[ri(it.size)] }] = true; var n = 0; val goal = minOf(24, 4 + level * 2); while (n < goal) { val l = ArrayList<IntArray>(); for (a in 0..48) if (b[a]) for (d in intArrayOf(1, -1, 7, -7)) { val m = a + d; val z = a + 2 * d; if (z in 0..48 && m in 0..48 && ok[z] && ok[m] && over2(a, z) == m && !b[m] && !b[z]) l.add(intArrayOf(a, m, z)) }; if (l.isEmpty()) break; val k = l[ri(l.size)]; b[k[0]] = false; b[k[1]] = true; b[k[2]] = true; n++ }; if (n == goal || n > 12) break }; first = b.copyOf(); past.clear(); sel = -1 }
    override fun reset() { b = first.copyOf(); past.clear(); sel = -1 }
    override fun undo() { past.removeLastOrNull()?.let { b = it }; sel = -1 }
    override fun press1(x: Float, y: Float) { val i = g.at(x, y); if (i < 0 || !ok[i]) return; if (b[i]) { sel = i; return }; if (sel >= 0) { val m = over2(sel, i); if (m >= 0 && b[m]) { past.add(b.copyOf()); b[sel] = false; b[m] = false; b[i] = true; sel = i; moves++; bump = true; burst(g.cx(m % 7), g.cy(m / 7), 0xFFFFD98A.toInt(), 6, 20f); if (b.count { it } == 1) solve() } } }
    override fun show(p: Pen) { p.circle(50f, 74f, 49f, 0xFF6B4226.toInt()); p.circle(50f, 74f, 47f, 0xFF8A5632.toInt()); for (i in 0..48) if (ok[i]) { val x = g.cx(i % 7); val y = g.cy(i / 7); p.circle(x, y, 4.6f, 0xFF4A2E1B.toInt()); if (b[i]) { p.circle(x, y - 0.4f, 4.4f, if (i == sel) YELLOW else 0xFFE8D8C0.toInt()); p.circle(x - 1.2f, y - 1.8f, 1.2f, WHITE) } else if (sel >= 0 && over2(sel, i).let { it >= 0 && b[it] }) p.circle(x, y, 1.6f, GREEN) } }
}

class LightBeam : LevelPuzzle(0xFF10121C.toInt(), "Tap mirrors to turn them. Send the beam through every crystal") {
    private val W = 7
    private val H = 8
    private var m = IntArray(56)
    private var gems = setOf<Int>()
    private var row = 0
    private var rock = setOf<Int>()
    private val g = Grid(W, H, 4f, 22f, 13.1f)
    init { begin() }
    override val buttons get() = listOf("New puzzle")
    private fun trace(): List<Int> { val o = ArrayList<Int>(); var x = -1; var y = row; var dx = 1; var dy = 0; repeat(150) { x += dx; y += dy; if (x !in 0 until W || y !in 0 until H) return o; val i = y * W + x; if (i in rock) return o; o.add(i); if (m[i] == 1) { val t = dx; dx = -dy; dy = -t } else if (m[i] == 2) { val t = dx; dx = dy; dy = t } }; return o }
    override fun build() {
        while (true) { m = IntArray(56); rock = emptySet(); row = ri(H); val n = minOf(20, 7 + level); for (i in (0..55).shuffled(rnd).take(n)) m[i] = 1 + ri(2); val t = trace(); val hits = t.count { m[it] > 0 }; if (hits < minOf(9, 2 + level / 2) || t.distinct().size < 10) continue
            val plain = t.distinct().filter { m[it] == 0 }; if (plain.size < 4) continue; val k = minOf(5, 1 + level / 3); gems = (listOf(plain.last()) + plain.drop(3).shuffled(rnd).take(k - 1)).toSet(); rock = (0..55).filter { it !in t && m[it] == 0 }.shuffled(rnd).take(minOf(6, level / 2)).toSet()
            repeat(20) { for (i in m.indices) if (m[i] > 0) m[i] = 1 + ri(2); if (!trace().containsAll(gems)) return } }
    }
    override fun press1(x: Float, y: Float) { val i = g.at(x, y); if (i >= 0 && m[i] > 0) { m[i] = 3 - m[i]; moves++; bump = true; if (trace().containsAll(gems)) solve() } }
    override fun show(p: Pen) {
        for (i in 0..55) { p.rect(g.x + i % W * g.s + 0.3f, g.y + i / W * g.s + 0.3f, g.s - 0.6f, g.s - 0.6f, if (i in rock) 0xFF474C5C.toInt() else 0xFF1B1F2E.toInt(), 1.6f) }
        val t = trace(); var px0 = g.x - 2; var py0 = g.cy(row); for (i in t) { val x = g.cx(i % W); val y = g.cy(i / W); p.line(px0, py0, x, y, 0x55FF5A7A, 3f); p.line(px0, py0, x, y, 0xFFFF8FA5.toInt(), 1f); px0 = x; py0 = y }
        for (i in 0..55) { val x = g.cx(i % W); val y = g.cy(i / W); if (m[i] > 0) { val d = if (m[i] == 1) -1 else 1; p.line(x - 4.4f, y - 4.4f * d, x + 4.4f, y + 4.4f * d, 0xFF8FB8E8.toInt(), 2.2f); p.line(x - 4.4f, y - 4.4f * d, x + 4.4f, y + 4.4f * d, WHITE, 0.8f) }; if (i in gems) { val c = if (i in t) 0xFF45F0B0.toInt() else 0xFF5B6275.toInt(); p.poly(c, x, y - 4.6f, x + 3.6f, y, x, y + 4.6f, x - 3.6f, y); p.poly(0x55FFFFFF, x, y - 4.6f, x + 3.6f, y, x, y) } }
        p.poly(RED, 0f, g.cy(row) - 4, 4f, g.cy(row), 0f, g.cy(row) + 4)
    }
}

class IceSlide : LevelPuzzle(0xFFBFE3F5.toInt(), "Swipe. You slide until something stops you. Come to rest on the hole", INK) {
    private val W = 8
    private val H = 10
    private var rock = BooleanArray(80)
    private var me = 0
    private var start = 0
    private var goal = 0
    private var need = 0
    private var fx = 0f
    private var fy = 0f
    private val g = Grid(W, H, 4f, 18f, 11.5f)
    private val D = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    init { begin() }
    override val buttons get() = listOf("Restart", "New puzzle")
    override fun note() = "Moves $moves of $need"
    private fun slide(i: Int, d: Pair<Int, Int>): Int { var x = i % W; var y = i / W; while (true) { val nx = x + d.first; val ny = y + d.second; if (nx !in 0 until W || ny !in 0 until H || rock[ny * W + nx]) return y * W + x; x = nx; y = ny } }
    override fun build() { val want = minOf(13, 3 + level); var t = 0; while (true) { t++; rock = BooleanArray(80); for (i in (0..79).shuffled(rnd).take(10 + ri(9))) rock[i] = true; start = (0..79).filter { !rock[it] }.let { it[ri(it.size)] }; val d = HashMap<Int, Int>(); val q = ArrayDeque<Int>(); d[start] = 0; q.add(start); while (q.isNotEmpty()) { val c = q.removeFirst(); for (k in D) { val n = slide(c, k); if (n !in d) { d[n] = d[c]!! + 1; q.add(n) } } }; val far = d.maxByOrNull { it.value }!!; if (far.value >= want - t / 60) { goal = d.filter { it.value == minOf(far.value, want) }.keys.let { it.toList()[ri(it.size)] }; need = d[goal]!!; break } }; reset() }
    override fun reset() { me = start; fx = g.cx(me % W); fy = g.cy(me / W) }
    override fun swipe(sx: Int, sy: Int) { if (won > 0) return; val n = slide(me, sx to sy); if (n != me) { me = n; moves++; bump = true; if (me == goal) { score += maxOf(0, (need * 2 - moves) * 5); solve() } } }
    override fun press1(x: Float, y: Float) {}
    override fun step(dt: Float) { super.step(dt); val k = minOf(1f, dt * 14); fx += (g.cx(me % W) - fx) * k; fy += (g.cy(me / W) - fy) * k }
    override fun show(p: Pen) {
        p.rect(3f, 17f, 94f, 117f, 0xFF8FC7E5.toInt(), 3f); for (i in 0..79) { val x = g.x + i % W * g.s; val y = g.y + i / W * g.s; p.rect(x + 0.2f, y + 0.2f, g.s - 0.4f, g.s - 0.4f, if ((i + i / W) % 2 == 0) 0xFFE3F5FD.toInt() else 0xFFD8F0FB.toInt(), 1f); if (i == goal) { p.circle(x + g.s / 2, y + g.s / 2, 4.6f, 0xFF2B5B78.toInt()); p.circle(x + g.s / 2, y + g.s / 2 + 0.8f, 3.6f, 0xFF123A52.toInt()) }; if (rock[i]) { p.rect(x + 0.8f, y + 1.2f, g.s - 1.6f, g.s - 2, 0xFF6E7F8E.toInt(), 3f); p.rect(x + 0.8f, y + 1.2f, g.s - 1.6f, 4f, WHITE, 2f) } }
        p.circle(fx, fy + 0.8f, 4.4f, 0x44000000); p.circle(fx, fy, 4.4f, 0xFF20252E.toInt()); p.circle(fx, fy + 1, 2.9f, WHITE); p.circle(fx - 1.5f, fy - 1.4f, 0.9f, WHITE); p.circle(fx + 1.5f, fy - 1.4f, 0.9f, WHITE); p.circle(fx - 1.5f, fy - 1.4f, 0.45f, INK); p.circle(fx + 1.5f, fy - 1.4f, 0.45f, INK); p.poly(ORANGE, fx - 1, fy, fx + 1, fy, fx, fy + 1.4f)
    }
}
