package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class PaperPlane : Game(SKY, "Tap to fly up. Miss the towers.") {
    init { ground = GREEN }
    private var y = 70f; private var v = 0f; private val gates = ArrayList<Ob>(); private var spawn = 0.8f
    override fun down(x: Float, y: Float) { v = -52f }
    override fun step(dt: Float) {
        v += 150 * dt; y += v * dt
        val s = 30f + min(score, 40) * 0.5f
        spawn -= dt; if (spawn <= 0) { spawn = 52f / s; gates.add(Ob(112f, r(45f, 100f), -s, r = (24f - score * 0.2f).coerceAtLeast(16f), c = BRIGHT[ri(6)])) }
        for (g in gates) { g.vx = -s; g.go(dt); if (g.k == 0 && g.x < 28) { g.k = 1; add(1, 30f, y - 10) }; if (abs(g.x - 30) < 11 && (y < g.y - g.r + 3 || y > g.y + g.r - 3)) crash() }
        gates.removeAll { it.x < -12 }
        if (y > 140 || y < 0) crash()
    }
    private fun crash() { if (!over) { over = true; shake = 1f; bump = true; burst(30f, y, WHITE, 20) } }
    override fun paint(p: Pen) {
        p.circle(80f, 25f, 9f, YELLOW); for (i in 0..3) { val x = ((i * 47 - time * 6) % 140 + 140) % 140 - 20; p.circle(x, 24f + i * 22, 5f, 0xCCFFFFFF.toInt()); p.circle(x + 7, 22f + i * 22, 7f, 0xCCFFFFFF.toInt()); p.circle(x + 15, 25f + i * 22, 5f, 0xCCFFFFFF.toInt()) }
        for (g in gates) { p.rect(g.x - 8, -5f, 16f, g.y - g.r + 5, g.c, 2f); p.rect(g.x - 10, g.y - g.r - 6, 20f, 6f, g.c, 2f); p.rect(g.x - 8, g.y + g.r, 16f, 160f, g.c, 2f); p.rect(g.x - 10, g.y + g.r, 20f, 6f, g.c, 2f); p.rect(g.x - 5, -5f, 3f, g.y - g.r, 0x33FFFFFF); p.rect(g.x - 5, g.y + g.r + 7, 3f, 150f, 0x33FFFFFF) }
        p.rect(0f, 142f, 100f, 8f, GREEN)
        p.turn((v * 0.5f).coerceIn(-28f, 55f), 30f, y) { p.poly(WHITE, 38f, y, 22f, y - 6, 25f, y); p.poly(0xFFDDE5F2.toInt(), 38f, y, 25f, y, 22f, y + 5); p.poly(0xFFB9C6DD.toInt(), 25f, y, 29f, y + 0.5f, 23f, y + 6) }
    }
}

class BrickBreaker : Game(0xFF1B1F3A.toInt(), "Drag the paddle.") {
    private var x = 50f; private val balls = ArrayList<Ob>(); private val bricks = ArrayList<Ob>(); private val gifts = ArrayList<Ob>(); private var level = 0; private var wide = 0f
    init { lives = 3; next() }
    private fun next() { level++; bricks.clear(); for (r in 0 until min(4 + level, 8)) for (c in 0..7) if ((r * 3 + c * level) % 7 != 0) bricks.add(Ob(9.4f + c * 11.6f, 16f + r * 6.4f, hp = if (r == 0 && level > 1) 2 else 1, c = BRIGHT[r % 6])); serve() }
    private fun serve() { balls.clear(); balls.add(Ob(x, 124f, r(-25f, 25f), -(62f + level * 5), 2f)) }
    override fun step(dt: Float) {
        wide -= dt; val half = if (wide > 0) 16f else 11f
        if (held) x += (px.coerceIn(half, 100 - half) - x) * min(1f, dt * 20)
        for (b in balls) repeat(3) {
            b.go(dt / 3)
            if (b.x < b.r) b.vx = abs(b.vx); if (b.x > 100 - b.r) b.vx = -abs(b.vx); if (b.y < b.r + 2) b.vy = abs(b.vy)
            if (b.vy > 0 && b.y in 129f..134f && abs(b.x - x) < half + 1.5f) { val s = hypot(b.vx, b.vy).coerceAtMost(125f) * 1.012f; val a = (b.x - x) / half * 1.05f; b.vx = sn(a) * s; b.vy = -abs(cs(a) * s) }
            for (k in bricks) if (k.hp > 0 && abs(b.x - k.x) < 5.4f + b.r && abs(b.y - k.y) < 2.7f + b.r) {
                if (abs(b.x - k.x) / 5.4f > abs(b.y - k.y) / 2.7f) b.vx = abs(b.vx) * (if (b.x > k.x) 1 else -1) else b.vy = abs(b.vy) * (if (b.y > k.y) 1 else -1)
                if (--k.hp == 0) { add(1, k.x, k.y); burst(k.x, k.y, k.c, 6); if (chance(0.12f)) gifts.add(Ob(k.x, k.y, 0f, 34f, 3f, ri(2))) }; break
            }
        }
        for (g in gifts) { g.go(dt); if (abs(g.y - 131) < 4 && abs(g.x - x) < half + 3) { g.hp = 0; if (g.k == 0) { wide = 10f; say("Wide", x, 120f, YELLOW) } else { say("Multi", x, 120f, YELLOW); balls.firstOrNull()?.let { b -> balls.add(Ob(b.x, b.y, -b.vx - 8, b.vy, 2f)); balls.add(Ob(b.x, b.y, b.vy * 0.5f, -abs(b.vx) - 35, 2f)) } } } }
        balls.removeAll { it.y > 154 }; bricks.removeAll { it.hp <= 0 }; gifts.removeAll { it.hp <= 0 || it.y > 152 }
        if (bricks.isEmpty()) { add(10, 50f, 60f, YELLOW); next() } else if (balls.isEmpty()) { hurt(); if (!over) serve() }
    }
    override fun paint(p: Pen) {
        for (k in bricks) { p.rect(k.x - 5.3f, k.y - 2.7f, 10.6f, 5.4f, k.c, 1.2f); if (k.hp > 1) p.rect(k.x - 3.5f, k.y - 0.6f, 7f, 1.2f, WHITE, 0.6f) }
        for (g in gifts) { p.circle(g.x, g.y, 3f, if (g.k == 0) GREEN else PINK); p.text(if (g.k == 0) "W" else "3", g.x, g.y, 3.8f, WHITE) }
        val half = if (wide > 0) 16f else 11f; p.rect(x - half, 130f, half * 2, 4.4f, WHITE, 2.2f); p.rect(x - half, 130f, 5f, 4.4f, RED, 2.2f); p.rect(x + half - 5, 130f, 5f, 4.4f, RED, 2.2f)
        for (b in balls) p.circle(b.x, b.y, b.r, YELLOW)
    }
}

