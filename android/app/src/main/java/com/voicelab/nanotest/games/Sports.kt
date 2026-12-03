package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Only the picture of the penalty game in the library; the game itself is the Football view. */
class PenaltyCard : Game(0xFF3FA34D.toInt(), "") {
    override fun step(dt: Float) {}
    override fun paint(p: Pen) { p.rect(0f, 0f, 100f, 62f, SKY); p.rect(0f, 46f, 100f, 16f, NAVY); p.rect(14f, 26f, 72f, 50f, 0x66FFFFFF); for (i in 0..6) p.line(14f + i * 12, 26f, 14f + i * 12, 76f, 0x88FFFFFF.toInt(), 0.6f); for (i in 0..4) p.line(14f, 26f + i * 11, 86f, 26f + i * 11, 0x88FFFFFF.toInt(), 0.6f)
        p.line(14f, 76f, 14f, 26f, WHITE, 3f); p.line(14f, 26f, 86f, 26f, WHITE, 3f); p.line(86f, 26f, 86f, 76f, WHITE, 3f); p.rect(44f, 48f, 12f, 18f, ORANGE, 4f); p.circle(50f, 42f, 5.5f, SKIN); p.line(46f, 64f, 44f, 76f, INK, 4f); p.line(54f, 64f, 56f, 76f, INK, 4f); ball(p, 50f, 118f, 13f) }
}

private fun ball(p: Pen, x: Float, y: Float, r: Float) { p.circle(x, y, r, WHITE); p.ring(x, y, r, INK, r * 0.07f); for (i in 0..5) { val a = i * 1.2566f; if (i < 5) p.circle(x + kotlin.math.cos(a) * r * 0.72f, y + kotlin.math.sin(a) * r * 0.72f, r * 0.17f, INK) else p.circle(x, y, r * 0.27f, INK) } }

class Hoops : Game(0xFFFFE2BF.toInt(), "Swipe the ball up into the hoop.") {
    init { ground = 0xFFD98E4F.toInt() }
    private var b = Ob(50f, 124f, r = 6.5f); private var fly = false; private var hx = 50f; private var hit = false; private var done = 0f; private var streak = 0; private var t = 0f
    private var sx = 50f
    init { left = 45f }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { if (!fly && dy < -10) { fly = true; hit = false; t = 0f; val k = (-dy / 55f).coerceIn(0.75f, 1.2f); b.vy = -165f * (0.86f + k * 0.17f); b.vx = dx / -dy * 78f } }
    override fun step(dt: Float) {
        hx = 50f + if (score >= 10) sn(time * (0.8f + score * 0.01f)) * 24 else 0f
        if (done > 0) { done -= dt; if (done <= 0) { sx = r(30f, 70f); b = Ob(sx, 124f, r = 6.5f); fly = false } }
        if (!fly) return
        t += dt; val was = b.y; b.vy += 190 * dt; b.go(dt)
        for (ex in floatArrayOf(hx - 10, hx + 10)) { val dx = b.x - ex; val dy = b.y - 50; val q = hypot(dx, dy); if (b.vy > 0 && q < 5f && q > 0.1f) { val v = (b.vx * dx + b.vy * dy) / q; if (v < 0) { b.vx -= 1.6f * v * dx / q; b.vy -= 1.6f * v * dy / q } } }
        if (!hit && b.vy > 0 && was <= 50 && b.y > 50 && abs(b.x - hx) < 8.5f) { hit = true; streak++; add(if (streak > 2) 3 else 2, hx, 40f, RED); if (streak == 3) say("On fire", 50f, 80f, RED); burst(hx, 55f, ORANGE); bump = true }
        if ((b.y > 170 || b.x < -15 || b.x > 115) && done <= 0) { if (!hit) streak = 0; done = 0.05f }
    }
    override fun paint(p: Pen) {
        p.rect(0f, 112f, 100f, 38f, 0xFFD98E4F.toInt()); for (i in 0..5) p.line(i * 20f, 112f, i * 26f - 15, 150f, 0x22000000, 0.6f)
        p.rect(hx - 20, 18f, 40f, 30f, WHITE, 2f); p.rect(hx - 8, 30f, 16f, 13f, RED); p.rect(hx - 6.6f, 31.4f, 13.2f, 10.2f, WHITE)
        val front = b.vy > 0 && fly
        fun net() { for (i in 0..4) p.line(hx - 9 + i * 4.5f, 51f, hx - 6 + i * 3f, 64f, 0xCCFFFFFF.toInt(), 0.7f); for (i in 0..2) p.line(hx - 9 + i, 54f + i * 4, hx + 9 - i, 54f + i * 4, 0xCCFFFFFF.toInt(), 0.6f); p.line(hx - 10, 50f, hx + 10, 50f, RED, 1.8f) }
        if (!front) net()
        val s = if (fly) max(0.72f, 1f - t * 0.3f) else 1f
        p.circle(b.x, b.y, b.r * s, ORANGE); p.ring(b.x, b.y, b.r * s, INK, 0.5f); p.line(b.x - b.r * s, b.y, b.x + b.r * s, b.y, INK, 0.5f); p.line(b.x, b.y - b.r * s, b.x, b.y + b.r * s, INK, 0.5f)
        if (front) net()
    }
}

