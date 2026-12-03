package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sign

/** Eight ball against the computer. */
class Pool : Game(0xFF23180F.toInt(), "Drag anywhere to aim, pull the cue on the right and let go. Clear your group, then the black") {
    private class B(@JvmField var x: Float, @JvmField var y: Float, @JvmField val n: Int) { @JvmField var vx = 0f; @JvmField var vy = 0f; @JvmField var gone = false }
    private val L = 12f
    private val R = 80f
    private val T = 12f
    private val BT = 140f
    private val Q = 2.6f
    private val balls = ArrayList<B>()
    private var a = -pi / 2
    private var pull = 0f
    private var mode = 0
    private var mine = true
    private var group = intArrayOf(0, 0)
    private var moving = false
    private val potted = ArrayList<Int>()
    private var first = -1
    private var wait = 0f
    private var level = 1
    private var note = "Break"
    private var end = 0f
    private var wonIt = false
    private var lx = 0f
    private var ly = 0f
    private val COL = intArrayOf(0xFFF2B705.toInt(), 0xFF2E50D8.toInt(), 0xFFD6283B.toInt(), 0xFF6A2EA0.toInt(), 0xFFFF7A2F.toInt(), 0xFF1F8A4C.toInt(), 0xFF7A1F2B.toInt(), 0xFF14141A.toInt())
    private val P = arrayOf(L + 0.6f to T + 0.6f, R - 0.6f to T + 0.6f, L - 0.6f to 76f, R + 0.6f to 76f, L + 0.6f to BT - 0.6f, R - 0.6f to BT - 0.6f)
    init { rack() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 8) }
    private fun rack() { balls.clear(); balls.add(B(46f, 112f, 0)); val o = listOf(1, 9, 2, 10, 8, 3, 11, 4, 12, 5, 13, 6, 14, 7, 15); var k = 0; for (r in 0..4) for (i in 0..r) balls.add(B(46f + (i - r / 2f) * Q * 2.03f, 46f - r * Q * 1.77f, o[k++])); group = intArrayOf(0, 0); mine = true; moving = false; note = "Break"; end = 0f; a = -pi / 2 }
    private fun grp(n: Int) = if (n in 1..7) 1 else if (n in 9..15) 2 else 0
    private fun hop(l: List<B>, dt: Float, live: Boolean): Boolean {
        var any = false
        for (b in l) if (!b.gone) { b.x += b.vx * dt; b.y += b.vy * dt; val v = hypot(b.vx, b.vy); if (v > 0.5f) { val k = maxOf(0f, v - (16 + v * 0.25f) * dt) / v; b.vx *= k; b.vy *= k; any = true } else { b.vx = 0f; b.vy = 0f }
            for ((px1, py1) in P) if (hypot(b.x - px1, b.y - py1) < 4f) { b.gone = true; b.vx = 0f; b.vy = 0f; if (live) { potted.add(b.n); bump = true; burst(px1, py1, if (b.n == 0) WHITE else COL[(b.n - 1) % 8], 6, 20f) } }
            if (b.gone) continue; if (b.x < L + Q && abs(b.y - 76) > 3.2f) { b.x = L + Q; b.vx = abs(b.vx) * 0.82f }; if (b.x > R - Q && abs(b.y - 76) > 3.2f) { b.x = R - Q; b.vx = -abs(b.vx) * 0.82f }; if (b.y < T + Q) { b.y = T + Q; b.vy = abs(b.vy) * 0.82f }; if (b.y > BT - Q) { b.y = BT - Q; b.vy = -abs(b.vy) * 0.82f } }
        for (i in l.indices) { val p = l[i]; if (p.gone) continue; for (j in i + 1 until l.size) { val q = l[j]; if (q.gone) continue; val dx = q.x - p.x; val dy = q.y - p.y; if (abs(dx) > Q * 2 || abs(dy) > Q * 2) continue; val d = hypot(dx, dy); if (d < Q * 2 && d > 0.001f) { val nx = dx / d; val ny = dy / d; val o = (Q * 2 - d) / 2; p.x -= nx * o; p.y -= ny * o; q.x += nx * o; q.y += ny * o; val rv = (q.vx - p.vx) * nx + (q.vy - p.vy) * ny; if (rv < 0) { if (first < 0 && live) { if (p.n == 0) first = q.n else if (q.n == 0) first = p.n }; val im = -rv * 0.97f; p.vx -= im * nx; p.vy -= im * ny; q.vx += im * nx; q.vy += im * ny } } } }
        return any
    }
    private fun shoot(ang: Float, v: Float) { val c = balls[0]; c.vx = cs(ang) * v; c.vy = sn(ang) * v; moving = true; potted.clear(); first = -1; note = "" }
    override fun down(x: Float, y: Float) { if (!mine || moving || end > 0) return; mode = if (x > 85) 2 else 1; lx = x; ly = y; pull = 0f }
    override fun move(x: Float, y: Float) { if (mode == 1) { val c = balls[0]; val k = atan2(y - c.y, x - c.x) - atan2(ly - c.y, lx - c.x); var d = k; while (d > pi) d -= 2 * pi; while (d < -pi) d += 2 * pi; a += d; lx = x; ly = y } else if (mode == 2) pull = ((y - ly) / 60).coerceIn(0f, 1f) }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { if (mode == 2 && pull > 0.05f && mine && !moving) shoot(a, 20 + pull * 210); if (mode == 1 && hypot(dx, dy) < 2) { val c = balls[0]; a = atan2(y - c.y, x - c.x) }; mode = 0; pull = 0f }
    private fun targets(me: Int): List<B> { val g = group[me]; val own = balls.filter { !it.gone && it.n > 0 && (if (g == 0) it.n != 8 else grp(it.n) == g) }; return own.ifEmpty { balls.filter { !it.gone && it.n == 8 } } }
    private fun think() {
        val c = balls[0]; var best = r(0f, 2 * pi); var bv = 140f; var top = -1e9f; val tg = targets(1); val tries = ArrayList<FloatArray>()
        for (b in tg) for ((px1, py1) in P) { val d = hypot(px1 - b.x, py1 - b.y); if (d < 0.1f) continue; val gx = b.x - (px1 - b.x) / d * Q * 2; val gy = b.y - (py1 - b.y) / d * Q * 2; val e = hypot(gx - c.x, gy - c.y); if (e < 0.1f) continue; val cut = ((gx - c.x) * (px1 - b.x) + (gy - c.y) * (py1 - b.y)) / (e * d); if (cut > 0.2f) tries.add(floatArrayOf(atan2(gy - c.y, gx - c.x), 70 + (e + d) * 0.8f, cut * 60 - e * 0.1f - d * 0.15f)) }
        for (b in tg) tries.add(floatArrayOf(atan2(b.y - c.y, b.x - c.x), 110f, -40f)); tries.sortByDescending { it[2] }
        for (t in tries.take(8 + level * 4)) { val sim = balls.map { B(it.x, it.y, it.n).also { o -> o.gone = it.gone } }; sim[0].vx = cs(t[0]) * t[1]; sim[0].vy = sn(t[0]) * t[1]; var n = 0; while (n++ < 260 && hop(sim, 0.02f, false)) {}; var s = t[2] * 0.1f; for ((i, q) in sim.withIndex()) if (q.gone && !balls[i].gone) s += if (q.n == 0) -60f else if (q.n == 8) (if (tg[0].n == 8) 200f else -200f) else if (tg.any { it.n == q.n }) 40f else -15f; if (s > top) { top = s; best = t[0]; bv = t[1] } }
        val er = (0.045f - level * 0.005f).coerceAtLeast(0.003f); a = best + r(-er, er); shoot(a, bv)
    }
    private fun settle() {
        val me = if (mine) 0 else 1; val foul = 0 in potted || first < 0 || (group[me] != 0 && first != 8 && grp(first) != group[me]) || (group[me] != 0 && first == 8 && balls.any { !it.gone && grp(it.n) == group[me] }) || (group[me] != 0 && first == 8 && potted.any { grp(it) == group[me] })
        if (8 in potted) { val clear = group[me] != 0 && balls.none { !it.gone && grp(it.n) == group[me] }; wonIt = (clear && !foul) == mine; end = 2.4f; note = if (wonIt) "You win" else "Computer wins"; if (wonIt) add(200 + level * 50, 46f, 70f, YELLOW); return }
        val col = potted.filter { it in 1..15 && it != 8 }; if (group[me] == 0 && col.isNotEmpty() && !foul) { group[me] = grp(col[0]); group[1 - me] = 3 - group[me] }
        val own = col.count { grp(it) == group[me] }; if (mine) score += own * 20
        if (foul) { note = if (mine) "Foul" else "Computer fouls"; if (0 in potted) { val c = balls[0]; c.gone = false; c.x = 46f; c.y = 112f; while (balls.any { it.n > 0 && !it.gone && hypot(it.x - c.x, it.y - c.y) < Q * 2 }) c.x += 1.3f }; mine = !mine } else if (own == 0) { mine = !mine; note = if (mine) "Your turn" else "Computer" } else note = if (mine) "Go again" else "Computer again"
        wait = 1f
    }
    override fun step(dt: Float) {
        if (end > 0) { end -= dt; if (end <= 0) { if (wonIt) { level = minOf(8, level + 1); reached = level; rack() } else { over = true; verdict = note } }; return }
        if (moving) { var go = false; repeat(5) { go = hop(balls, dt / 5, true) }; if (!go) { moving = false; settle() }; return }
        if (!mine) { wait -= dt; if (wait <= 0) think() }
    }
    private fun ball(p: Pen, x: Float, y: Float, n: Int, q: Float) { p.circle(x + 0.3f, y + 0.5f, q, 0x55000000); if (n == 0) { p.circle(x, y, q, 0xFFF8F6EE.toInt()); return }; val c = COL[(n - 1) % 8]; p.circle(x, y, q, if (n > 8) 0xFFF8F6EE.toInt() else c); if (n > 8) p.rect(x - q * 0.9f, y - q * 0.45f, q * 1.8f, q * 0.9f, c, q * 0.3f); p.circle(x, y, q * 0.42f, WHITE); p.text("$n", x, y, q * 0.7f, INK) }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg); p.rect(L - 5, T - 5, R - L + 10, BT - T + 10, 0xFF6B3A1E.toInt(), 4f); p.rect(L - 1, T - 1, R - L + 2, BT - T + 2, 0xFF0F5A38.toInt()); p.rect(L, T, R - L, BT - T, 0xFF17784B.toInt()); p.line(L, 112f, R, 112f, 0x33FFFFFF, 0.4f); for ((x, y) in P) p.circle(x, y, 3.8f, 0xFF0B0B0D.toInt())
        for (b in balls) if (!b.gone) ball(p, b.x, b.y, b.n, Q)
        if (mine && !moving && end <= 0 && !balls[0].gone) { val c = balls[0]; val dx = cs(a); val dy = sn(a); var d = 0f; var hit: B? = null; while (d < 170) { d += 0.5f; val x = c.x + dx * d; val y = c.y + dy * d; if (x < L + Q || x > R - Q || y < T + Q || y > BT - Q) break; hit = balls.firstOrNull { it.n > 0 && !it.gone && hypot(it.x - x, it.y - y) < Q * 2 }; if (hit != null) break }; p.line(c.x + dx * Q, c.y + dy * Q, c.x + dx * d, c.y + dy * d, 0xAAFFFFFF.toInt(), 0.4f); p.ring(c.x + dx * d, c.y + dy * d, Q, 0xAAFFFFFF.toInt(), 0.4f); hit?.let { val nx = it.x - c.x - dx * d; val ny = it.y - c.y - dy * d; val m = hypot(nx, ny).coerceAtLeast(0.1f); p.line(it.x, it.y, it.x + nx / m * 14, it.y + ny / m * 14, 0xAAFFE08A.toInt(), 0.5f) }; val k = 4 + pull * 16; p.line(c.x - dx * k, c.y - dy * k, c.x - dx * (k + 46), c.y - dy * (k + 46), 0xFFD9A35A.toInt(), 1.2f) }
        p.rect(88f, 30f, 9f, 80f, 0xFF3A281A.toInt(), 4f); p.rect(89.4f, 31.4f, 6.2f, 77 * pull, if (pull > 0.75f) RED else YELLOW, 3f); p.rect(87f, 31f + pull * 70, 11f, 6f, WHITE, 3f); p.text("PULL", 92.5f, 116f, 4f, WHITE)
        p.text("Level $level", 3f, 3f, 4f, WHITE, -1); p.text(note, 50f, 3f, 4.6f, YELLOW); val g = group[0]; p.text(if (g == 1) "You: plain" else if (g == 2) "You: striped" else "Open table", 97f, 3f, 4f, WHITE, 1)
        for (me in 0..1) { val l = (if (group[me] == 1) 1..7 else if (group[me] == 2) 9..15 else IntRange.EMPTY).filter { n -> balls.any { it.n == n && !it.gone } }; for ((i, n) in l.withIndex()) ball(p, (if (me == 0) 88f else 95f) + 1f, 124f + i * 3.4f, n, 1.5f) }
    }
}