class Snake : Game(0xFFDFF3D8.toInt(), "Swipe to turn.") {
    private val g = Grid(13, 18, 4.5f, 9f, 7f); private val body = ArrayDeque<Int>(); private var dx = 1; private var dy = 0; private val turns = ArrayDeque<Pair<Int, Int>>(); private var food = 0; private var t = 0f
    init { for (i in 0..3) body.addFirst(9 * 13 + 3 + i); place() }
    private fun place() { val free = (0 until 13 * 18).filter { it !in body }; food = if (free.isEmpty()) -1 else free[ri(free.size)] }
    override fun swipe(sx: Int, sy: Int) { val l = turns.lastOrNull() ?: (dx to dy); if (sx != -l.first || sy != -l.second) if (turns.size < 2) turns.addLast(sx to sy) }
    /** Keep turning without lifting the finger. */
    override fun move(x: Float, y: Float) { val ex = x - mx; val ey = y - my; if (hypot(ex, ey) > 11) { mx = x; my = y; val s = if (abs(ex) > abs(ey)) (if (ex > 0) 1 else -1) to 0 else 0 to (if (ey > 0) 1 else -1); if (turns.lastOrNull() != s && (turns.isNotEmpty() || s != dx to dy)) swipe(s.first, s.second) } }
    private var mx = 0f; private var my = 0f
    override fun down(x: Float, y: Float) { mx = x; my = y }
    override fun step(dt: Float) {
        t -= dt; if (t > 0) return
        t = (0.19f - score * 0.0025f).coerceAtLeast(0.085f)
        turns.removeFirstOrNull()?.let { if (it.first != -dx || it.second != -dy) { dx = it.first; dy = it.second } }
        val h = body.first(); val c = h % 13 + dx; val r = h / 13 + dy; val n = r * 13 + c
        if (c !in 0..12 || r !in 0..17 || (n in body && n != body.last())) { over = true; shake = 1f; bump = true; return }
        body.addFirst(n)
        if (n == food) { add(1, g.cx(c), g.cy(r), INK); burst(g.cx(c), g.cy(r), RED, 8); bump = true; place() } else body.removeLast()
    }
    override fun paint(p: Pen) {
        p.rect(2.5f, 7f, 95f, 130f, 0xFFCBE8C2.toInt(), 4f); for (i in 0 until 234) if ((i % 13 + i / 13) % 2 == 0) p.rect(g.cx(i % 13) - 3.5f, g.cy(i / 13) - 3.5f, 7f, 7f, 0xFFC1E1B6.toInt())
        if (food >= 0) { val x = g.cx(food % 13); val y = g.cy(food / 13); p.circle(x, y + 0.3f, 3.1f, RED); p.line(x, y - 2.5f, x + 1, y - 4.2f, BROWN, 0.8f); p.circle(x + 2.2f, y - 3.4f, 1.1f, GREEN) }
        var prev = -1; for (b in body.reversed()) { val x = g.cx(b % 13); val y = g.cy(b / 13); if (prev >= 0) p.line(g.cx(prev % 13), g.cy(prev / 13), x, y, BLUE, 5.6f); p.circle(x, y, 2.8f, BLUE); prev = b }
        val h = body.first(); val x = g.cx(h % 13); val y = g.cy(h / 13); p.circle(x, y, 3.4f, BLUE); for (s in intArrayOf(-1, 1)) { p.circle(x + dx * 1.2f + dy * s * 1.5f, y + dy * 1.2f + dx * s * 1.5f, 1.1f, WHITE); p.circle(x + dx * 1.6f + dy * s * 1.5f, y + dy * 1.6f + dx * s * 1.5f, 0.55f, INK) }
    }
}

class TowerStack : Game(0xFFFDE9D4.toInt(), "Tap to drop each floor.") {
    init { ground = GREEN }
    private class F(var x: Float, var w: Float, val c: Int)
    private val t = arrayListOf(F(50f, 46f, BLUE)); private var x = 10f; private var dir = 1f; private var cam = 0f; private var combo = 0; private val fall = ArrayList<Ob>()
    override fun down(x: Float, y: Float) {
        val top = t.last(); val d = this.x - top.x; val w = top.w - abs(d)
        if (w <= 1.5f) { over = true; shake = 1f; bump = true; fall.add(Ob(this.x, top(t.size), 0f, 10f, top.w, c = BRIGHT[t.size % 6])); return }
        if (abs(d) < 1.8f) { combo++; t.add(F(top.x, min(50f, top.w + if (combo > 2) 3 else 0), BRIGHT[t.size % 6])); add(if (combo > 2) 3 else 2, top.x, top(t.size) - 6, INK); say("Perfect", top.x, top(t.size) - 16, INK); bump = true }
        else { combo = 0; t.add(F(top.x + d / 2, w, BRIGHT[t.size % 6])); add(1, this.x, top(t.size) - 6, INK); fall.add(Ob(if (d > 0) top.x + top.w / 2 + d / 2 else top.x - top.w / 2 + d / 2, top(t.size - 1), d * 0.6f, 5f, abs(d), c = t.last().c)) }
        dir = if (chance(0.5f)) 1f else -1f; this.x = if (dir > 0) -5f else 105f
    }
    private fun top(i: Int) = 130f - i * 9 + cam
    override fun step(dt: Float) { x += dir * (42f + t.size * 1.3f).coerceAtMost(115f) * dt; if (x > 100) dir = -1f; if (x < 0) dir = 1f; val want = max(0f, (t.size - 6) * 9f); cam += (want - cam) * min(1f, dt * 5); for (f in fall) { f.vy += 130 * dt; f.go(dt); f.a += dt * 120 }; fall.removeAll { it.y > 170 } }
    override fun paint(p: Pen) {
        p.circle(20f, 25f, 8f, YELLOW); p.rect(0f, 139f + cam, 100f, 60f, GREEN)
        for ((i, f) in t.withIndex()) { val y = top(i); if (y < 160) { p.rect(f.x - f.w / 2, y, f.w, 9f, f.c); val n = (f.w / 7).toInt(); for (k in 0 until n) p.rect(f.x - n * 3.5f + k * 7 + 1.8f, y + 2.6f, 3.4f, 3.8f, 0x66FFFFFF) } }
        for (f in fall) p.turn(f.a, f.x, f.y) { p.rect(f.x - f.r / 2, f.y, f.r, 9f, f.c) }
        if (!over) { val f = t.last(); p.rect(x - f.w / 2, top(t.size) - 3, f.w, 9f, BRIGHT[t.size % 6]); p.line(x, 0f, x, top(t.size) - 3, 0x55000000, 0.5f) }
    }
}