class Goalkeeper : Game(0xFF3FA34D.toInt(), "Drag the gloves to stop the ball.") {
    init { sky = SKY }
    private val balls = ArrayList<Ob>(); private var spawn = 0.6f; private var gx = 50f; private var gy = 100f
    init { lives = 3 }
    override fun step(dt: Float) {
        if (held) { gx += (px - gx) * min(1f, dt * 18); gy += ((py - 4).coerceIn(62f, 140f) - gy) * min(1f, dt * 18) }
        spawn -= dt; if (spawn <= 0) { spawn = (1.5f - score * 0.025f).coerceAtLeast(0.6f); balls.add(Ob(r(35f, 65f), 46f, r(8f, 92f), r(72f, 136f), a = 0f, k = if (chance(0.5f)) 1 else -1)) }
        for (b in balls) if (b.hp > 0) { b.a += dt / (1.35f - min(score, 40) * 0.016f); if (b.a >= 1) { b.hp = 0; val x = b.vx; val y = b.vy; if (abs(x - gx) < 13 && abs(y - gy) < 13) { add(1, x, y); burst(x, y, YELLOW); bump = true } else { say("Goal", x, y, RED); hurt() } } }
        balls.removeAll { it.hp <= 0 }
    }
    override fun paint(p: Pen) {
        p.rect(0f, 0f, 100f, 40f, SKY); for (i in 0..40) p.circle((i * 23.3f) % 100, 24f + i % 5 * 3.4f, 1.6f, BRIGHT[i % 6]); p.rect(0f, 40f, 100f, 5f, NAVY)
        for (i in 0..4) p.rect(0f, 45f + i * 22, 100f, 11f, 0xFF48B357.toInt())
        p.line(3f, 150f, 3f, 56f, WHITE, 3f); p.line(97f, 150f, 97f, 56f, WHITE, 3f); p.line(3f, 56f, 97f, 56f, WHITE, 3f); for (i in 1..9) p.line(3f + i * 9.4f, 58f, 3f + i * 9.4f, 150f, 0x33FFFFFF, 0.4f); for (i in 1..9) p.line(4f, 56f + i * 10, 96f, 56f + i * 10, 0x33FFFFFF, 0.4f)
        for (b in balls) { val e = b.a * b.a * 0.4f + b.a * 0.6f; val bend = sn(b.a * 3.14f) * 12 * b.k; ball(p, b.x + (b.vx - b.x) * e + bend, b.y + (b.vy - b.y) * e, 1.5f + 6.5f * e); p.ring(b.vx, b.vy, 9f * (1.4f - b.a * 0.6f), 0x44FFFFFF, 0.6f) }
        for (s in floatArrayOf(-1f, 1f)) { val x = gx + s * 6; p.rect(x - 5, gy - 2, 10f, 9f, RED, 3f); for (i in 0..3) p.rect(x - 5 + i * 2.5f, gy - 8, 2.2f, 8f, YELLOW, 1.1f); p.rect(x - s * 5 - 1.3f, gy - 3, 2.6f, 6f, YELLOW, 1.3f) }
    }
}