/** Three a side, small goals, first to lead after ninety seconds. */
class StreetFootball : PadGame(0xFF2E6B3A.toInt(), "Run with the stick. PASS to a team mate, SHOOT at the far goal, TACKLE when they have the ball", "SHOOT", "PASS", "TACKLE") {
    private class M(val hx: Float, val hy: Float, val us: Boolean, val keep: Boolean) { var x = hx; var y = hy; var vx = 0f; var vy = 0f; var out = 0f; var walk = 0f; var dir = 1; var think = 0f }
    private val ms = ArrayList<M>()
    private var bx = 50f
    private var by = 58f
    private var bvx = 0f
    private var bvy = 0f
    private var own: M? = null
    private var me: M
    private var free = 0f
    private var gU = 0
    private var gT = 0
    private var level = 1
    private var pause = 1.5f
    private var msg = "KICK OFF"
    private var clock = 90f
    private var slide = 0f
    private var lastTouch: M? = null
    private val TEAMS = arrayOf("Park Lane", "Railway XI", "Harbour", "Old Town", "Night Owls", "Steel City", "Royals", "Champions")
    init { for (us in listOf(true, false)) { val s = if (us) 1 else -1; ms.add(M(50f, 58f + s * 46, us, true)); ms.add(M(26f, 58f + s * 22, us, false)); ms.add(M(74f, 58f + s * 22, us, false)); ms.add(M(50f, 58f + s * 9, us, false)) }; me = ms[3]; lives = 2 }
    override fun startAt(n: Int) { level = n.coerceIn(1, 8) }
    private fun kickoff(us: Boolean) { for (m in ms) { m.x = m.hx; m.y = m.hy; m.vx = 0f; m.vy = 0f; m.out = 0f }; bx = 50f; by = 58f + if (us) 3 else -3; bvx = 0f; bvy = 0f; own = null; free = 0f; pause = 1.3f; me = ms[3] }
    private fun kick(from: M, tx: Float, ty: Float, v: Float) { val d = hypot(tx - bx, ty - by).coerceAtLeast(0.1f); bvx = (tx - bx) / d * v; bvy = (ty - by) / d * v; own = null; free = 0.28f; lastTouch = from; bump = from.us }
    private fun run(m: M, tx: Float, ty: Float, sp: Float, dt: Float) { val dx = tx - m.x; val dy = ty - m.y; val d = hypot(dx, dy); if (d > 1) { m.vx += (dx / d * sp - m.vx) * minOf(1f, dt * 7); m.vy += (dy / d * sp - m.vy) * minOf(1f, dt * 7) } else { m.vx *= 1 - minOf(1f, dt * 8); m.vy *= 1 - minOf(1f, dt * 8) } }
    override fun step(dt: Float) {
        c.step(); if (pause > 0) { pause -= dt; return }
        clock -= dt; free -= dt; slide -= dt
        if (clock <= 0) { if (gU > gT) { add(200 + (gU - gT) * 50, 50f, 50f, YELLOW); level++; reached = minOf(8, level); if (level > 8) { over = true; verdict = "League champions"; return }; msg = "WON $gU : $gT" } else { hurt(); msg = if (gU == gT) "DRAW" else "LOST $gU : $gT"; if (over) { verdict = "Out in round $level"; return } }; gU = 0; gT = 0; clock = 90f; kickoff(true); pause = 2.4f; return }
        own?.let { if (it.us && !it.keep) me = it }
        if (own == null || own?.us == false) { val n = ms.filter { it.us && !it.keep }.minByOrNull { hypot(it.x - bx, it.y - by) }!!; if (hypot(n.x - bx, n.y - by) + 6 < hypot(me.x - bx, me.y - by)) me = n }
        val has = own === me; val sp = if (has) 25f else 28f; if (me.out <= 0 && slide <= 0) { me.vx += (c.x * sp - me.vx) * minOf(1f, dt * 9); me.vy += (c.y * sp - me.vy) * minOf(1f, dt * 9) }
        if (has) { if (c.hit[0]) { val q = (50 - me.x) * 0.25f + c.x * 12; kick(me, 50 + q.coerceIn(-13f, 13f), 2f, 88f) } else if (c.hit[1]) { val l = hypot(c.x, c.y); val o = ms.filter { it.us && it !== me && !it.keep }.maxByOrNull { val d = hypot(it.x - me.x, it.y - me.y).coerceAtLeast(1f); (if (l > 0.3f) ((it.x - me.x) * c.x + (it.y - me.y) * c.y) / d else (me.y - it.y) / d) - d * 0.004f }!!; kick(me, o.x + o.vx * 0.4f, o.y + o.vy * 0.4f, maxOf(48f, hypot(o.x - me.x, o.y - me.y) * 1.5f + 24)); me = o } }
        else if (c.hit[2] && slide < -0.5f && me.out <= 0) { slide = 0.32f; val dx = bx - me.x; val dy = by - me.y; val d = hypot(dx, dy).coerceAtLeast(1f); me.vx = dx / d * 62; me.vy = dy / d * 62 }
        if (slide > 0) own?.let { o -> if (!o.us && hypot(o.x - me.x, o.y - me.y) < 6.5f) { own = null; o.out = 0.8f; bvx = me.vx * 0.5f; bvy = me.vy * 0.5f; free = 0.12f; burst(bx, by, 0xFF9AD07A.toInt(), 6, 20f); slide = 0f } }
        val chaser = ms.filter { !it.us && !it.keep }.minByOrNull { hypot(it.x - bx, it.y - by) }
        for (m in ms) {
            if (m.out > 0) { m.out -= dt; m.vx *= 1 - minOf(1f, dt * 6); m.vy *= 1 - minOf(1f, dt * 6) }
            else if (m.keep) { val gy = if (m.us) 108f else 8f; val near = hypot(m.x - bx, m.y - by) < 16 && own == null; if (near) run(m, bx, by, 24f, dt) else run(m, 50 + (bx - 50) * 0.36f, gy + (if (m.us) -1 else 1) * 1.5f, 20f + (if (m.us) 3f else level * 0.8f), dt); if (own === m) { m.think -= dt; if (m.think <= 0) { val o = ms.filter { it.us == m.us && !it.keep }.maxByOrNull { q -> ms.filter { it.us != m.us }.minOf { hypot(it.x - q.x, it.y - q.y) } }!!; kick(m, o.x, o.y, 70f) } } }
            else if (m !== me) {
                if (!m.us) { val foe = 17f + level * 1.1f
                    if (own === m) { m.think -= dt; val block = ms.filter { it.us && it.out <= 0 }.minOf { hypot(it.x - m.x, it.y - m.y) }; val d = 111 - m.y; run(m, 50 + sn(time + m.hx) * 18, 108f, foe, dt); if (d < 42 && m.think <= 0 && chance(dt * (1.2f + level * 0.25f))) kick(m, 50 + r(-12f, 12f) * (if (chance(0.4f + level * 0.06f)) 0.95f else 1.5f), 114f, 62f + level * 3) else if (block < 8 && m.think <= 0 && chance(dt * 3)) { val o = ms.filter { !it.us && it !== m && !it.keep }.maxByOrNull { q -> ms.filter { it.us }.minOf { hypot(it.x - q.x, it.y - q.y) } + q.y * 0.15f }!!; kick(m, o.x, o.y + 3, 58f) } }
                    else if (own?.us != false && m === chaser) { run(m, bx + bvx * 0.12f, by + bvy * 0.12f, foe + 2.5f, dt); own?.let { o -> if (o.us && !o.keep && hypot(o.x - m.x, o.y - m.y) < 4.4f && chance(dt * (1.4f + level * 0.4f))) { own = null; o.out = 0.45f; bvx = r(-14f, 14f); bvy = 22f; free = 0.12f } } }
                    else run(m, m.hx + (bx - 50) * 0.35f, if (own?.us == false) minOf(96f, by + 14 + (m.hy - 36) * 0.5f) else (m.hy + by) / 2 - 8, foe - 2, dt) }
                else { val att = own?.us == true; run(m, m.hx + (bx - 50) * 0.3f, if (att) maxOf(18f, by - 16 + (m.hy - 80) * 0.5f) else (m.hy + by) / 2 + 9, 22f, dt); own?.let { o -> if (!o.us && !o.keep && hypot(o.x - m.x, o.y - m.y) < 4f && chance(dt * 0.9f)) { own = null; o.out = 0.4f; bvy = -20f; bvx = r(-12f, 12f); free = 0.12f } } }
            }
            m.x = (m.x + m.vx * dt).coerceIn(3f, 97f); m.y = (m.y + m.vy * dt).coerceIn(6f, 110f); m.walk += hypot(m.vx, m.vy) * dt * 0.45f; if (abs(m.vx) > 2) m.dir = sign(m.vx).toInt()
        }
        for (i in ms.indices) for (j in i + 1 until ms.size) { val a = ms[i]; val b = ms[j]; val d = hypot(a.x - b.x, a.y - b.y); if (d < 4.6f && d > 0.01f) { val o = (4.6f - d) / 2; val nx = (a.x - b.x) / d; val ny = (a.y - b.y) / d; a.x += nx * o; a.y += ny * o; b.x -= nx * o; b.y -= ny * o } }
        val o = own
        if (o != null) { val v = hypot(o.vx, o.vy); if (v > 3) { bx += (o.x + o.vx / v * 3.4f - bx) * minOf(1f, dt * 14); by += (o.y + o.vy / v * 3.4f - by) * minOf(1f, dt * 14) } else { bx += (o.x - bx) * minOf(1f, dt * 4); by += (o.y - by) * minOf(1f, dt * 4) }; bvx = 0f; bvy = 0f }
        else { bx += bvx * dt; by += bvy * dt; val f = 1 - minOf(1f, dt * 1.1f); bvx *= f; bvy *= f; if (bx < 3 || bx > 97) { bvx = -bvx * 0.7f; bx = bx.coerceIn(3f, 97f) }; val mouth = abs(bx - 50) < 14.5f
            if ((by < 5 || by > 111) && !mouth) { bvy = -bvy * 0.7f; by = by.coerceIn(5f, 111f) }
            if (by < 2.5f && mouth) { gU++; add(50, 50f, 30f, YELLOW); goal("GOAL"); return }; if (by > 113.5f && mouth) { gT++; shake = 0.5f; goal("THEY SCORE"); return }
            for (m in ms) if (m.out <= 0 && hypot(m.x - bx, m.y - by) < (if (m.keep) 4.4f else 3.8f) && (free <= 0 || m !== lastTouch)) { val sv = hypot(bvx, bvy); if (m.keep && sv > 55 && chance(if (m.us) 0.25f else (0.62f - level * 0.05f).coerceAtLeast(0.22f)) ) { bvy = -bvy * 0.5f; bvx = r(-30f, 30f); free = 0.3f; lastTouch = m; continue }; if (!m.keep && sv > 66 && free > 0) continue; own = m; m.think = 0.7f; break } }
    }
    private fun goal(s: String) { msg = s; burst(50f, if (s == "GOAL") 8f else 108f, YELLOW, 30, 60f); bump = true; kickoff(s != "GOAL"); pause = 1.8f }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, 0xFF2A5E35.toInt()); for (i in 0..7) p.rect(2f, 4f + i * 13.5f, 96f, 13.6f, if (i % 2 == 0) 0xFF3F8A4C.toInt() else 0xFF387F45.toInt()); p.ring(50f, 58f, 12f, 0x99FFFFFF.toInt(), 0.5f); p.line(2f, 58f, 98f, 58f, 0x99FFFFFF.toInt(), 0.5f); for (l in floatArrayOf(2f, 98f)) p.line(l, 4f, l, 112f, 0x99FFFFFF.toInt(), 0.6f); for (y in floatArrayOf(4f, 112f)) p.line(2f, y, 98f, y, 0x99FFFFFF.toInt(), 0.6f); p.rect(32f, 4f, 36f, 0.5f, WHITE); for ((y, s) in listOf(4f to -1, 112f to 1)) { p.rect(35f, if (s < 0) y - 4 else y, 30f, 4f, 0x55FFFFFF); p.rect(35f, y - 0.5f, 30f, 1f, WHITE) }
        for (m in ms.sortedBy { it.y }) { p.rect(m.x - 2.4f, m.y - 0.7f, 4.8f, 1.5f, 0x44000000, 0.7f); if (m === me) p.ring(m.x, m.y, 3.4f, YELLOW, 0.6f); val l = if (m.us) (if (m.keep) Look(top = YELLOW, legs = INK) else Look(top = BLUE, legs = WHITE)) else if (m.keep) Look(top = GREEN, legs = INK) else Look(top = RED, legs = INK, skin = 0xFFB57B4F.toInt()); val down = m.out > 0 || (m === me && slide > 0); if (down) p.turn(-60f * m.dir, m.x, m.y) { Person.draw(p, m.x, m.y, 11f, m.dir, l, m.walk, false) } else Person.draw(p, m.x, m.y, 11f, m.dir, l, m.walk, hypot(m.vx, m.vy) > 3) }
        p.circle(bx, by - 0.6f, 1.6f, WHITE); p.circle(bx + 0.4f, by - 0.8f, 0.6f, INK)
        p.rect(30f, -6f, 40f, 8f, 0xDD15181F.toInt(), 2f); p.text("$gU : $gT", 50f, -2f, 5.6f, WHITE); p.text("${clock.toInt()} s", 66f, -2f, 3.6f, YELLOW); if (pause > 0) { p.text(msg, 50f, 46f, 11f, WHITE); p.text("Round $level: ${TEAMS[(level - 1).coerceIn(0, 7)]}", 50f, 58f, 5f, WHITE) }; c.draw(p)
    }
}