class SkyJump : Game(0xFFE8F4FF.toInt(), "Drag left and right to steer the jumps.") {
    private var x = 50f; private var y = 110f; private var v = -95f; private val pads = ArrayList<Ob>(); private var top = 0f; private var dist = 0f; private var face = 1f
    init { for (i in 0..9) pads.add(Ob(if (i == 0) 50f else r(12f, 88f), 140f - i * 16, r = 9f)) ; top = 140f - 9 * 16 }
    override fun step(dt: Float) {
        if (held) { val o = x; x += (px - x) * min(1f, dt * 8); if (abs(x - o) > 0.1f) face = if (x > o) 1f else -1f }
        v += 120 * dt; val was = y; y += v * dt
        for (q in pads) { if (q.k == 1) { q.go(dt); if (q.x < 10 && q.vx < 0 || q.x > 90 && q.vx > 0) q.vx = -q.vx }
            if (q.hp > 0 && v > 0 && was + 5 <= q.y + 1 && y + 5 >= q.y - 0.5f && abs(x - q.x) < q.r + 2.5f) { v = if (q.k == 3) -150f else -95f; if (q.k == 3) { burst(q.x, q.y, YELLOW); bump = true }; if (q.k == 2) { q.hp = 0; burst(q.x, q.y, BROWN, 8) } } }
        if (y < 60) { val d = 60 - y; y = 60f; dist += d; top += d; for (q in pads) q.y += d; val s = (dist / 12).toInt(); if (s > score) score = s }
        while (top > -10) { top -= (15f + dist * 0.004f).coerceAtMost(24f) * r(0.75f, 1f); val k = if (chance(0.07f)) 3 else if (chance(min(0.5f, dist * 0.0004f))) (if (chance(0.6f)) 1 else 2) else 0; pads.add(Ob(r(11f, 89f), top, if (k == 1) r(14f, 26f) else 0f, r = 8.5f, k = k)) }
        pads.removeAll { it.y > 160 || it.hp <= 0 }
        if (y > 158) { over = true; shake = 1f; bump = true }
    }
    override fun paint(p: Pen) {
        for (i in 0..4) p.circle((i * 43f) % 100, ((i * 51 + dist * 0.2f) % 170) - 10, 8f, 0xFFFFFFFF.toInt())
        for (q in pads) { p.rect(q.x - q.r, q.y, q.r * 2, 3.4f, intArrayOf(GREEN, BLUE, BROWN, GREEN)[q.k], 1.7f); if (q.k == 3) { p.line(q.x - 2, q.y, q.x + 2, q.y - 2, GREY, 0.9f); p.line(q.x + 2, q.y - 2, q.x - 2, q.y - 4, GREY, 0.9f); p.rect(q.x - 3.5f, q.y - 6, 7f, 1.8f, RED, 0.9f) } }
        p.rect(x - 4, y - 5, 8f, 9f, ORANGE, 3.5f); p.circle(x + face * 1.2f, y - 2, 1.4f, WHITE); p.circle(x + face * 3f, y - 2, 1.2f, WHITE); p.circle(x + face * 1.6f, y - 2, 0.6f, INK); p.circle(x + face * 3.3f, y - 2, 0.55f, INK); p.line(x - 2, y + 4, x - 2.5f, y + 6, INK, 1f); p.line(x + 2, y + 4, x + 2.5f, y + 6, INK, 1f)
    }
}

class Runner : Game(0xFFFFF1DC.toInt(), "Tap to jump. Tap again in the air to double jump.") {
    init { ground = 0xFFD9A066.toInt() }
    private var y = 110f; private var v = 0f; private var jumps = 0; private val obs = ArrayList<Ob>(); private val coins = ArrayList<Ob>(); private var spawn = 1f; private var d = 0f
    override fun down(x: Float, y: Float) { if (jumps < 2) { v = if (jumps == 0) -92f else -78f; jumps++ } }
    override fun step(dt: Float) {
        val s = (48f + time * 0.9f).coerceAtMost(115f); d += s * dt
        v += 235 * dt; y += v * dt; if (y >= 110) { y = 110f; v = 0f; jumps = 0 }
        spawn -= dt; if (spawn <= 0) { spawn = r(44f, 72f) / s; val k = ri(3); obs.add(Ob(110f, if (k == 2) r(82f, 96f) else 110f, r = if (k == 1) 6f else 4.5f, k = k)); if (chance(0.5f)) for (i in 0..2) coins.add(Ob(118f + i * 7, if (k == 2) 106f else 80f - i % 2 * 4, r = 2.4f)) }
        for (o in obs) { o.x -= s * dt * (if (o.k == 2) 1.2f else 1f); val hit = if (o.k == 2) hypot(o.x - 24, o.y - (y - 5)) < 6.2f else abs(o.x - 24) < o.r * 0.7f + 3 && y > 110 - (if (o.k == 1) 12 else 9); if (hit) { over = true; shake = 1f; bump = true; burst(24f, y, RED, 16) }; if (o.hp == 1 && o.x < 18) { o.hp = 2; add(1, 24f, y - 16, INK) } }
        for (c in coins) { c.x -= s * dt; if (hypot(c.x - 24, c.y - (y - 4)) < 7) { c.hp = 0; add(2, c.x, c.y - 4, ORANGE) } }
        obs.removeAll { it.x < -10 }; coins.removeAll { it.hp <= 0 || it.x < -5 }
    }
    override fun paint(p: Pen) {
        p.circle(78f, 30f, 10f, ORANGE); for (i in 0..3) { val x = ((i * 50 - d * 0.15f) % 200 + 200) % 200 - 50; p.poly(0xFFF2CFA0.toInt(), x - 30, 114f, x + 30, 114f, x, 62f + i % 2 * 14) }
        p.rect(0f, 114f, 100f, 36f, 0xFFD9A066.toInt()); p.rect(0f, 114f, 100f, 2f, 0xFFB57B45.toInt()); for (i in 0..8) { val x = ((i * 15 - d) % 135 + 135) % 135 - 10; p.rect(x, 121f + i % 3 * 8, 5f, 1.2f, 0xFFB57B45.toInt(), 0.6f) }
        for (o in obs) when (o.k) { 0 -> { p.rect(o.x - 1.6f, 102f, 3.2f, 12f, GREEN, 1.6f); p.rect(o.x - 4.6f, 104f, 2.4f, 5f, GREEN, 1.2f); p.rect(o.x - 4f, 107.5f, 4f, 2f, GREEN); p.rect(o.x + 2.4f, 103f, 2.4f, 4f, GREEN, 1.2f); p.rect(o.x, 105.5f, 4f, 2f, GREEN) } 1 -> { p.circle(o.x, 109f, 6f, GREY); p.circle(o.x - 2, 107f, 1.6f, 0x33000000) } else -> { val f = sn(time * 14) * 4; p.poly(PURPLE, o.x - 5, o.y, o.x + 4, o.y - 2, o.x + 4, o.y + 2); p.poly(PURPLE, o.x - 1, o.y, o.x + 4, o.y, o.x + 3, o.y - f - 2) } }
        for (c in coins) { p.circle(c.x, c.y, c.r, YELLOW); p.ring(c.x, c.y, c.r * 0.65f, ORANGE, 0.6f) }
        val k = if (y < 110) 1.2f else sn(time * 18) * 2.6f
        p.line(24f, y - 2, 24f - k, y + 4, INK, 1.8f); p.line(24f, y - 2, 24f + k, y + 4, INK, 1.8f); p.rect(20.5f, y - 11, 7f, 10f, RED, 3f); p.line(22f, y - 8, 22f + k * 1.4f, y - 5, SKIN, 1.5f); p.circle(24.5f, y - 13.5f, 3.6f, SKIN); p.rect(21f, y - 17, 7f, 3.4f, NAVY, 1.7f); p.circle(26f, y - 13.5f, 0.6f, INK)
    }
}