class Cricket : Game(0xFF6CBF6A.toInt(), "Tap as the ball reaches the bat.") {
    init { sky = SKY }
    private var b = 0f; private var wait = 0.8f; private var speed = 1f; private var swing = -1f; private var ball: Ob? = null; private var live = false; private var lane = 0f; private var swung = false
    init { lives = 3 }
    override fun down(x: Float, y: Float) { if (swing < 0) swing = 0f; if (live && !swung) { swung = true; val e = abs(b - 0.9f)
        val runs = when { e < 0.03f -> 6; e < 0.06f -> 4; e < 0.1f -> 2; e < 0.14f -> 1; else -> 0 }
        if (runs > 0) { live = false; wait = 1f; add(runs, 50f, 70f, if (runs == 6) YELLOW else WHITE); if (runs == 6) say("Six!", 50f, 58f, YELLOW); bump = true; burst(50f, 118f, WHITE, 6); val a = r(-1.1f, 1.1f); ball = Ob(50f + lane, 118f, sn(a) * 90, -70f - runs * 12f) } } }
    override fun step(dt: Float) {
        if (swing >= 0) { swing += dt * 4; if (swing > 1.4f) swing = -1f }
        ball?.let { it.go(dt); if (it.y < -10) ball = null }
        if (!live) { wait -= dt; if (wait <= 0) { live = true; b = 0f; swung = false; lane = r(-3f, 3f); speed = r(0.85f, 1.25f) + min(score, 120) * 0.006f } }
        else { b += dt * speed; if (b > 1.06f) { live = false; wait = 0.9f; say("Out", 50f, 70f, RED); burst(50f, 128f, YELLOW, 14); hurt() } }
    }
    override fun paint(p: Pen) {
        p.rect(0f, 0f, 100f, 34f, SKY); for (i in 0..50) p.circle((i * 19.7f) % 100, 22f + i % 4 * 3, 1.4f, BRIGHT[i % 6]); p.poly(0xFFE0C48F.toInt(), 42f, 40f, 58f, 40f, 72f, 150f, 28f, 150f); p.line(32f, 122f, 68f, 122f, WHITE, 0.8f)
        p.rect(46f, 36f, 8f, 12f, BLUE, 3f); p.circle(50f, 33f, 3.4f, SKIN); p.line(50f, 38f, 50f + cs(time * 7) * 7, 34f + sn(time * 7) * 5, SKIN, 1.6f)
        for (i in -1..1) p.rect(50f + i * 3.2f - 0.7f, 126f, 1.4f, 14f, CREAM, 0.6f)
        if (live) { val y = 42 + b * b * 78 + b * 8; val hop = abs(sn(b * 4.6f)) * 7 * (1 - b * 0.6f); p.circle(50 + lane * b, y, 1.2f + b * 1.6f, 0x33000000); p.circle(50 + lane * b, y - hop, 1.3f + b * 2f, RED) }
        ball?.let { p.circle(it.x, it.y, 2.6f, RED) }
        val k = if (swing < 0) -35f else -35f + min(1f, swing) * 130
        p.rect(33f, 112f, 9f, 18f, NAVY, 3f); p.circle(37.5f, 107f, 5f, BLUE); p.circle(38.5f, 108.5f, 3f, SKIN)
        p.turn(k, 40f, 116f) { p.rect(38f, 116f, 3f, 8f, INK, 1f); p.rect(36.6f, 123f, 6f, 21f, 0xFFE8B56B.toInt(), 1.6f) }
        p.rect(16f, 144f, 68f, 3f, 0x33000000, 1.5f); p.rect(16f + 68 * 0.76f, 144f, 68 * 0.26f, 3f, GREEN, 1.5f); p.rect(16f + 68 * 0.87f, 144f, 68 * 0.06f, 3f, YELLOW); if (live) p.rect(15f + 68 * min(1f, b), 142.5f, 1.6f, 6f, INK, 0.8f)
    }
}

class Bowling : Game(0xFF3B2A5C.toInt(), "Swipe up to roll the ball.") {
    private var b = Ob(50f, 132f, r = 6f); private var roll = false; private val pins = ArrayList<Ob>(); private var frame = 1; private var ball = 1; private var wait = 0f; private var down0 = 0; private var curve = 0f
    init { rack() }
    private fun rack() { pins.clear(); for (r in 0..3) for (i in 0..r) pins.add(Ob(50f + (i - r / 2f) * 10, 40f - r * 7.5f, r = 2.7f)); down0 = 0 }
    override fun move(x: Float, y: Float) { if (!roll && y > 110) b.x = x.coerceIn(28f, 72f) }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { if (!roll && wait <= 0 && dy < -10) { roll = true; b.vy = -(55f + min(60f, -dy) * 0.8f); b.vx = (dx / -dy * 45).coerceIn(-28f, 28f); curve = -b.vx * 0.25f } }
    override fun step(dt: Float) {
        if (wait > 0) { wait -= dt; if (wait <= 0) next() ; return }
        if (!roll) return
        b.vx += curve * dt; b.go(dt)
        if (b.x < 22 || b.x > 78) { b.x = if (b.x < 50) 18f else 82f; b.vx = 0f; curve = 0f }
        for (q in pins) { if (q.hp > 0 && q.k == 0 && hypot(q.x - b.x, q.y - b.y) < b.r + q.r) knock(q, q.x - b.x, 1f)
            if (q.k == 1) { q.go(dt); q.a += dt * 600; q.vx *= 1 - dt * 1.5f; q.vy *= 1 - dt * 1.5f; for (o in pins) if (o.k == 0 && hypot(o.x - q.x, o.y - q.y) < 6.2f && hypot(q.vx, q.vy) > 8) knock(o, o.x - q.x, 0.7f) } }
        if (b.y < -14) { roll = false; wait = 1f; val n = pins.count { it.k == 1 } - down0; down0 += n; if (down0 == 10 && ball == 1) { add(20, 50f, 70f, YELLOW); say("Strike!", 50f, 84f, YELLOW) } else if (down0 == 10) { add(n + 5, 50f, 70f, YELLOW); say("Spare!", 50f, 84f, YELLOW) } else { if (n > 0) add(n, 50f, 70f) else say("Gutter", 50f, 70f, RED) } }
    }
    private fun knock(q: Ob, dx: Float, f: Float) { q.k = 1; q.vx = dx * 7 + r(-12f, 12f); q.vy = b.vy * 0.38f * f + r(-10f, 4f); bump = true }
    private fun next() { b = Ob(50f, 132f, r = 6f); pins.removeAll { it.k == 1 }; if (ball == 2 || pins.isEmpty()) { ball = 1; frame++; rack(); if (frame > 6) { frame = 6; over = true } } else ball = 2 }
    override fun paint(p: Pen) {
        p.rect(14f, -60f, 72f, 270f, 0xFF241A3C.toInt()); p.rect(22f, -60f, 56f, 270f, 0xFFE9B872.toInt()); for (i in 1..6) p.line(22f + i * 8, -60f, 22f + i * 8, 210f, 0x22000000, 0.4f); for (i in -2..2) p.poly(BROWN, 50f + i * 8 - 1.5f, 100f + abs(i) * 4, 50f + i * 8 + 1.5f, 100f + abs(i) * 4, 50f + i * 8, 95f + abs(i) * 4)
        for (q in pins.reversed()) p.turn(q.a, q.x, q.y) { p.rect(q.x - 2.4f, q.y - 3, 4.8f, 7f, WHITE, 2.2f); p.circle(q.x, q.y - 4.6f, 1.9f, WHITE); p.rect(q.x - 1.6f, q.y - 3.2f, 3.2f, 1f, RED) }
        p.circle(b.x, b.y, b.r, BLUE); for (i in 0..2) p.circle(b.x - 1.5f + i * 1.5f, b.y - 1.5f - i % 2 * 1.4f, 0.8f, INK)
        p.text("Frame $frame of 6 · ball $ball", 50f, 146f, 4.4f, INK)
    }
}