/** One on one on the sand: three touches, over the net. */
class BeachVolley : PadGame(0xFF7CC6F5.toInt(), "Move under the ball and JUMP. SMASH in the air. Up to three touches a side, first to seven", "JUMP", "SMASH") {
    private class M(var x: Float) { var y = 0f; var vx = 0f; var vy = 0f; var smash = 0f; var walk = 0f }
    private var a = M(25f)
    private var b = M(75f)
    private var bx = 25f
    private var by = 40f
    private var vx = 0f
    private var vy = 0f
    private var sa = 0
    private var sb = 0
    private var touch = 0
    private var side = 0
    private var level = 1
    private var pause = 1.2f
    private var serve = 0
    private var cool = 0f
    private var msg = ""
    private var aim = 75f
    private val G = 102f
    private val NAMES = arrayOf("Sunny", "Rocky", "Tara", "Max", "Neha", "Bolt", "Storm", "Ace")
    init { lives = 2; start() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 8) }
    private fun start() { a = M(25f); b = M(75f); bx = if (serve == 0) 25f else 75f; by = 45f; vx = 0f; vy = 0f; touch = 0; side = serve; pause = 1f; cool = 0f }
    private fun point(us: Boolean) { if (us) { sa++; add(20, 25f, 40f, YELLOW) } else sb++; serve = if (us) 0 else 1; burst(bx, G, 0xFFF2D9A0.toInt(), 16, 35f); bump = true; msg = if (us) "YOUR POINT" else "THEIR POINT"
        if (sa >= 7 || sb >= 7) { if (sa > sb) { add(200, 50f, 50f, YELLOW); level++; reached = minOf(8, level); if (level > 8) { over = true; verdict = "Beach champion"; return }; msg = "MATCH WON" } else { hurt(); msg = "MATCH LOST"; if (over) { verdict = "Lost to ${NAMES[level - 1]}"; return } }; sa = 0; sb = 0 }; start(); pause = 1.6f }
    /** Where the ball comes down to the height of hands. */
    private fun landing(): Float { var x = bx; var y = by; var u = vx; var v = vy; var n = 0; while (n++ < 300 && y < 84 || v < 0 && n < 300) { v += 70 * 0.02f; x += u * 0.02f; y += v * 0.02f; if (x < 3 || x > 97) u = -u; if (abs(x - 50) < 2 && y > 66) u = -u }; return x }
    private fun hit(m: M, us: Boolean, nx: Float, ny: Float) {
        val s = if (us) 0 else 1; if (side != s) { side = s; touch = 0 }; touch++; if (touch > 3) { point(!us); return }; cool = 0.22f; bump = us; burst(bx, by, WHITE, 5, 20f); val dir = if (us) 1f else -1f
        if (m.smash > 0 && m.y < -8 && by < 74) { vx = dir * (58 + (if (us) 0 else level * 2)); vy = 24f; shake = 0.5f; say("SMASH", bx, by - 8, YELLOW) }
        else { val want = if (us) (if (touch >= 3) 76f + c.x * 12 else if (abs(nx) < 0.45f) m.x + 9 + c.x * 12 else m.x + nx * 40) else if (touch >= 2) aim else minOf(64f, m.x); val t = 1.55f + (if (touch < 3) 0.12f else 0f); vx = (want - bx) / t; vy = -(0.5f * 70 * t * t - (84 - by)) / t }
    }
    private fun bodyOf(m: M, us: Boolean, dt: Float) { m.smash -= dt; m.vy += 190 * dt; m.y += m.vy * dt; if (m.y > 0) { m.y = 0f; m.vy = 0f }; m.x = (m.x + m.vx * dt).coerceIn(if (us) 5f else 55f, if (us) 45f else 95f); if (abs(m.vx) > 3) m.walk += dt * 12
        if (cool <= 0) { val hy = G + m.y - 15; val dx = bx - m.x; val dy = by - hy; val d = hypot(dx, dy); if (d < 9) hit(m, us, dx / 9, dy / 9) } }
    override fun step(dt: Float) {
        c.step(); cool -= dt
        if (pause > 0) { pause -= dt; if (pause <= 0) { vy = -18f; vx = 0f }; return }
        a.vx = c.x * 36; if (c.hit[0] && a.y >= 0) a.vy = -84f; if (c.hit[1]) { if (a.y >= 0) a.vy = -84f; a.smash = 0.45f }
        // the other side runs to where the ball will come down
        val l = landing(); val sp = 13f + level * 2.6f; if (l > 50) { val t = l + (if (touch >= 2 || side == 0) 1.2f else 0.4f) + sn(time * 1.3f) * maxOf(0f, 9f - level); b.vx = ((t - b.x) * 6).coerceIn(-sp, sp); if (side == 1 && touch == 2 && bx < 74 && by < 70 && vy > -8 && abs(bx - b.x) < 8 && b.y >= 0 && chance(dt * (2 + level))) { b.vy = -84f; b.smash = 0.6f } } else b.vx = ((74f - b.x) * 3).coerceIn(-sp, sp)
        aim = if (a.x > 25) r(8f, 18f) else r(28f, 42f)
        vy += 70 * dt; bx += vx * dt; by += vy * dt; if (bx < 3) { bx = 3f; vx = abs(vx) }; if (bx > 97) { bx = 97f; vx = -abs(vx) }
        if (by > 62 && abs(bx - 50) < 3.6f) { if (by < 66 && vy > 0) { vy = -abs(vy) * 0.5f; by = 62f; vx += if (bx < 50) -6 else 6 } else { vx = (if (bx < 50) -1 else 1) * abs(vx) * 0.5f; bx = if (bx < 50) 46.2f else 53.8f } }
        bodyOf(a, true, dt); if (pause > 0) return; bodyOf(b, false, dt); if (pause > 0) return
        if (by > G - 2.6f) point(bx > 50)
    }
    override fun paint(p: Pen) {
        val sk = intArrayOf(0xFF7CC6F5.toInt(), 0xFFF5B06A.toInt(), 0xFF8AD3D6.toInt(), 0xFFB48AD6.toInt())[(level - 1) % 4]; sky = sk; p.rect(-60f, -80f, 220f, 200f, sk); p.circle(78f, 22f, 8f, 0xFFFFF0B8.toInt()); Scene.clouds(p, 0f, time, 0x88FFFFFF.toInt()); p.rect(-60f, 70f, 220f, 20f, 0xFF2C86B8.toInt()); for (i in 0..7) p.line(i * 15f + sn(time + i) * 3, 74f + i % 3 * 4, i * 15f + 7 + sn(time + i) * 3, 74f + i % 3 * 4, 0x88FFFFFF.toInt(), 0.6f); p.rect(-60f, 86f, 220f, 40f, 0xFFEBCF92.toInt()); p.rect(-60f, G, 220f, 20f, 0xFFDDBD7A.toInt()); Scene.palms(p, 0f, 0f, 90f, 96f, 0xFF7A5434.toInt(), 0xFF3F8A4C.toInt())
        p.line(50f, G, 50f, 64f, WHITE, 1.4f); for (i in 0..6) { p.line(48.6f, 65f + i * 3.4f, 51.4f, 65f + i * 3.4f, 0xAAFFFFFF.toInt(), 0.4f) }; p.rect(48.6f, 63.4f, 2.8f, 1.4f, RED)
        for ((m, us) in listOf(a to true, b to false)) { p.rect(m.x - 5, G - 0.6f, 10f, 1.8f, 0x44000000, 0.9f); val up = m.y < -4; Person.draw(p, m.x, G + m.y, 21f, if (us) 1 else -1, if (us) Look(top = RED, legs = 0xFF23305A.toInt(), band = YELLOW) else Look(top = BRIGHT[(level + 2) % 6], legs = INK, skin = 0xFFB57B4F.toInt()), m.walk, abs(m.vx) > 3 && !up, up, ax = if (m.smash > 0 && up) 0.24f else 0.2f, ay = if (up) -0.3f else -0.08f, bx = 0.16f, by = if (up) -0.28f else -0.05f) }
        p.circle(bx, G, 2.4f, 0x33000000); p.turn(time * 120, bx, by) { p.circle(bx, by, 3.4f, 0xFFFFE27A.toInt()); p.arc(bx, by, 2.2f, 0f, 120f, BLUE, 1f); p.arc(bx, by, 2.2f, 180f, 120f, RED, 1f) }
        if (by < -4) p.poly(WHITE, bx, 1f, bx - 2, 5f, bx + 2, 5f)
        p.text("$sa", 38f, 12f, 12f, INK); p.text("$sb", 62f, 12f, 12f, INK); p.text("You", 24f, 12f, 4.6f, INK); p.text(NAMES[(level - 1).coerceIn(0, 7)], 78f, 12f, 4.6f, INK); if (side == 0 && touch > 0) p.text("Touch $touch of 3", 25f, 20f, 3.8f, INK); if (pause > 0) p.text(msg.ifEmpty { "Round $level" }, 50f, 42f, 9f, WHITE); c.draw(p)
    }
}