class LaneRacer : Game(0xFF5FA85A.toInt(), "Tap left or right to change lane.") {
    private var lane = 1; private var x = 50f; private val cars = ArrayList<Ob>(); private var spawn = 0.4f; private var d = 0f
    init { lives = 3 }
    override fun down(x: Float, y: Float) { lane = (lane + if (x < 50) -1 else 1).coerceIn(0, 2) }
    private fun lx(i: Int) = 26f + i * 24
    override fun step(dt: Float) {
        val s = (58f + time * 1.2f).coerceAtMost(150f); d += s * dt; x += (lx(lane) - x) * min(1f, dt * 16)
        spawn -= dt; if (spawn <= 0) { spawn = r(38f, 52f) / s; val a = ri(3); cars.add(Ob(lx(a), -44f, c = BRIGHT[ri(6)])); if (chance(0.4f)) { val b = (a + 1 + ri(2)) % 3; if (chance(0.5f)) cars.add(Ob(lx(b), -44f, c = BRIGHT[ri(6)])) else cars.add(Ob(lx(b), -44f, k = 1)) } }
        for (c in cars) { c.y += s * dt * 0.8f; if (c.hp > 0 && abs(c.x - x) < 11 && abs(c.y - 122) < (if (c.k == 1) 12 else 17)) { c.hp = 0; if (c.k == 1) add(5, c.x, c.y - 10, YELLOW) else { burst(x, 115f, ORANGE, 18); hurt() } } else if (c.hp == 1 && c.y > 145 && c.k == 0) { c.hp = 2; score++ } }
        cars.removeAll { it.hp <= 0 || it.y > 210 }
    }
    private fun car(p: Pen, x: Float, y: Float, c: Int, me: Boolean) { for (s in intArrayOf(-1, 1)) for (q in intArrayOf(-1, 1)) p.rect(x + s * 7.2f - 1.4f, y + q * 7 - 2.5f, 2.8f, 5f, INK, 1f); p.rect(x - 7, y - 12, 14f, 24f, c, 4f); p.rect(x - 5, y - (if (me) 6 else 2), 10f, 5f, 0xFFBFE3FF.toInt(), 1.5f); p.rect(x - 5, y + (if (me) 5 else -9), 10f, 3.4f, 0xFF8FB8D8.toInt(), 1.2f); if (me) p.rect(x - 1.2f, y - 12, 2.4f, 24f, WHITE) }
    override fun paint(p: Pen) {
        p.rect(12f, -60f, 76f, 270f, 0xFF43474F.toInt()); p.rect(12f, -60f, 1.6f, 270f, WHITE); p.rect(86.4f, -60f, 1.6f, 270f, WHITE)
        for (l in 0..1) for (i in 0..9) p.rect(37.3f + l * 24, ((i * 26 + d) % 260) - 50, 1.4f, 13f, 0xCCFFFFFF.toInt()); for (i in 0..6) { val y = ((i * 37 + d) % 259) - 50; p.circle(5f, y, 4f, 0xFF3F8442.toInt()); p.circle(95f, y + 14, 4f, 0xFF3F8442.toInt()) }
        for (c in cars) if (c.k == 1) { p.circle(c.x, c.y, 4.4f, YELLOW); p.ring(c.x, c.y, 2.8f, ORANGE, 0.9f) } else car(p, c.x, c.y, c.c, false)
        car(p, x, 122f, RED, true)
    }
}

class RoadCross : Game(0xFF8BCB6B.toInt(), "Tap to hop forward, swipe to hop sideways.") {
    private var col = 4; private var row = 0; private var cam = 0f; private val rows = HashMap<Int, Ob>(); private var hop = 0f; private var fx = 0f; private var fy = 0f
    private fun lane(i: Int) = rows.getOrPut(i) { val road = i > 1 && (i % 5 != 0) && chance(min(0.85f, 0.62f + i * 0.005f)); Ob(r(0f, 60f), 0f, (if (chance(0.5f)) 1 else -1) * (14f + min(i, 60) * 0.4f) * r(0.8f, 1.4f), k = if (road) 1 else 0, c = BRIGHT[ri(6)], a = r(38f, 60f)) }
    private fun go(c: Int, r: Int) { if (c !in 0..8 || r < 0 || hop > 0.05f) return; fx = 10f * (col - c); fy = 12f * (r - row); col = c; row = r; hop = 0.12f; if (r > score) { score = r; if (r % 10 == 0) say("$r", 50f, 60f) } }
    override fun tap(x: Float, y: Float) = go(col, row + 1)
    override fun swipe(sx: Int, sy: Int) = go(col + sx, row - sy)
    private fun cars(o: Ob): List<Float> { val n = (140 / o.a).toInt() + 1; val span = n * o.a; return (0 until n).map { (((o.x + it * o.a) % span) + span) % span - 20 } }
    override fun step(dt: Float) {
        hop = (hop - dt).coerceAtLeast(0f); cam += max(0f, (row - 3) * 12f - cam) * min(1f, dt * 4) + (if (row > 2) (2.2f + row * 0.05f) * dt else 0f)
        for (i in row - 4..row + 12) if (i >= 0) lane(i).let { if (it.k == 1) it.x += it.vx * dt }
        val l = lane(row); val x = 10f + col * 10
        if (l.k == 1 && hop <= 0.04f && cars(l).any { abs(it - x) < 9.5f } || row * 12 - cam < -24) { over = true; shake = 1f; bump = true; burst(x, 128f - row * 12 + cam, WHITE, 18) }
    }
    override fun paint(p: Pen) {
        val from = max(0, (cam / 12).toInt() - 2)
        for (i in from + 17 downTo from) { val o = lane(i); val y = 128f - i * 12 + cam
            if (o.k == 1) { p.rect(0f, y - 6, 100f, 12f, 0xFF4B4F58.toInt()); for (k in 0..5) p.rect(k * 20f, y + 5.2f, 9f, 0.8f, 0x66FFFFFF); for (x in cars(o)) { p.rect(x - 8, y - 4, 16f, 8f, o.c, 2.5f); p.rect(x + (if (o.vx > 0) 1 else -5), y - 3, 4f, 6f, 0xFFBFE3FF.toInt(), 1f); p.circle(x + (if (o.vx > 0) 7.2f else -7.2f), y - 2.4f, 0.8f, YELLOW); p.circle(x + (if (o.vx > 0) 7.2f else -7.2f), y + 2.4f, 0.8f, YELLOW) } }
            else { p.rect(0f, y - 6, 100f, 12f, if (i % 2 == 0) 0xFF8BCB6B.toInt() else 0xFF82C263.toInt()); p.circle((i * 37f) % 100, y, 1f, YELLOW); p.circle((i * 59f + 20) % 100, y + 2, 1f, PINK) } }
        val k = hop / 0.12f; val x = 10f + col * 10 + fx * k; val y = 128f - row * 12 + cam + fy * k - sn(k * 3.14f) * 4
        p.circle(x, y + 3 + sn(k * 3.14f) * 4, 3.4f, 0x33000000); p.rect(x - 4, y - 5, 8f, 8.5f, WHITE, 3f); p.rect(x - 1, y - 7.4f, 2f, 3f, RED, 1f); p.circle(x - 1.8f, y - 2.6f, 0.8f, INK); p.circle(x + 1.8f, y - 2.6f, 0.8f, INK); p.poly(ORANGE, x - 1, y - 1.2f, x + 1, y - 1.2f, x, y + 0.8f)
    }
}