class MiniGolf : Game(0xFF2F8F4E.toInt(), "Pull back and let go to putt.") {
    private var b = Ob(50f, 125f, r = 2.4f); private var hx = 50f; private var hy = 25f; private val walls = ArrayList<FloatArray>(); private var strokes = 0; private var hole = 0; private var ax = 0f; private var ay = 0f; private var aim = false
    init { left = 90f; layout() }
    private fun layout() { hole++; strokes = 0; b = Ob(r(25f, 75f), 125f, r = 2.4f); hx = r(18f, 82f); hy = r(18f, 34f); walls.clear(); repeat(min(1 + hole, 5)) { i -> val w = r(22f, 44f); val x = if (i % 2 == 0) r(6f, 30f) else r(94f - w - 24, 94f - w); walls.add(floatArrayOf(x, 46f + i * 15f, w, 4f)) } }
    private val still get() = hypot(b.vx, b.vy) < 1.5f
    private var fx = 0f; private var fy = 0f
    override fun down(x: Float, y: Float) { aim = still; fx = x; fy = y; ax = 0f; ay = 0f }
    override fun move(x: Float, y: Float) { ax = x - fx; ay = y - fy }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { if (aim && hypot(dx, dy) > 4) { val k = min(40f, hypot(dx, dy)) / hypot(dx, dy) * 3.6f; b.vx = -dx * k; b.vy = -dy * k; strokes++ }; aim = false }
    override fun step(dt: Float) {
        repeat(4) { val q = dt / 4
            b.x += b.vx * q; if (b.x < 5 + b.r) { b.x = 5 + b.r; b.vx = -b.vx * 0.8f }; if (b.x > 95 - b.r) { b.x = 95 - b.r; b.vx = -b.vx * 0.8f }; for (w in walls) if (inside(w)) { b.x -= b.vx * q * 1.5f; b.vx = -b.vx * 0.8f }
            b.y += b.vy * q; if (b.y < 8 + b.r) { b.y = 8 + b.r; b.vy = -b.vy * 0.8f }; if (b.y > 144 - b.r) { b.y = 144 - b.r; b.vy = -b.vy * 0.8f }; for (w in walls) if (inside(w)) { b.y -= b.vy * q * 1.5f; b.vy = -b.vy * 0.8f }
            val f = 1 - q * 1.1f; b.vx *= f; b.vy *= f }
        if (still) { b.vx = 0f; b.vy = 0f }
        if (hypot(b.x - hx, b.y - hy) < 3.6f && hypot(b.vx, b.vy) < 95) { val n = max(1, 6 - strokes); add(n, hx, hy - 8, YELLOW); if (strokes == 1) say("Hole in one", 50f, 75f, YELLOW); burst(hx, hy, YELLOW); bump = true; left += 8; layout() }
    }
    private fun inside(w: FloatArray) = b.x > w[0] - b.r && b.x < w[0] + w[2] + b.r && b.y > w[1] - b.r && b.y < w[1] + w[3] + b.r
    override fun paint(p: Pen) {
        p.rect(2f, 5f, 96f, 142f, 0xFF8A5A3B.toInt(), 4f); p.rect(5f, 8f, 90f, 136f, 0xFF59C173.toInt(), 2f); for (i in 0..5) p.rect(5f, 8f + i * 23, 90f, 11.5f, 0xFF63CC7E.toInt())
        p.circle(hx, hy, 3.6f, INK); p.line(hx, hy, hx, hy - 15, WHITE, 0.8f); p.poly(RED, hx, hy - 15, hx + 8, hy - 12.5f, hx, hy - 10)
        for (w in walls) { p.rect(w[0], w[1], w[2], w[3], BROWN, 1.2f); p.rect(w[0], w[1], w[2], 1.4f, 0xFFB07B52.toInt(), 0.7f) }
        if (aim && held) { val l = hypot(ax, ay); if (l > 1) { val k = min(40f, l) / l; for (i in 1..6) p.circle(b.x - ax * k * i / 4.5f, b.y - ay * k * i / 4.5f, 0.9f, WHITE) } }
        p.circle(b.x, b.y + 0.7f, b.r, 0x33000000); p.circle(b.x, b.y, b.r, WHITE)
        p.text("Hole $hole · $strokes", 50f, 139f, 4.4f, WHITE)
    }
}