/** Draw a path for every aircraft to the runway of its colour. */
class AirTraffic : Game(0xFF5FA27A.toInt(), "Drag from each aircraft to its runway or pad. Match the colours and never let two touch") {
    private class A(var x: Float, var y: Float, val k: Int) { var a = 0f; val path = ArrayList<Float>(); var landing = 0f; var inside = false; var near = false }
    private val planes = ArrayList<A>()
    private var grab: A? = null
    private var spawn = 1f
    private var landed = 0
    private val COL = intArrayOf(RED, 0xFF2E6BFF.toInt(), 0xFFFFC93C.toInt())
    private val SP = floatArrayOf(7.5f, 5.5f, 4.2f)
    private val END = arrayOf(floatArrayOf(22f, 88f, -0.6f), floatArrayOf(66f, 44f, 0.35f), floatArrayOf(74f, 108f, 0f))
    private val land = List(16) { Ob(r(0f, 100f), r(0f, 150f), r = r(6f, 15f), k = ri(3)) }
    init { lives = 3 }
    override fun down(x: Float, y: Float) { grab = planes.filter { it.landing <= 0 && hypot(it.x - x, it.y - y) < 10 }.minByOrNull { hypot(it.x - x, it.y - y) }; grab?.path?.clear() }
    override fun move(x: Float, y: Float) { val g = grab ?: return; val n = g.path.size; val lx = if (n > 1) g.path[n - 2] else g.x; val ly = if (n > 1) g.path[n - 1] else g.y; if (hypot(x - lx, y - ly) > 2.5f) { g.path.add(x); g.path.add(y) }; val e = END[g.k]; if (hypot(x - e[0], y - e[1]) < 5) { g.path.add(e[0]); g.path.add(e[1]); grab = null; bump = true } }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { grab = null }
    override fun step(dt: Float) {
        val q = 1f + landed * 0.012f; spawn -= dt; if (spawn <= 0) { spawn = maxOf(1.5f, 5.4f - landed * 0.09f) * r(0.8f, 1.2f); val e = ri(4); val o = A(if (e == 0) -5f else if (e == 1) 105f else r(10f, 90f), if (e == 2) -5f else if (e == 3) 155f else r(20f, 130f), if (landed < 4) ri(2) else ri(3)); o.a = atan2(75 + r(-30f, 30f) - o.y, 50 + r(-25f, 25f) - o.x); if (planes.none { hypot(it.x - o.x, it.y - o.y) < 16 }) planes.add(o) }
        for (o in planes) { o.near = false; if (o.landing > 0) { o.landing -= dt; o.x += cs(o.a) * 4 * dt; o.y += sn(o.a) * 4 * dt; continue }
            val sp = SP[o.k] * q; if (o.path.size > 1) { val dx = o.path[0] - o.x; val dy = o.path[1] - o.y; val d = hypot(dx, dy); var t = atan2(dy, dx) - o.a; while (t > pi) t -= 2 * pi; while (t < -pi) t += 2 * pi; o.a += t * minOf(1f, dt * 9); if (d < maxOf(0.6f, sp * dt)) { o.path.removeAt(0); o.path.removeAt(0); val e = END[o.k]; if (hypot(o.x - e[0], o.y - e[1]) < 4f && o.path.isEmpty()) { o.landing = 1.1f; if (o.k != 2) o.a = e[2]; landed++; add(10, o.x, o.y - 6, YELLOW) } } else { o.x += dx / d * sp * dt; o.y += dy / d * sp * dt } }
            else { o.x += cs(o.a) * sp * dt; o.y += sn(o.a) * sp * dt; if (o.x in 6f..94f && o.y in 8f..142f) o.inside = true; if (o.inside) { if (o.x < 5 && cs(o.a) < 0 || o.x > 95 && cs(o.a) > 0) o.a = pi - o.a; if (o.y < 7 && sn(o.a) < 0 || o.y > 143 && sn(o.a) > 0) o.a = -o.a } } }
        for (i in planes.indices) for (j in i + 1 until planes.size) { val a = planes[i]; val b = planes[j]; if (a.landing > 0 || b.landing > 0) continue; val d = hypot(a.x - b.x, a.y - b.y); if (d < 14) { a.near = true; b.near = true }; if (d < 5) { burst((a.x + b.x) / 2, (a.y + b.y) / 2, ORANGE, 30, 60f); a.landing = -9f; b.landing = -9f; hurt() } }
        planes.removeAll { it.landing < -5 || (it.landing <= 0 && it.landing != 0f) }
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, 0xFF4E8F6A.toInt()); for (o in land) p.circle(o.x, o.y, o.r, intArrayOf(0xFF579A72.toInt(), 0xFF468360.toInt(), 0xFF5FA27A.toInt())[o.k]); p.poly(0xFF2F7FB0.toInt(), 0f, 120f, 40f, 132f, 100f, 128f, 100f, 150f, 0f, 150f)
        for (k in 0..2) { val e = END[k]; if (k == 2) { p.circle(e[0], e[1], 7f, 0xFF59636E.toInt()); p.ring(e[0], e[1], 5.6f, COL[2], 1f); p.text("H", e[0], e[1], 6f, WHITE) } else p.turn(e[2] * 180 / pi, e[0], e[1]) { p.rect(e[0] - 5, e[1] - 3.4f, 30f, 6.8f, 0xFF59636E.toInt(), 1f); p.rect(e[0] - 5, e[1] - 3.4f, 5f, 6.8f, COL[k]); for (i in 0..3) p.rect(e[0] + 3 + i * 5.4f, e[1] - 0.4f, 3f, 0.8f, WHITE) } }
        for (o in planes) { var x = o.x; var y = o.y; var i = 0; while (i + 1 < o.path.size) { p.line(x, y, o.path[i], o.path[i + 1], (COL[o.k] and 0xFFFFFF) or 0x99000000.toInt(), 0.9f); x = o.path[i]; y = o.path[i + 1]; i += 2 } }
        for (o in planes) { val s = if (o.landing > 0) 0.6f + o.landing * 0.36f else 1f; if (o.near) p.ring(o.x, o.y, 7f + sn(time * 14), RED, 0.9f); p.turn(o.a * 180 / pi, o.x, o.y) { val x = o.x; val y = o.y; if (o.k == 2) { p.rect(x - 3 * s, y - 1.8f * s, 6 * s, 3.6f * s, COL[2], 1.8f * s); p.line(x - 3 * s, y, x - 7 * s, y, COL[2], 1f); p.turn(time * 900, x, y) { p.line(x - 5 * s, y, x + 5 * s, y, INK, 0.7f) } } else { val w2 = if (o.k == 0) 1f else 0.85f; p.poly(COL[o.k], x + 1.5f * s, y, x - 2.4f * s, y - 5.6f * s * w2, x - 3.6f * s, y - 5.6f * s * w2, x - 1.4f * s, y, x - 3.6f * s, y + 5.6f * s * w2, x - 2.4f * s, y + 5.6f * s * w2); p.rect(x - 5 * s, y - 0.9f * s, 10.4f * s, 1.8f * s, WHITE, 0.9f * s); p.poly(COL[o.k], x - 4 * s, y, x - 5.6f * s, y - 2.2f * s, x - 5.6f * s, y + 2.2f * s) } } }
        p.text("Landed $landed", 50f, 8f, 5f, WHITE)
    }
}