class FruitSlice : Game(0xFF4A3327.toInt(), "Swipe through the fruit, not the bombs.") {
    private val f = ArrayList<Ob>(); private val halves = ArrayList<Ob>(); private var spawn = 0.3f; private val trail = ArrayList<Ob>(); private var lx = 0f; private var ly = 0f; private var combo = 0; private var ct = 0f
    init { lives = 3 }
    override fun down(x: Float, y: Float) { lx = x; ly = y }
    override fun move(x: Float, y: Float) {
        trail.add(Ob(x, y, a = 0.16f)); val dx = x - lx; val dy = y - ly; val l = hypot(dx, dy); if (l < 0.5f) return
        for (o in f) if (o.hp > 0) { val k = (((o.x - lx) * dx + (o.y - ly) * dy) / (l * l)).coerceIn(0f, 1f); if (hypot(lx + dx * k - o.x, ly + dy * k - o.y) < o.r + 1) { o.hp = 0
            if (o.k == 9) { burst(o.x, o.y, ORANGE, 30, 80f); hurt() } else { combo++; ct = 0.35f; add(1, o.x, o.y); if (combo == 3) { add(3, o.x, o.y - 10, YELLOW); say("Combo", o.x, o.y - 18, YELLOW) }; burst(o.x, o.y, inside(o.k), 10); bump = true; for (s in intArrayOf(-1, 1)) halves.add(Ob(o.x, o.y, o.vx + s * 16, o.vy, o.r, o.k, o.c, a = s * 40f)) } } }
        lx = x; ly = y
    }
    private fun inside(k: Int) = intArrayOf(0xFFFF5F5F.toInt(), 0xFFFFE08A.toInt(), CREAM, 0xFFFFB347.toInt())[k % 4]
    override fun step(dt: Float) {
        ct -= dt; if (ct <= 0) combo = 0
        spawn -= dt; if (spawn <= 0) { spawn = (1.35f - time * 0.01f).coerceAtLeast(0.6f); repeat(1 + ri(3)) { val x = r(15f, 85f); val bomb = chance(0.14f); val k = ri(4); f.add(Ob(x, 158f, (50 - x) * r(0.1f, 0.5f), -r(112f, 138f), if (bomb) 6f else 5.5f + k % 2 * 2, if (bomb) 9 else k, if (bomb) INK else intArrayOf(GREEN, YELLOW, RED, ORANGE)[k])) } }
        for (o in f + halves) { o.vy += 85 * dt; o.go(dt) }
        for (o in f) if (o.y > 165 && o.vy > 0 && o.hp > 0) { o.hp = 0; if (o.k != 9) hurt() }
        for (t in trail) t.a -= dt; trail.removeAll { it.a <= 0 }; f.removeAll { it.hp <= 0 }; halves.removeAll { it.y > 170 }
    }
    override fun paint(p: Pen) {
        for (i in 0..5) p.rect(0f, i * 26f, 100f, 1f, 0x33000000)
        for (o in halves) p.turn(o.a + o.y, o.x, o.y) { p.arc(o.x, o.y, o.r / 2, 0f, 180f, inside(o.k), o.r); p.arc(o.x, o.y, o.r, 0f, 180f, o.c, 1.4f) }
        for (o in f) { p.circle(o.x, o.y, o.r, o.c); if (o.k == 9) { p.line(o.x, o.y - 6, o.x + 3, o.y - 9, CREAM, 0.9f); p.circle(o.x + 3, o.y - 9, 1.3f, ORANGE); p.line(o.x - 2, o.y - 2, o.x + 2, o.y + 2, RED, 1.2f); p.line(o.x + 2, o.y - 2, o.x - 2, o.y + 2, RED, 1.2f) } else { p.circle(o.x - o.r * 0.35f, o.y - o.r * 0.35f, o.r * 0.22f, 0x77FFFFFF); if (o.k == 0) for (i in -1..1) p.arc(o.x, o.y, o.r * 0.6f, 200f + i * 50, 30f, 0xFF1F8A55.toInt(), 1f); p.line(o.x, o.y - o.r, o.x + 1, o.y - o.r - 2, BROWN, 0.9f) } }
        for (i in 1 until trail.size) { val a = trail[i - 1]; val b = trail[i]; if (hypot(a.x - b.x, a.y - b.y) < 40) p.line(a.x, a.y, b.x, b.y, WHITE, 2.4f * (b.a / 0.16f)) }
    }
}