class AirHockey : Game(0xFFF2F5FA.toInt(), "Drag your mallet. First to seven.") {
    private var me = Ob(50f, 125f, r = 7f); private var ai = Ob(50f, 25f, r = 7f); private var puck = Ob(50f, 90f, r = 4.5f); private var foe = 0; private var wait = 0f
    override fun step(dt: Float) {
        val ox = me.x; val oy = me.y
        if (held) { me.x += (px.coerceIn(8f, 92f) - me.x) * min(1f, dt * 22); me.y += ((py - 3).coerceIn(82f, 141f) - me.y) * min(1f, dt * 22) }
        me.vx = (me.x - ox) / max(dt, 0.001f); me.vy = (me.y - oy) / max(dt, 0.001f)
        val s = (34f + score * 5) * dt; val tx = if (puck.y < 78) puck.x else 50 + (puck.x - 50) * 0.5f; val ty = if (puck.y < 72 && puck.vy < 25) puck.y - 3 else 22f
        val px0 = ai.x; val py0 = ai.y; ai.x += (tx - ai.x).coerceIn(-s, s); ai.y += (ty - ai.y).coerceIn(-s, s).coerceIn(9f - ai.y, 66f - ai.y); ai.vx = (ai.x - px0) / max(dt, 0.001f); ai.vy = (ai.y - py0) / max(dt, 0.001f)
        if (wait > 0) { wait -= dt; return }
        repeat(3) {
            puck.go(dt / 3)
            if (puck.x < 4 + puck.r) { puck.x = 4 + puck.r; puck.vx = abs(puck.vx) * 0.95f }; if (puck.x > 96 - puck.r) { puck.x = 96 - puck.r; puck.vx = -abs(puck.vx) * 0.95f }
            val mouth = abs(puck.x - 50) < 17
            if (puck.y < 4 + puck.r && !mouth) { puck.y = 4 + puck.r; puck.vy = abs(puck.vy) * 0.95f }; if (puck.y > 146 - puck.r && !mouth) { puck.y = 146 - puck.r; puck.vy = -abs(puck.vy) * 0.95f }
            for (m in arrayOf(me, ai)) { val dx = puck.x - m.x; val dy = puck.y - m.y; val d = hypot(dx, dy); if (d < m.r + puck.r && d > 0.01f) { val nx = dx / d; val ny = dy / d; puck.x = m.x + nx * (m.r + puck.r); puck.y = m.y + ny * (m.r + puck.r); val rv = (puck.vx - m.vx) * nx + (puck.vy - m.vy) * ny; if (rv < 0) { puck.vx -= 1.8f * rv * nx; puck.vy -= 1.8f * rv * ny; bump = m === me } } }
        }
        val v = hypot(puck.vx, puck.vy); if (v > 190) { puck.vx *= 190 / v; puck.vy *= 190 / v }; puck.vx *= 1 - dt * 0.25f; puck.vy *= 1 - dt * 0.25f
        if (puck.y in 70f..80f && v < 2) puck.vy = if (puck.y < 75) -8f else 8f
        if (puck.y < -5) goal(true) else if (puck.y > 155) goal(false)
        if (puck.x.isNaN() || puck.x < -20 || puck.x > 120) puck = Ob(50f, 75f, r = 4.5f)
    }
    private fun goal(mine: Boolean) { burst(50f, if (mine) 8f else 142f, YELLOW, 20); if (mine) add(1, 50f, 40f, BLUE) else { foe++; shake = 0.7f }; wait = 0.8f; puck = Ob(50f, if (mine) 60f else 92f, r = 4.5f); if (score >= 7 || foe >= 7) { over = true; verdict = if (score >= 7) "You win" else "You lose" } }
    override fun paint(p: Pen) {
        p.rect(2f, 2f, 96f, 146f, NAVY, 6f); p.rect(4f, 4f, 92f, 142f, WHITE, 4f); p.rect(33f, 2f, 34f, 2.4f, RED); p.rect(33f, 145.6f, 34f, 2.4f, BLUE); p.line(4f, 75f, 96f, 75f, 0x66F0473E, 1f); p.ring(50f, 75f, 14f, 0x66F0473E, 1f); p.ring(50f, 4f, 22f, 0x33F0473E, 1f); p.ring(50f, 146f, 22f, 0x333D6BFF, 1f)
        p.text("$foe", 90f, 67f, 9f, 0x88F0473E.toInt()); p.text("$score", 90f, 84f, 9f, 0x883D6BFF.toInt())
        p.circle(puck.x, puck.y, puck.r, INK); p.ring(puck.x, puck.y, puck.r * 0.6f, GREY, 0.6f)
        p.circle(ai.x, ai.y, 7f, RED); p.circle(ai.x, ai.y, 3f, 0xFFB32F28.toInt()); p.circle(me.x, me.y, 7f, BLUE); p.circle(me.x, me.y, 3f, 0xFF2A4CC0.toInt())
    }
}