/** Raid, touch, get home; then hold the line when they raid you. */
class Kabaddi : PadGame(0xFFC98A4E.toInt(), "Raid: touch defenders and run back before your breath ends. Defend: corner the raider and TACKLE", "GRAB", "DASH") {
    private class M(var x: Float, var y: Float, val us: Boolean) { var vx = 0f; var vy = 0f; var out = false; var walk = 0f; var dir = 1; var hit = false; var hold = 0f; var hx = x; var hy = y }
    private val us = ArrayList<M>()
    private val foe = ArrayList<M>()
    private var raider: M
    private var mine = true
    private var breath = 1f
    private var dash = 0f
    private var cool = 0f
    private var sU = 0
    private var sT = 0
    private var pause = 1.6f
    private var msg = "YOUR RAID"
    private var level = 1
    private var me: M
    private var grip = 0f
    private var aiT = 0f
    private var ax = 0f
    private var ay = 0f
    private var retreat = false
    private val MID = 58f
    private val NAMES = arrayOf("Village", "Tigers", "Steelers", "Bulls", "Panthers", "Titans", "Warriors", "Champions")
    init { lives = 2; for (i in 0..4) { us.add(M(18f + i * 16, 86f + (if (i % 2 == 0) 6 else 0), true)); foe.add(M(18f + i * 16, 30f - (if (i % 2 == 0) 6 else 0), false)) }; raider = us[2]; me = us[2]; begin() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 8) }
    private fun begin() { if (us.all { it.out }) { sT += 2; for (m in us) m.out = false }; if (foe.all { it.out }) { sU += 2; for (m in foe) m.out = false }; for (m in us + foe) { m.x = m.hx; m.y = m.hy; m.vx = 0f; m.vy = 0f; m.hit = false; m.hold = 0f }; breath = 1f; grip = 0f; retreat = false; aiT = 0f; dash = 0f; if (mine) { me = us.filter { !it.out }.let { it[it.size / 2] }; raider = me; me.x = 50f; me.y = MID + 4; msg = "YOUR RAID" } else { raider = foe.filter { !it.out }.let { it[ri(it.size)] }; raider.x = 50f; raider.y = MID - 4; me = us.filter { !it.out }.let { it[it.size / 2] }; msg = "THEY RAID" }; pause = 1.3f }
    private fun end(points: Int, caught: Boolean) {
        val (r1, d) = if (mine) us to foe else foe to us
        if (caught) { raider.out = true; d.firstOrNull { it.out }?.out = false; if (mine) sT++ else { sU++; add(30, 50f, 50f, YELLOW) }; msg = if (mine) "CAUGHT" else "RAIDER CAUGHT" }
        else { if (points > 0) { for (m in d) if (m.hit) m.out = true; repeat(points) { r1.firstOrNull { it.out }?.out = false }; if (mine) { sU += points; add(points * 20, 50f, 50f, YELLOW) } else sT += points; msg = "$points POINT" + (if (points > 1) "S" else "") } else msg = "EMPTY RAID" }
        bump = true; mine = !mine; val m0 = msg
        if (sU >= 15 || sT >= 15) { if (sU > sT) { add(200, 50f, 50f, YELLOW); level++; reached = minOf(8, level); if (level > 8) { over = true; verdict = "League champions"; return }; for (m in us + foe) m.out = false; sU = 0; sT = 0; begin(); msg = "MATCH WON"; pause = 2.4f; return } else { hurt(); if (over) { verdict = "Lost to ${NAMES[level - 1]}"; return }; for (m in us + foe) m.out = false; sU = 0; sT = 0; begin(); msg = "MATCH LOST"; pause = 2.4f; return } }
        begin(); msg = "$m0   " + (if (mine) "YOUR RAID" else "THEY RAID"); pause = 1.7f
    }
    private fun run(m: M, tx: Float, ty: Float, sp: Float, dt: Float) { val dx = tx - m.x; val dy = ty - m.y; val d = hypot(dx, dy); val k = minOf(1f, dt * 8); if (d > 0.8f) { m.vx += (dx / d * sp - m.vx) * k; m.vy += (dy / d * sp - m.vy) * k } else { m.vx *= 1 - k; m.vy *= 1 - k } }
    override fun step(dt: Float) {
        c.step(); if (pause > 0) { pause -= dt; return }
        cool -= dt; dash -= dt; breath -= dt / (if (mine) 14f else 13f); val defs = (if (mine) foe else us).filter { !it.out }
        if (c.hit[1] && cool <= 0) { dash = 0.22f; cool = 1.1f }
        val sp = (if (dash > 0) 60f else 25f) * (if (mine && grip > 0) 0.18f else 1f); me.vx += (c.x * sp - me.vx) * minOf(1f, dt * 12); me.vy += (c.y * sp - me.vy) * minOf(1f, dt * 12)
        val touched = defs.count { it.hit }
        if (mine) {
            for (m in defs) {
                val d = hypot(m.x - raider.x, m.y - raider.y); val bold = 4f + level * 1.3f; val deep = (MID - raider.y).coerceAtLeast(0f)
                if (m.hit || (touched > 0 && raider.y < MID - 5) || deep > 30) run(m, raider.x, raider.y + 3, 15f + level * 0.9f, dt) else if (d < 13 - level * 0.4f) run(m, m.x + (m.x - raider.x), m.y + (m.y - raider.y) * 1.4f, 14f + level, dt) else run(m, m.hx + (raider.x - 50) * 0.25f, minOf(m.hy + bold, MID - 12f), 11f, dt)
                if (raider.y < MID - 1 && d < 4.8f && !m.hit && grip <= 0.02f) { m.hit = true; burst(m.x, m.y - 6, YELLOW, 6, 20f); say("TOUCH", m.x, m.y - 14, YELLOW) }
                if (d < 4.4f && raider.y < MID - 2) { m.hold += dt; if (m.hold > 0.35f && dash <= 0 && chance(dt * (1.4f + level * 0.3f))) grip = minOf(1f, grip + 0.25f) } else m.hold = 0f
            }
            if (defs.none { hypot(it.x - raider.x, it.y - raider.y) < 5.4f }) grip = maxOf(0f, grip - dt * 1.5f)
            if (c.hit[0] && grip > 0) { grip -= 0.16f; shake = 0.2f }
            if (grip >= 1f || breath <= 0) { if (breath <= 0) say("OUT OF BREATH", 50f, 40f, RED); end(0, true); return }
            if (raider.y > MID + 2 && (breath < 0.93f)) { end(defs.count { it.hit }, false); return }
        } else {
            aiT -= dt; if (touched > 0 && aiT <= 0.2f || breath < 0.3f) retreat = true
            if (aiT <= 0) { aiT = r(0.5f, 1.1f); val t = defs.minByOrNull { hypot(it.x - raider.x, it.y - raider.y) }; ax = if (retreat) raider.x else t?.x ?: 50f; ay = if (retreat) MID - 8 else if (chance(0.6f)) (t?.y ?: 80f) else MID + 12 }
            val press = defs.count { hypot(it.x - raider.x, it.y - raider.y) < 8 }; if (press > 2) retreat = true
            run(raider, ax, if (retreat) MID - 8 else ay, (17f + level * 1.2f) * (if (grip > 0) 0.25f else 1f), dt)
            for (m in defs) { val d = hypot(m.x - raider.x, m.y - raider.y); if (m !== me) { if (m.hit || touched > 0 || raider.y > MID + 24) run(m, raider.x + (m.hx - 50) * 0.1f, raider.y - 3, 15f, dt) else if (d < 11) run(m, m.x + (m.x - raider.x), m.y + (m.y - raider.y), 13f, dt) else run(m, m.hx + (raider.x - 50) * 0.2f, m.hy, 11f, dt) }
                if (raider.y > MID + 1 && d < 4.6f && !m.hit && grip <= 0.02f) { m.hit = true; burst(m.x, m.y - 6, RED, 6, 20f) }
                if (m !== me && d < 4.4f && chance(dt * 0.9f)) grip += 0.12f }
            if (c.hit[0] && hypot(me.x - raider.x, me.y - raider.y) < 8.5f && raider.y > MID) { grip += 0.2f; shake = 0.25f; me.vx = (raider.x - me.x) * 4; me.vy = (raider.y - me.y) * 4; say("HOLD", raider.x, raider.y - 14, YELLOW) }
            if (grip > 0) grip = maxOf(0f, grip - dt * (0.22f + level * 0.04f)); if (grip >= 1f || breath <= 0) { end(0, true); return }
            if (raider.y < MID - 3 && breath < 0.93f) { end(defs.count { it.hit }, false); return }
        }
        for (m in us + foe) { if (m.out) continue; m.x = (m.x + m.vx * dt).coerceIn(5f, 95f); val lo = if (m === raider || !m.us) 8f else MID + 2; val hi = if (m === raider || m.us) 108f else MID - 2; m.y = (m.y + m.vy * dt).coerceIn(lo, hi); m.walk += hypot(m.vx, m.vy) * dt * 0.5f; if (abs(m.vx) > 2) m.dir = sign(m.vx).toInt() }
        for (i in defs.indices) for (j in i + 1 until defs.size) { val a = defs[i]; val b = defs[j]; val d = hypot(a.x - b.x, a.y - b.y); if (d < 5 && d > 0.01f) { val o = (5 - d) / 2; a.x += (a.x - b.x) / d * o; b.x -= (a.x - b.x) / d * o } }
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, 0xFF8A5A33.toInt()); p.rect(2f, 5f, 96f, 53f, 0xFFD99A5A.toInt()); p.rect(2f, 58f, 96f, 53f, 0xFFCF8F4F.toInt()); p.rect(2f, MID - 0.5f, 96f, 1f, WHITE); for (y in floatArrayOf(MID - 26, MID + 26)) p.rect(2f, y, 96f, 0.5f, 0x99FFFFFF.toInt()); p.rect(2f, 5f, 0.8f, 106f, WHITE); p.rect(97.2f, 5f, 0.8f, 106f, WHITE); p.rect(2f, 5f, 96f, 0.8f, WHITE); p.rect(2f, 110.4f, 96f, 0.8f, WHITE)
        for (m in (us + foe).filter { !it.out }.sortedBy { it.y }) { p.rect(m.x - 3.4f, m.y - 0.8f, 6.8f, 1.8f, 0x44000000, 0.9f); if (m === me) p.ring(m.x, m.y, 4.4f, YELLOW, 0.7f); if (m === raider) p.ring(m.x, m.y, 5.4f, WHITE, 0.5f); Person.draw(p, m.x, m.y, 14f, m.dir, if (m.us) Look(top = BLUE, legs = 0xFF23305A.toInt()) else Look(top = RED, legs = 0xFF5A1D1A.toInt(), skin = 0xFFB57B4F.toInt()), m.walk, hypot(m.vx, m.vy) > 2, crouch = if (hypot(m.vx, m.vy) < 2) 0.35f else 0f, ax = 0.28f, ay = 0.06f); if (m.hit) p.circle(m.x, m.y - 17, 1.5f, YELLOW) }
        p.rect(20f, -8f, 60f, 10f, 0xDD15181F.toInt(), 2f); p.text("You $sU", 24f, -3f, 4.6f, WHITE, -1); p.text("${NAMES[(level - 1).coerceIn(0, 7)]} $sT", 76f, -3f, 4.6f, WHITE, 1); Scene.bar(p, 35f, 112f, 30f, breath, if (breath < 0.3f) RED else SKY); if (grip > 0.02f) { Scene.bar(p, raider.x - 8, raider.y - 22, 16f, grip, if (mine) RED else GREEN); if (mine) p.text("Tap GRAB to break free", 50f, 20f, 5f, WHITE) }
        if (pause > 0) p.text(msg, 50f, 50f, if (msg.length > 14) 6.4f else 10f, WHITE); c.draw(p)
    }
}