class EggCatch : Game(0xFFFFE9A8.toInt(), "Drag the basket to catch the eggs.") {
    init { ground = GREEN }
    private var x = 50f; private val e = ArrayList<Ob>(); private var spawn = 0.4f; private var lay = 0
    init { lives = 3 }
    override fun step(dt: Float) {
        if (held) x += (px.coerceIn(10f, 90f) - x) * min(1f, dt * 16)
        spawn -= dt; if (spawn <= 0) { spawn = (1.05f - time * 0.009f).coerceAtLeast(0.38f); lay = ri(4); val k = if (chance(0.1f)) 1 else if (chance(0.15f)) 2 else 0; e.add(Ob(14f + lay * 24, 36f, 0f, 22f + time * 0.4f, 3f, k)) }
        for (o in e) { o.vy += 14 * dt; o.go(dt); if (o.hp > 0 && o.y in 122f..129f && abs(o.x - x) < 11) { o.hp = 0; when (o.k) { 2 -> { say("Yuck", x, 112f, INK); hurt() } 1 -> add(5, x, 112f, ORANGE) else -> add(1, x, 112f, INK) }; bump = true } else if (o.hp > 0 && o.y > 140) { o.hp = 0; burst(o.x, 140f, if (o.k == 2) BROWN else YELLOW, 8, 22f); if (o.k != 2) hurt() } }
        e.removeAll { it.hp <= 0 }
    }
    override fun paint(p: Pen) {
        p.rect(0f, 142f, 100f, 8f, GREEN); p.rect(0f, 31f, 100f, 3.4f, BROWN)
        for (i in 0..3) { val hx = 14f + i * 24; val b = if (i == lay && spawn > 0.25f) 1.2f else 0f; p.circle(hx, 24f + b, 7f, WHITE); p.poly(WHITE, hx - 10, 16f + b, hx - 4, 21f + b, hx - 5, 27f + b); p.circle(hx + 4, 15f + b, 4f, WHITE); p.circle(hx + 3.5f, 10.6f + b, 1.6f, RED); p.circle(hx + 5.5f, 11.2f + b, 1.4f, RED); p.poly(ORANGE, hx + 7.5f, 14f + b, hx + 11, 15.4f + b, hx + 7.5f, 16.6f + b); p.circle(hx + 5, 14.4f + b, 0.7f, INK); p.line(hx - 2, 30f, hx - 2, 32f, ORANGE, 1f); p.line(hx + 2, 30f, hx + 2, 32f, ORANGE, 1f) }
        for (o in e) if (o.k == 2) { p.circle(o.x, o.y, 2.6f, BROWN); p.circle(o.x, o.y - 2, 1.7f, BROWN) } else { p.circle(o.x, o.y + 0.6f, 3f, if (o.k == 1) YELLOW else CREAM); p.circle(o.x, o.y - 1, 2.3f, if (o.k == 1) YELLOW else CREAM); p.ring(o.x, o.y, 3.2f, 0x22000000, 0.4f) }
        p.arc(x, 124f, 10f, 180f, 180f, BROWN, 1.4f); p.poly(0xFFC98D52.toInt(), x - 12, 124f, x + 12, 124f, x + 9, 136f, x - 9, 136f); p.rect(x - 13, 122f, 26f, 3.4f, BROWN, 1.7f); for (i in 0..3) p.line(x - 8 + i * 5.3f, 126f, x - 7 + i * 4.6f, 135f, 0x44000000, 0.6f)
    }
}

class GravityFlip : Game(0xFF221B44.toInt(), "Tap to flip gravity.") {
    init { sky = PURPLE; ground = PURPLE }
    private var y = 112f; private var dir = 1f; private var v = 0f; private val sp = ArrayList<Ob>(); private var spawn = 0.8f; private var d = 0f
    override fun down(x: Float, y: Float) { dir = -dir; bump = true }
    override fun step(dt: Float) {
        val s = (50f + time * 0.9f).coerceAtMost(112f); d += s * dt; v += dir * 520 * dt; y += v * dt; if (y > 112) { y = 112f; v = 0f }; if (y < 38) { y = 38f; v = 0f }
        spawn -= dt; if (spawn <= 0) { spawn = r(30f, 58f) / s; val up = chance(0.5f); sp.add(Ob(108f, if (up) 33f else 117f, k = if (up) 1 else 0, r = r(9f, 15f))); if (chance(0.4f)) sp.add(Ob(108f + r(16f, 24f), r(60f, 90f), k = 2, r = 3f)) }
        for (o in sp) { o.x -= s * dt; if (o.k == 2) { if (hypot(o.x - 26, o.y - y) < 8) { o.hp = 0; add(3, o.x, o.y, YELLOW) } } else { val tip = if (o.k == 1) 33 + o.r else 117 - o.r; if (abs(o.x - 26) < 6.5f && (if (o.k == 1) y - 4 < tip - 2 else y + 4 > tip + 2)) { over = true; shake = 1f; bump = true; burst(26f, y, TEAL, 24) }; if (o.hp == 1 && o.x < 18) { o.hp = 2; add(1, 26f, 75f) } } }
        sp.removeAll { it.hp <= 0 || it.x < -10 }
    }
    override fun paint(p: Pen) {
        p.rect(0f, 0f, 100f, 33f, PURPLE); p.rect(0f, 117f, 100f, 33f, PURPLE); for (i in 0..7) { val x = ((i * 16 - d) % 128 + 128) % 128 - 14; p.rect(x, 24f, 8f, 4f, 0x33FFFFFF, 1f); p.rect(x + 5, 122f, 8f, 4f, 0x33FFFFFF, 1f) }
        for (o in sp) if (o.k == 2) { p.turn(time * 120, o.x, o.y) { p.poly(YELLOW, o.x, o.y - 4, o.x + 3, o.y, o.x, o.y + 4, o.x - 3, o.y) } } else { val b = if (o.k == 1) 33f else 117f; val tip = if (o.k == 1) b + o.r else b - o.r; p.poly(RED, o.x - 5, b, o.x + 5, b, o.x, tip) }
        p.turn(if (dir > 0) 0f else 180f, 26f, y) { p.rect(21.5f, y - 4.5f, 9f, 9f, TEAL, 2f); p.circle(25f, y - 1, 1.2f, WHITE); p.circle(28.4f, y - 1, 1.2f, WHITE); p.circle(25.4f, y - 1, 0.5f, INK); p.circle(28.8f, y - 1, 0.5f, INK) }
    }
}

class ColourGate : Game(0xFF1C1C24.toInt(), "Tap to hop. Pass only through your own colour.") {
    private var y = 112f; private var v = 0f; private var cam = 0f; private var c = ri(4); private val rings = ArrayList<Ob>(); private var made = 0; private val cols = intArrayOf(RED, YELLOW, TEAL, PURPLE)
    init { repeat(3) { more() } }
    private fun more() { made++; rings.add(Ob(50f, 128f - made * 72f, r = 20f, vx = (if (chance(0.5f)) 1 else -1) * (70f + made * 4).coerceAtMost(170f))) }
    override fun down(x: Float, y: Float) { v = -58f }
    override fun step(dt: Float) {
        v += 150 * dt; y += v * dt; if (score == 0 && y > 112) { y = 112f; v = 0f }
        for (g in rings) { g.a += g.vx * dt
            for (s in intArrayOf(-1, 1)) { val edge = g.y + s * g.r; if (abs(y - edge) < 4.4f) { val ang = ((if (s > 0) 90f else 270f) - g.a) % 360; val k = floor(((ang + 720) % 360) / 90).toInt(); if (k != c && y > g.y - 99) { over = true; shake = 1f; bump = true; burst(50f, y, cols[c], 26) } } }
            if (g.k == 0 && y < g.y) { g.k = 1; add(1, 50f, g.y, WHITE); bump = true }
            if (g.k == 1 && y < g.y - 33) { g.k = 2; var n = ri(4); if (n == c) n = (n + 1) % 4; c = n; burst(50f, y, cols[c], 8) } }
        if (y - cam < 78) cam = y - 78
        if (y - cam > 152) { over = true; shake = 1f }
        if (rings.last().y > cam - 80) more(); rings.removeAll { it.y - cam > 190 }
    }
    override fun paint(p: Pen) {
        for (g in rings) { for (i in 0..3) p.arc(g.x, g.y - cam, g.r, g.a + i * 90, 90f, cols[i], 5f); if (g.k == 0) p.circle(g.x, g.y - cam, 2.2f, WHITE); if (g.k < 2) for (i in 0..3) p.arc(50f, g.y - cam - 36, 1.6f, i * 90f, 90f, cols[i], 3.2f) }
        p.circle(50f, y - cam, 3.6f, cols[c])
    }
}