class TableTennis : Game(0xFF2A3B63.toInt(), "Drag the bat and keep the rally going.") {
    private var x = 50f; private var ax = 50f; private var b = Ob(50f, 75f, 18f, 55f, 2.4f)
    init { lives = 3 }
    override fun step(dt: Float) {
        if (held) x += (px.coerceIn(10f, 90f) - x) * min(1f, dt * 18)
        ax += (b.x - ax).coerceIn(-(45f + score) * dt, (45f + score) * dt)
        b.go(dt); if (b.x < 12 && b.vx < 0 || b.x > 88 && b.vx > 0) b.vx = -b.vx
        if (b.vy > 0 && b.y in 127f..133f && abs(b.x - x) < 11) { hit(x); b.vy = -(58f + score * 2.2f).coerceAtMost(150f); add(1, b.x, 118f); bump = true }
        if (b.vy < 0 && b.y in 15f..22f && abs(b.x - ax) < 10) { b.vy = (58f + score * 2.2f).coerceAtMost(150f); b.vx = (b.x - ax) * 3 + r(-30f, 30f) }
        if (b.y < 2) { add(3, 50f, 30f, YELLOW); say("Winner", 50f, 60f, YELLOW); serve(1f) } else if (b.y > 150) { hurt(); serve(-1f) }
    }
    private fun hit(at: Float) { b.vx = ((b.x - at) * 4.5f).coerceIn(-60f, 60f) }
    private fun serve(d: Float) { b = Ob(50f, 75f, r(-25f, 25f), 52f * d, 2.4f) }
    override fun paint(p: Pen) {
        p.rect(8f, 10f, 84f, 130f, 0xFF1F7A5C.toInt(), 1f); p.rect(8f, 10f, 84f, 1.4f, WHITE); p.rect(8f, 138.6f, 84f, 1.4f, WHITE); p.rect(8f, 10f, 1.4f, 130f, WHITE); p.rect(90.6f, 10f, 1.4f, 130f, WHITE); p.line(50f, 10f, 50f, 140f, 0x55FFFFFF, 0.6f); p.line(4f, 75f, 96f, 75f, 0xDDFFFFFF.toInt(), 1.6f)
        for (i in 0..1) { val bx = if (i == 0) x else ax; val by = if (i == 0) 131f else 18f; p.rect(bx - 10, by - 2, 20f, 5f, if (i == 0) RED else INK, 2.5f); p.rect(bx - 1.4f, if (i == 0) by + 3 else by - 8, 2.8f, 6f, BROWN, 1f) }
        p.circle(b.x + 1, b.y + 2, b.r, 0x33000000); p.circle(b.x, b.y, b.r, WHITE)
    }
}