class KnifeThrow : Game(0xFF26344A.toInt(), "Tap to throw. Do not hit another knife.") {
    private val stuck = ArrayList<Float>(); private var spin = 0f; private var need = 6; private var level = 1; private var fly = -1f; private val apples = ArrayList<Float>(); private var flip = 2f; private var dir = 1f
    init { next() }
    private fun next() { stuck.clear(); apples.clear(); need = 5 + min(level, 6); repeat(min(level / 2, 3)) { stuck.add(r(0f, 360f)) }; repeat(1 + ri(2)) { apples.add(r(0f, 360f)) } }
    override fun down(x: Float, y: Float) { if (fly < 0) fly = 118f }
    private fun gap(a: Float, b: Float): Float { val d = (((a - b) % 360) + 540) % 360 - 180; return abs(d) }
    override fun step(dt: Float) {
        flip -= dt; if (flip <= 0) { flip = r(1.4f, 3f); if (level > 2 && chance(0.5f)) dir = -dir }
        spin += dir * (70f + level * 14 + sn(time * 1.6f) * level * 8) * dt
        if (fly >= 0) { fly -= 320 * dt; if (fly < 74) { fly = -1f; val a = ((90 - spin) % 360 + 360) % 360
            if (stuck.any { gap(it, a) < 12 }) { over = true; shake = 1f; bump = true; burst(50f, 78f, GREY, 16) }
            else { stuck.add(a); need--; add(1, 50f, 98f); burst(50f, 72f, BROWN, 5); apples.filter { gap(it, a) < 14 }.forEach { apples.remove(it); add(3, 50f, 84f, YELLOW); burst(50f, 75f, RED) }; if (need == 0) { level++; say("Level $level", 50f, 48f, YELLOW); bump = true; next() } } } }
    }
    private fun knife(p: Pen, x: Float, tip: Float) { p.poly(0xFFDDE4EC.toInt(), x, tip, x + 1.8f, tip + 4, x + 1.8f, tip + 14, x - 1.8f, tip + 14, x - 1.8f, tip + 4); p.rect(x - 2.4f, tip + 14, 4.8f, 1.8f, GREY, 0.6f); p.rect(x - 1.5f, tip + 15.5f, 3f, 9f, RED, 1.4f) }
    override fun paint(p: Pen) {
        for (a in stuck) p.turn(a + spin - 90, 50f, 48f) { knife(p, 50f, 64f) }
        for (a in apples) p.turn(a + spin - 90, 50f, 48f) { p.circle(50f, 73f, 3.4f, RED); p.line(50f, 76f, 50.6f, 78f, GREEN, 1f) }
        p.circle(50f, 48f, 22f, BROWN); p.circle(50f, 48f, 19f, 0xFFD8A66B.toInt()); p.turn(spin, 50f, 48f) { p.ring(50f, 48f, 13f, 0xFFBE8A50.toInt(), 1f); p.ring(51f, 48f, 7f, 0xFFBE8A50.toInt(), 1f); p.line(50f, 48f, 66f, 48f, 0xFFBE8A50.toInt(), 0.8f) }
        knife(p, 50f, if (fly >= 0) fly else 118f)
        for (i in 0 until need) p.rect(5f, 136f - i * 6, 8f, 2.4f, WHITE, 1.2f)
    }
}

class MoonLander : Game(0xFF11121F.toInt(), "Hold a side to steer, hold the middle to slow down.") {
    init { ground = 0xFF8F93A6.toInt() }
    private var l = Ob(50f, 12f); private var fuel = 100f; private var pad = 50f; private var width = 12f; private var level = 0; private var land = FloatArray(0); private var wait = 0f; private var fire = 0
    init { lives = 3; next() }
    private fun next() { level++; width = (13f - level * 0.6f).coerceAtLeast(6.5f); pad = r(18f, 82f); l = Ob(r(20f, 80f), 10f, r(-8f, 8f), 4f); fuel = 100f; land = FloatArray(21) { if (abs(it * 5f - pad) < width + 4) 132f else r(112f, 134f) } }
    private fun gy(x: Float): Float { val f = (x / 5).coerceIn(0f, 19.99f); val i = f.toInt(); return land[i] + (land[i + 1] - land[i]) * (f - i) }
    override fun step(dt: Float) {
        if (wait > 0) { wait -= dt; if (wait <= 0) next(); return }
        l.vy += 11f * dt; fire = 0
        if (held && fuel > 0) { fuel -= 11 * dt; if (px < 34) { l.vx -= 17 * dt; l.vy -= 7 * dt; fire = 1 } else if (px > 66) { l.vx += 17 * dt; l.vy -= 7 * dt; fire = 2 } else { l.vy -= 30 * dt; fire = 3 } }
        l.go(dt); l.x = l.x.coerceIn(4f, 96f); if (l.y < 4) { l.y = 4f; l.vy = max(0f, l.vy) }
        if (l.y + 6 >= gy(l.x)) { if (abs(l.x - pad) < width && l.vy < 17 && abs(l.vx) < 11) { val n = 5 + (fuel / 10).toInt(); add(n, l.x, l.y - 12, YELLOW); say("Landed", 50f, 60f, GREEN); bump = true; wait = 1f } else { burst(l.x, l.y, ORANGE, 30, 60f); say(if (abs(l.x - pad) < width) "Too fast" else "Missed the pad", 50f, 60f, RED); hurt(); wait = 1f } ; l.vx = 0f; l.vy = 0f; l.y = gy(l.x) - 6 }
    }
    override fun paint(p: Pen) {
        for (i in 0..36) p.circle((i * 61.7f) % 100, (i * 37.3f) % 120, 0.4f, 0xAAFFFFFF.toInt()); p.circle(78f, 30f, 8f, BLUE); p.circle(76f, 28f, 3f, GREEN)
        for (i in 0..19) p.poly(0xFF8F93A6.toInt(), i * 5f, land[i], i * 5f + 5.1f, land[i + 1], i * 5f + 5.1f, 150f, i * 5f, 150f)
        p.rect(pad - width, 131f, width * 2, 2.6f, GREEN, 1f); p.line(pad - width, 131f, pad - width, 124f, WHITE, 0.6f); p.poly(RED, pad - width, 124f, pad - width + 5, 125.6f, pad - width, 127.4f)
        if (fire == 3) p.poly(ORANGE, l.x - 2, l.y + 4, l.x + 2, l.y + 4, l.x, l.y + 11 + sn(time * 40) * 2); if (fire == 1) p.poly(ORANGE, l.x + 5, l.y - 1, l.x + 5, l.y + 1.6f, l.x + 10, l.y); if (fire == 2) p.poly(ORANGE, l.x - 5, l.y - 1, l.x - 5, l.y + 1.6f, l.x - 10, l.y)
        p.line(l.x - 3, l.y + 2, l.x - 6, l.y + 6, GREY, 1f); p.line(l.x + 3, l.y + 2, l.x + 6, l.y + 6, GREY, 1f); p.rect(l.x - 4.5f, l.y - 4, 9f, 8f, WHITE, 2.5f); p.circle(l.x, l.y - 0.6f, 2f, BLUE)
        p.rect(6f, 6f, 30f, 3f, 0x33FFFFFF, 1.5f); p.rect(6f, 6f, 30f * max(0f, fuel) / 100, 3f, if (fuel < 25) RED else YELLOW, 1.5f); p.text("Speed ${max(0f, l.vy).toInt()}", 94f, 7.5f, 4.4f, if (l.vy < 17) GREEN else RED, 1)
    }
}

class Moles : Game(0xFF7CC47F.toInt(), "Tap the moles. Not the rabbits.") {
    private val m = Array(9) { Ob(22f + it % 3 * 28, 46f + it / 3 * 36) }; private var spawn = 0.4f
    init { left = 40f }
    override fun down(x: Float, y: Float) { val o = m.filter { it.a > 0.15f && it.hp == 2 }.minByOrNull { hypot(it.x - x, it.y - 4 - y) } ?: return; if (hypot(o.x - x, o.y - 4 - y) < 14) { o.hp = 1; o.vy = min(o.vy, 0.12f); if (o.k == 1) { score = max(0, score - 3); say("-3", o.x, o.y - 18, RED); shake = 0.7f } else { add(if (o.k == 2) 3 else 1, o.x, o.y - 18, if (o.k == 2) YELLOW else WHITE); burst(o.x, o.y - 6, YELLOW, 8); bump = true } } }
    override fun step(dt: Float) {
        spawn -= dt; if (spawn <= 0) { spawn = r(0.3f, 0.75f) * (1f - min(0.5f, time * 0.012f)); m.filter { it.vy <= 0 && it.a <= 0 }.let { q -> if (q.isNotEmpty()) q[ri(q.size)].let { o -> o.vy = r(0.7f, 1.1f); o.hp = 2; o.k = if (chance(0.2f)) 1 else if (chance(0.1f)) 2 else 0 } } }
        for (o in m) { o.vy -= dt; o.a = (o.a + (if (o.vy > 0) 6 else -6) * dt).coerceIn(0f, 1f) }
    }
    override fun paint(p: Pen) {
        for (i in 0..20) p.circle((i * 31f) % 100, 20f + (i * 47f) % 125, 1.2f, 0xFF6BB56F.toInt())
        for (o in m) { p.rect(o.x - 12, o.y + 1, 24f, 11f, 0xFF5B3A26.toInt(), 5.5f)
            if (o.a > 0) { val y = o.y + 8 - o.a * 14; val c = if (o.k == 1) WHITE else if (o.k == 2) YELLOW else 0xFF8C5F42.toInt(); if (o.k == 1) { p.rect(o.x - 5, y - 13, 3.4f, 10f, WHITE, 1.7f); p.rect(o.x + 1.6f, y - 13, 3.4f, 10f, WHITE, 1.7f); p.rect(o.x - 4.2f, y - 11, 1.8f, 7f, PINK, 0.9f); p.rect(o.x + 2.4f, y - 11, 1.8f, 7f, PINK, 0.9f) }
                p.rect(o.x - 8, y - 6, 16f, o.y + 10 - y + 4, c, 7.5f); if (o.hp == 1) { p.text("x", o.x - 3, y - 0.4f, 4f, INK); p.text("x", o.x + 3, y - 0.4f, 4f, INK) } else { p.circle(o.x - 3, y, 1.3f, INK); p.circle(o.x + 3, y, 1.3f, INK) }; p.circle(o.x, y + 3, 1.8f, PINK) }
            p.rect(o.x - 13, o.y + 8, 26f, 9f, 0xFF7CC47F.toInt(), 2f); p.rect(o.x - 12, o.y + 7, 24f, 5f, 0xFF7A4F33.toInt(), 2.5f) }
    }
}

class PianoTiles : Game(0xFFF3EEFF.toInt(), "Tap the dark tiles, from the bottom up.") {
    private val t = ArrayList<Ob>(); private var y0 = 0f; private var lastCol = 0
    init { for (i in 0..4) t.add(Ob(0f, 92f - i * 30, k = pick(), c = NAVY)) }
    private fun pick(): Int { var k = ri(4); if (k == lastCol && chance(0.6f)) k = (k + 1 + ri(3)) % 4; lastCol = k; return k }
    override fun down(x: Float, y: Float) {
        val n = t.firstOrNull { it.hp > 0 } ?: return; val c = (x / 25).toInt().coerceIn(0, 3)
        if (c == n.k && y > n.y - 10) { n.hp = 0; add(1, c * 25 + 12.5f, n.y + 10, PURPLE); bump = true; burst(c * 25 + 12.5f, n.y + 15, BRIGHT[score % 6], 6) } else if (t.any { it.hp > 0 && it.k == c && y in it.y..it.y + 30 } || y > n.y - 10) { y0 = 1f; over = true; shake = 1f; bump = true; say("Wrong tile", 50f, 60f, RED) }
    }
    override fun step(dt: Float) { val s = (38f + score * 0.8f).coerceAtMost(130f); for (o in t) o.y += s * dt; while (t.last().y > -32) t.add(Ob(0f, t.last().y - 30, k = pick())); if (t.any { it.hp > 0 && it.y > 148 }) { over = true; shake = 1f; say("Too late", 50f, 60f, RED) }; t.removeAll { it.y > 155 } }
    override fun paint(p: Pen) {
        for (i in 1..3) p.line(i * 25f, 0f, i * 25f, 150f, 0x22000000, 0.4f)
        for (o in t) { p.rect(o.k * 25f + 0.6f, o.y + 0.6f, 23.8f, 28.8f, if (o.hp > 0) INK else 0xFFD9CCFF.toInt(), 2.5f); if (o.hp > 0) p.circle(o.k * 25f + 12.5f, o.y + 24, 2f, BRIGHT[o.k]) }
    }
}