class Boxing : Game(0xFF5A1F2B.toInt(), "Punch the glowing bat. Duck the red ones.") {
    init { ground = 0xFF3A141C.toInt() }
    private var bat = 0; private var bad = false; private var t = 0f; private var gap = 0.5f; private var punch = 0f; private var ps = 0
    init { lives = 3 }
    private val spots = arrayOf(26f to 48f, 74f to 48f, 26f to 92f, 74f to 92f)
    override fun down(x: Float, y: Float) { val i = spots.indices.minByOrNull { hypot(spots[it].first - x, spots[it].second - y) }!!; punch = 0.15f; ps = i; if (gap > 0) return
        if (i == bat && !bad) { add(if (t < 0.3f) 2 else 1, spots[i].first, spots[i].second - 16, if (t < 0.3f) YELLOW else WHITE); burst(spots[i].first, spots[i].second, YELLOW); bump = true } else { say(if (bad) "Ouch" else "Missed", 50f, 70f, WHITE); hurt() }; rest() }
    private fun rest() { gap = r(0.15f, 0.5f) }
    override fun step(dt: Float) { punch -= dt; if (gap > 0) { gap -= dt; if (gap <= 0) { bat = ri(4); bad = chance(0.22f); t = 0f } } else { t += dt; if (t > (1.1f - score * 0.011f).coerceAtLeast(0.48f)) { if (!bad) { say("Slow", 50f, 70f); hurt() } else add(1, 50f, 70f); rest() } } }
    override fun paint(p: Pen) {
        p.rect(0f, 118f, 100f, 32f, 0xFF3A141C.toInt()); for (i in 0..2) p.line(0f, 18f + i * 8, 100f, 18f + i * 8, intArrayOf(RED, WHITE, BLUE)[i], 1.4f)
        p.rect(30f, 62f, 40f, 60f, TEAL, 10f); p.circle(50f, 46f, 13f, SKIN); p.rect(38f, 33f, 24f, 9f, INK, 4f); p.circle(45f, 47f, 1.6f, INK); p.circle(55f, 47f, 1.6f, INK); p.line(45f, 53f, 55f, 53f, INK, 1.2f)
        for ((i, s) in spots.withIndex()) { val on = gap <= 0 && i == bat; val hitNow = punch > 0 && ps == i; p.circle(s.first, s.second, if (hitNow) 11f else 13f, if (!on) 0xFF7A3340.toInt() else if (bad) RED else YELLOW); p.ring(s.first, s.second, 8f, if (on) INK else 0x55FFFFFF, 1.4f); if (on && bad) { p.line(s.first - 4, s.second - 4, s.first + 4, s.second + 4, WHITE, 2f); p.line(s.first + 4, s.second - 4, s.first - 4, s.second + 4, WHITE, 2f) } }
        for (i in 0..1) { val go = punch > 0 && ps % 2 == i; val bx = 30f + i * 40; val s = if (go) spots[ps] else (bx to 136f); p.circle(s.first, s.second, 11f, RED); p.circle(s.first + (if (i == 0) 6 else -6), s.second - 3, 4.5f, 0xFFC93530.toInt()); p.rect(s.first - 7, s.second + 8, 14f, 6f, WHITE, 2f) }
    }
}

class Darts : Game(0xFF2C3E36.toInt(), "Tap once to stop the line, once to throw.") {
    private var stage = 0; private var x = 50f; private var y = 62f; private val stuck = ArrayList<Ob>(); private var n = 9; private var pause = 0f
    override fun down(x: Float, y: Float) { if (pause > 0) return; if (stage == 0) stage = 1 else { val d = hypot(this.x - 50, this.y - 62); val v = when { d < 3.2f -> 50; d < 7 -> 25; d > 40 -> 0; else -> { val a = (Math.toDegrees(kotlin.math.atan2((this.y - 62).toDouble(), (this.x - 50).toDouble())) + 360 + 99) % 360; val s = NUM[(a / 18).toInt() % 20]; s * (if (d in 22f..25.5f) 3 else if (d in 36.5f..40f) 2 else 1) } }
        stuck.add(Ob(this.x, this.y)); add(v, this.x, this.y - 6, YELLOW); if (v == 50) say("Bullseye", 50f, 115f, YELLOW); bump = true; n--; stage = 0; pause = 0.6f } }
    override fun step(dt: Float) { if (pause > 0) { pause -= dt; if (pause <= 0) { if (n % 3 == 0) stuck.clear(); if (n == 0) over = true }; return }; val s = 2.1f + (9 - n) * 0.16f; if (stage == 0) x = 50 + sn(time * s) * 44 else y = 62 + sn(time * s * 1.15f) * 44 }
    override fun paint(p: Pen) {
        p.circle(50f, 62f, 47f, INK)
        for (i in 0..19) { val a = -99f + i * 18; val c = if (i % 2 == 0) INK else CREAM; val b = if (i % 2 == 0) RED else GREEN; p.arc(50f, 62f, 30f, a, 18f, c, 20f); p.arc(50f, 62f, 38.2f, a, 18f, b, 3.4f); p.arc(50f, 62f, 23.8f, a, 18f, b, 3.4f); p.arc(50f, 62f, 14.6f, a, 18f, c, 15f); val q = (a + 9) * 0.01745f; p.text("${NUM[i]}", 50 + cs(q) * 43.6f, 62 + sn(q) * 43.6f, 4.6f, WHITE) }
        p.circle(50f, 62f, 7f, GREEN); p.circle(50f, 62f, 3.2f, RED)
        for (d in stuck) { p.line(d.x, d.y, d.x + 4, d.y + 8, GREY, 1.1f); p.poly(BLUE, d.x + 3, d.y + 7, d.x + 8, d.y + 8, d.x + 5, d.y + 13) }
        if (pause <= 0) { p.line(x, 12f, x, 112f, 0xCCFFC93C.toInt(), 0.7f); if (stage == 1) p.line(2f, y, 98f, y, 0xCCFFC93C.toInt(), 0.7f) }
        for (i in 0 until n) { p.poly(BLUE, 14f + i * 9, 130f, 17f + i * 9, 128f, 20f + i * 9, 130f, 17f + i * 9, 136f); p.line(17f + i * 9, 134f, 17f + i * 9, 144f, GREY, 1f) }
    }
    private companion object { val NUM = intArrayOf(20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5) }
}

class SkiRun : Game(0xFFF4F8FF.toInt(), "Drag left and right through the gates.") {
    private var x = 50f; private var lean = 0f; private val gates = ArrayList<Ob>(); private val trees = ArrayList<Ob>(); private var spawn = 0f; private var tree = 0f; private var gate = 50f; private val trail = ArrayList<Ob>()
    init { lives = 3 }
    override fun step(dt: Float) {
        val v = (48f + time * 0.7f).coerceAtMost(105f); val o = x
        if (held) x += (px.coerceIn(5f, 95f) - x) * min(1f, dt * 7); lean += ((x - o) / max(dt, 0.001f) * 0.4f - lean) * min(1f, dt * 8)
        spawn -= dt; if (spawn <= 0) { spawn = 62 / v; gate = (gate + r(-30f, 30f)).coerceIn(20f, 80f); gates.add(Ob(gate, 160f, r = 10f, k = gates.size % 2)) }
        tree -= dt; if (tree <= 0) { tree = 22 / v; val tx = r(3f, 97f); if (abs(tx - gate) > 18) trees.add(Ob(tx, 168f, r = 3.2f)) }
        for (g in gates) { val was = g.y; g.y -= v * dt; if (was > 45 && g.y <= 45) if (abs(g.x - x) < g.r) { add(1, x, 34f, BLUE); g.hp = 2 } else { g.hp = 0; hurt() } }
        for (t in trees) { t.y -= v * dt; if (t.hp > 0 && abs(t.y - 47) < 4 && abs(t.x - x) < 5) { t.hp = 0; burst(x, 45f, GREEN); hurt() } }
        trail.add(Ob(x, 45f)); for (t in trail) t.y -= v * dt; trail.removeAll { it.y < -5 }; gates.removeAll { it.y < -10 }; trees.removeAll { it.y < -16 }
    }
    override fun paint(p: Pen) {
        for (i in 1 until trail.size) { val a = trail[i - 1]; val b = trail[i]; p.line(a.x - 1.5f, a.y, b.x - 1.5f, b.y, 0xFFD5E2F5.toInt(), 0.9f); p.line(a.x + 1.5f, a.y, b.x + 1.5f, b.y, 0xFFD5E2F5.toInt(), 0.9f) }
        for (g in gates) { val c = if (g.hp == 2) GREEN else if (g.hp == 0) GREY else if (g.k == 0) RED else BLUE; for (s in floatArrayOf(-1f, 1f)) { p.line(g.x + s * g.r, g.y, g.x + s * g.r, g.y - 11, c, 1.1f); p.poly(c, g.x + s * g.r, g.y - 11, g.x + s * g.r - s * 6, g.y - 8.5f, g.x + s * g.r, g.y - 6) } }
        p.turn(-lean, x, 45f) { p.line(x - 2, 40f, x - 2, 53f, ORANGE, 1.2f); p.line(x + 2, 40f, x + 2, 53f, ORANGE, 1.2f); p.rect(x - 3.2f, 39f, 6.4f, 8f, PURPLE, 2.5f); p.circle(x, 36.5f, 2.9f, SKIN); p.rect(x - 3, 33.4f, 6f, 2.6f, RED, 1.3f); p.line(x - 4, 42f, x - 8, 47f, INK, 0.7f); p.line(x + 4, 42f, x + 8, 47f, INK, 0.7f) }
        for (t in trees) { p.rect(t.x - 0.9f, t.y - 1, 1.8f, 4f, BROWN); p.poly(0xFF2C7A55.toInt(), t.x - 5, t.y, t.x + 5, t.y, t.x, t.y - 8); p.poly(0xFF37936A.toInt(), t.x - 4, t.y - 5, t.x + 4, t.y - 5, t.x, t.y - 12) }
    }
}
