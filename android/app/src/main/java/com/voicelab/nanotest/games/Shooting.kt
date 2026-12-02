package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

private fun stars(p: Pen, t: Float) { for (i in 0..30) { val y = ((i * 37.7f + t * (6 + i % 3 * 6)) % 150); p.circle((i * 61.3f) % 100, y, 0.35f + i % 3 * 0.2f, 0x99FFFFFF.toInt()) } }

class StarBlaster : Game(0xFF111830.toInt(), "Drag to fly. The guns fire by themselves.") {
    private val shots = ArrayList<Ob>(); private val foes = ArrayList<Ob>(); private val fire = ArrayList<Ob>(); private val gifts = ArrayList<Ob>()
    private var x = 50f; private var gun = 0f; private var spawn = 0f; private var power = 0f
    init { lives = 3 }
    override fun step(dt: Float) {
        if (held) x += (px.coerceIn(6f, 94f) - x) * (dt * 14).coerceAtMost(1f)
        power -= dt; gun -= dt
        if (gun <= 0) { gun = 0.2f; shots.add(Ob(x, 126f, 0f, -120f, 1.4f)); if (power > 0) { shots.add(Ob(x - 4, 128f, -18f, -115f, 1.4f)); shots.add(Ob(x + 4, 128f, 18f, -115f, 1.4f)) } }
        spawn -= dt
        if (spawn <= 0) { spawn = (0.95f - time * 0.008f).coerceAtLeast(0.32f); val big = chance(0.15f); foes.add(Ob(r(8f, 92f), -8f, r(-9f, 9f), r(20f, 30f) + time * 0.25f, if (big) 7f else 4.6f, if (big) 1 else 0, if (big) PURPLE else BRIGHT[ri(4)], if (big) 5 else 1, r(0f, 6f))) }
        for (f in foes) { f.go(dt); if (f.x < 5 || f.x > 95) f.vx = -f.vx; if (f.y in 5f..80f && chance(dt * (0.12f + f.k * 0.5f))) fire.add(Ob(f.x, f.y + f.r, 0f, 55f, 1.6f, c = ORANGE)) }
        for (s in shots) { s.go(dt); for (f in foes) if (f.hp > 0 && s.hp > 0 && s.hits(f)) { s.hp = 0; if (--f.hp == 0) { add(if (f.k == 1) 5 else 1, f.x, f.y); burst(f.x, f.y, f.c); if (chance(0.08f)) gifts.add(Ob(f.x, f.y, 0f, 28f, 3.4f)) } } }
        val me = Ob(x, 131f, r = 4.5f)
        for (f in foes) if (f.hp > 0 && (f.hits(me) || f.y > 152)) { f.hp = 0; burst(f.x, f.y.coerceAtMost(140f), RED); hurt() }
        for (f in fire) { f.go(dt); if (f.hp > 0 && f.hits(me)) { f.hp = 0; burst(x, 131f, YELLOW); hurt() } }
        for (g in gifts) { g.go(dt); if (g.hits(me)) { g.hp = 0; power = 7f; say("Triple!", x, 118f, YELLOW) } }
        shots.removeAll { it.hp <= 0 || it.y < -4 }; foes.removeAll { it.hp <= 0 }; fire.removeAll { it.hp <= 0 || it.y > 155 }; gifts.removeAll { it.hp <= 0 || it.y > 155 }
    }
    override fun paint(p: Pen) {
        stars(p, time)
        for (s in shots) p.rect(s.x - 0.7f, s.y - 3, 1.4f, 5f, YELLOW, 0.7f)
        for (f in fire) p.circle(f.x, f.y, f.r, f.c)
        for (g in gifts) { p.circle(g.x, g.y, g.r, YELLOW); p.text("3", g.x, g.y, 5f, INK) }
        for (f in foes) { p.poly(f.c, f.x - f.r, f.y - f.r * 0.7f, f.x + f.r, f.y - f.r * 0.7f, f.x, f.y + f.r); p.circle(f.x, f.y - f.r * 0.25f, f.r * 0.35f, WHITE); p.circle(f.x, f.y - f.r * 0.2f, f.r * 0.17f, INK) }
        p.poly(ORANGE, x - 2, 135f, x + 2, 135f, x, 139f + sn(time * 30) * 1.5f)
        p.poly(WHITE, x, 123f, x + 6, 136f, x - 6, 136f); p.poly(RED, x - 6, 136f, x - 2.5f, 130f, x - 2.5f, 136f); p.poly(RED, x + 6, 136f, x + 2.5f, 130f, x + 2.5f, 136f); p.circle(x, 130f, 1.7f, BLUE)
    }
}

class Invaders : Game(0xFF0E1522.toInt(), "Drag to move, the cannon fires by itself.") {
    private val foes = ArrayList<Ob>(); private val shots = ArrayList<Ob>(); private val bombs = ArrayList<Ob>()
    private var x = 50f; private var dir = 1f; private var gun = 0f; private var wave = 0
    private val shield = IntArray(4) { 6 }
    init { lives = 3; newWave() }
    private fun newWave() { foes.clear(); wave++; for (r in 0..4) for (c in 0..6) foes.add(Ob(14f + c * 12, 18f + r * 10, r = 4f, k = 5 - r, c = BRIGHT[r])) ; shield.fill(6); dir = 1f }
    override fun step(dt: Float) {
        if (held) x += (px.coerceIn(6f, 94f) - x) * (dt * 12).coerceAtMost(1f)
        val v = (5f + wave * 2 + (35 - foes.size) * 0.7f) * dir
        var edge = false
        for (f in foes) { f.x += v * dt; if (f.x < 6 && dir < 0 || f.x > 94 && dir > 0) edge = true }
        if (edge) { dir = -dir; for (f in foes) f.y += 3.5f }
        gun -= dt; if (gun <= 0) { gun = 0.42f; shots.add(Ob(x, 130f, 0f, -110f, 1f)) }
        if (foes.isNotEmpty() && chance(dt * (0.8f + wave * 0.2f))) foes[ri(foes.size)].let { bombs.add(Ob(it.x, it.y + 4, 0f, 38f + wave * 3, 1.5f)) }
        fun block(o: Ob) { for (i in 0..3) if (shield[i] > 0 && o.y in 112f..119f && abs(o.x - (14 + i * 24)) < 7) { shield[i]--; o.hp = 0 } }
        for (s in shots) { s.go(dt); block(s); for (f in foes) if (s.hp > 0 && f.hp > 0 && s.hits(f)) { s.hp = 0; f.hp = 0; add(f.k, f.x, f.y, f.c); burst(f.x, f.y, f.c, 8) } }
        for (b in bombs) { b.go(dt); block(b); if (b.hp > 0 && abs(b.x - x) < 6 && b.y in 130f..137f) { b.hp = 0; burst(x, 133f, YELLOW); hurt() } }
        shots.removeAll { it.hp <= 0 || it.y < 0 }; bombs.removeAll { it.hp <= 0 || it.y > 150 }; foes.removeAll { it.hp <= 0 }
        if (foes.any { it.y > 108 }) over = true
        if (foes.isEmpty()) { say("Wave ${wave + 1}", 50f, 70f, YELLOW); newWave() }
    }
    override fun paint(p: Pen) {
        stars(p, 0f)
        val leg = if ((time * 2).toInt() % 2 == 0) 1f else -1f
        for (f in foes) { p.rect(f.x - 3.6f, f.y - 2.6f, 7.2f, 5f, f.c, 1.6f); p.rect(f.x - 3.6f, f.y + 2, 1.6f, 2 + leg, f.c, 0.6f); p.rect(f.x + 2, f.y + 2, 1.6f, 2 - leg, f.c, 0.6f); p.circle(f.x - 1.4f, f.y - 0.4f, 0.9f, INK); p.circle(f.x + 1.4f, f.y - 0.4f, 0.9f, INK) }
        for (i in 0..3) if (shield[i] > 0) p.rect(7f + i * 24, 112f + (6 - shield[i]), 14f, 1.2f * shield[i], GREEN, 1.5f)
        for (s in shots) p.rect(s.x - 0.6f, s.y - 3, 1.2f, 5f, WHITE, 0.6f)
        for (b in bombs) p.rect(b.x - 0.8f, b.y - 2, 1.6f, 4f, RED, 0.8f)
        p.rect(x - 6, 133f, 12f, 5f, TEAL, 1.5f); p.rect(x - 1.2f, 128f, 2.4f, 6f, TEAL, 1f)
        p.rect(0f, 141f, 100f, 1f, GREEN)
    }
}

class RockStorm : Game(0xFF15122B.toInt(), "Tap where you want to shoot.") {
    private val rocks = ArrayList<Ob>(); private val shots = ArrayList<Ob>(); private var ang = -1.57f; private var spawn = 0f; private var cool = 0f
    init { lives = 3 }
    override fun down(x: Float, y: Float) { ang = atan2(y - 78, x - 50); if (cool <= 0 && shots.size < 8) { cool = 0.12f; shots.add(Ob(50f + cs(ang) * 7, 78f + sn(ang) * 7, cs(ang) * 115, sn(ang) * 115, 1.5f)) } }
    override fun step(dt: Float) {
        cool -= dt; spawn -= dt
        if (spawn <= 0) { spawn = (1.3f - time * 0.011f).coerceAtLeast(0.45f); val a = r(0f, 6.28f); val s = 15f + time * 0.18f; val size = 4f + ri(3) * 2; rocks.add(Ob(50 + cs(a) * 95, 78 + sn(a) * 95, -cs(a) * s, -sn(a) * s, size, size.toInt() / 2, intArrayOf(GREY, BROWN, 0xFFA08FB8.toInt())[ri(3)], a = r(0f, 6f))) }
        val born = ArrayList<Ob>()
        for (k in rocks) { k.go(dt); k.a += dt; if (hypot(k.x - 50, k.y - 78) < k.r + 5) { k.hp = 0; burst(50f, 78f, RED, 18); hurt() } }
        for (s in shots) { s.go(dt); for (k in rocks) if (k.hp > 0 && s.hp > 0 && s.hits(k)) { s.hp = 0; k.hp = 0; add(1, k.x, k.y); burst(k.x, k.y, k.c); if (k.r > 5) repeat(2) { i -> val b = atan2(k.vy, k.vx) + (if (i == 0) 0.5f else -0.5f); val v = hypot(k.vx, k.vy) * 1.1f; val nx = k.x + cs(b + 1.57f) * 3; val ny = k.y + sn(b + 1.57f) * 3; val d = hypot(50 - nx, 78 - ny).coerceAtLeast(1f); born.add(Ob(nx, ny, (50 - nx) / d * v + cs(b) * 4, (78 - ny) / d * v + sn(b) * 4, k.r - 2, c = k.c)) } } }
        rocks.addAll(born)
        rocks.removeAll { it.hp <= 0 || abs(it.x - 50) > 130 || abs(it.y - 78) > 140 }; shots.removeAll { it.hp <= 0 || it.x < -5 || it.x > 105 || it.y < -5 || it.y > 155 }
    }
    override fun paint(p: Pen) {
        stars(p, 0f); p.ring(50f, 78f, 11f, 0x443D6BFF, 0.6f)
        for (k in rocks) { p.circle(k.x, k.y, k.r, k.c); p.circle(k.x + cs(k.a) * k.r * 0.4f, k.y + sn(k.a) * k.r * 0.4f, k.r * 0.25f, 0x33000000); p.circle(k.x - cs(k.a) * k.r * 0.45f, k.y - sn(k.a) * k.r * 0.3f, k.r * 0.18f, 0x33000000) }
        for (s in shots) p.circle(s.x, s.y, s.r, YELLOW)
        p.turn(ang * 57.2958f, 50f, 78f) { p.rect(50f, 76.2f, 9f, 3.6f, WHITE, 1f) }
        p.circle(50f, 78f, 5f, BLUE); p.circle(50f, 78f, 2.2f, WHITE)
    }
}

class DuckShoot : Game(SKY, "Tap the ducks. Let five go and it ends.") {
    init { ground = 0xFF4CAF5A.toInt() }
    private val ducks = ArrayList<Ob>(); private var spawn = 0f
    init { lives = 5 }
    override fun down(x: Float, y: Float) {
        val d = ducks.filter { it.hp > 0 }.minByOrNull { hypot(it.x - x, it.y - y) }
        if (d != null && hypot(d.x - x, d.y - y) < 10) { d.hp = 0; d.vx = 0f; d.vy = -12f; add(if (d.k == 1) 5 else 1, d.x, d.y, if (d.k == 1) YELLOW else WHITE); burst(d.x, d.y, WHITE, 8); bump = true } else burst(x, y, 0x66FFFFFF, 4, 15f)
    }
    override fun step(dt: Float) {
        spawn -= dt
        if (spawn <= 0) { spawn = (1.25f - time * 0.01f).coerceAtLeast(0.5f); val l = chance(0.5f); val gold = chance(0.1f); val v = r(20f, 32f) + time * 0.3f; ducks.add(Ob(if (l) -8f else 108f, r(20f, 95f), if (l) v * (if (gold) 1.5f else 1f) else -v * (if (gold) 1.5f else 1f), r(-6f, 6f), 5f, if (gold) 1 else 0, if (gold) YELLOW else intArrayOf(BROWN, TEAL, PURPLE)[ri(3)], a = r(0f, 6f))) }
        for (d in ducks) { d.a += dt; d.go(dt); if (d.hp <= 0) d.vy += 110 * dt else { d.y += sn(d.a * 3) * 10 * dt; if (d.x < -12 || d.x > 112) { d.k = 9; hurt() } } }
        ducks.removeAll { it.k == 9 || it.y > 140 }
    }
    override fun paint(p: Pen) {
        p.circle(82f, 22f, 8f, YELLOW); for (i in 0..2) { val x = ((i * 45 + time * 3) % 130) - 15; p.circle(x, 30f + i * 14, 5f, 0xCCFFFFFF.toInt()); p.circle(x + 6, 29f + i * 14, 6.5f, 0xCCFFFFFF.toInt()); p.circle(x + 13, 31f + i * 14, 4.5f, 0xCCFFFFFF.toInt()) }
        for (d in ducks) { val s = if (d.vx < 0) -1f else 1f; val f = if (d.hp > 0) sn(d.a * 16) * 5 else 4f
            p.circle(d.x, d.y, 4.2f, d.c); p.circle(d.x + s * 4.4f, d.y - 3, 2.7f, if (d.k == 1) d.c else GREEN); p.poly(ORANGE, d.x + s * 6.5f, d.y - 4, d.x + s * 10, d.y - 2.8f, d.x + s * 6.5f, d.y - 1.8f); p.circle(d.x + s * 5, d.y - 3.6f, 0.6f, INK); p.poly(0xFFEFE7DA.toInt(), d.x - 2.5f, d.y - 1, d.x + 2.5f, d.y - 1, d.x - s * 1.5f, d.y - 2 - f) }
        p.rect(0f, 118f, 100f, 32f, 0xFF4CAF5A.toInt()); for (i in 0..16) p.poly(0xFF3A9148.toInt(), i * 6.4f - 3, 122f, i * 6.4f + 3, 122f, i * 6.4f, 109f + (i * 7 % 5))
    }
}

class ZombieWave : Game(0xFF2B3A2F.toInt(), "Tap the zombies before they reach you.") {
    init { sky = 0xFF1C2740.toInt() }
    private val z = ArrayList<Ob>(); private var spawn = 0f; private var flash = 0f
    init { lives = 3 }
    override fun down(x: Float, y: Float) {
        flash = 0.08f
        val t = z.filter { abs(it.x - x) < size(it) * 0.9f && y in it.y - size(it) * 2.3f..it.y + size(it) * 0.3f }.maxByOrNull { it.y } ?: return
        t.hp--; t.y -= 3; burst(x, y, 0xFF7BC96F.toInt(), 7, 25f)
        if (t.hp <= 0) { add(if (t.k == 1) 3 else 1, t.x, t.y - size(t) * 2); bump = true }
    }
    private fun size(o: Ob) = (3f + (o.y - 40) * 0.075f) * (if (o.k == 1) 1.35f else 1f)
    override fun step(dt: Float) {
        flash -= dt; spawn -= dt
        if (spawn <= 0) { spawn = (1.2f - time * 0.01f).coerceAtLeast(0.42f); val big = chance(0.18f); z.add(Ob(r(22f, 78f), 45f, 0f, (11f + time * 0.12f) * (if (big) 0.75f else r(0.9f, 1.35f)), k = if (big) 1 else 0, hp = if (big) 3 else 1, a = r(0f, 6f))) }
        for (o in z) { o.a += dt; o.y += o.vy * dt * (0.5f + (o.y - 40) / 80); o.x += (o.x - 50) * 0.12f * dt; if (o.y > 146) { o.hp = 0; hurt() } }
        z.removeAll { it.hp <= 0 }; z.sortBy { it.y }
    }
    override fun paint(p: Pen) {
        p.rect(0f, 0f, 100f, 45f, 0xFF1C2740.toInt()); p.circle(78f, 16f, 9f, 0xFFF3EBC8.toInt()); p.poly(0xFF39463B.toInt(), 35f, 45f, 65f, 45f, 159f, 210f, -59f, 210f)
        for (i in 0..5) { p.rect(6f + i * 17, 33f - i % 2 * 4, 9f, 13f, 0xFF59616B.toInt(), 4f) }
        for (o in z) { val s = size(o); val k = sn(o.a * 5) * s * 0.2f; val g = if (o.k == 1) 0xFF5E9C58.toInt() else 0xFF7BC96F.toInt()
            p.line(o.x - s * 0.4f, o.y - s * 0.7f, o.x - s * 0.45f + k, o.y, NAVY, s * 0.42f); p.line(o.x + s * 0.4f, o.y - s * 0.7f, o.x + s * 0.45f - k, o.y, NAVY, s * 0.42f)
            p.rect(o.x - s * 0.7f, o.y - s * 1.6f, s * 1.4f, s * 1.1f, if (o.k == 1) PURPLE else 0xFF9C6B4A.toInt(), s * 0.25f)
            p.line(o.x - s * 0.6f, o.y - s * 1.4f, o.x - s * 1.1f, o.y - s * 1.3f + k, g, s * 0.34f); p.line(o.x + s * 0.6f, o.y - s * 1.4f, o.x + s * 1.1f, o.y - s * 1.3f - k, g, s * 0.34f)
            p.circle(o.x, o.y - s * 2, s * 0.62f, g); p.circle(o.x - s * 0.22f, o.y - s * 2.05f, s * 0.17f, WHITE); p.circle(o.x + s * 0.25f, o.y - s * 2.05f, s * 0.22f, WHITE); p.circle(o.x - s * 0.2f, o.y - s * 2.03f, s * 0.08f, RED); p.circle(o.x + s * 0.25f, o.y - s * 2.03f, s * 0.1f, RED); p.rect(o.x - s * 0.25f, o.y - s * 1.75f, s * 0.5f, s * 0.12f, INK) }
        if (flash > 0) p.circle(px, py, 4f, YELLOW)
        p.ring(px, py, 5f, 0xAAFFFFFF.toInt(), 0.7f)
    }
}

class Archer : Game(0xFFBFE3C8.toInt(), "Hold to draw the bow, let go to shoot.") {
    init { ground = 0xFF7CC47F.toInt() }
    private var tx = 50f; private var draw = 0f; private var arrow: Ob? = null; private var stuck = 0f; private var off = 0f; private var tdir = 1f; private var ax = 50f; private var adir = 1f
    init { lives = 3 }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { if (arrow == null && stuck <= 0 && draw > 0.12f) { arrow = Ob(ax, 122f, 0f, -90f - 130 * draw) }; draw = 0f }
    override fun step(dt: Float) {
        val sp = 16f + score * 0.9f
        tx += tdir * sp * dt; if (tx > 82) tdir = -1f; if (tx < 18) tdir = 1f
        if (stuck > 0) { stuck -= dt; return }
        if (arrow == null) { ax += adir * 14 * dt; if (ax > 72) adir = -1f; if (ax < 28) adir = 1f }
        if (held && arrow == null) draw = (draw + dt * 1.4f).coerceAtMost(1f)
        arrow?.let { it.go(dt); if (it.y < 34) { off = it.x - tx; arrow = null; stuck = 0.7f
            val d = abs(off); when { d < 2.5f -> { add(5, tx, 24f, YELLOW); say("Bullseye", 50f, 60f, RED); burst(tx, 34f, YELLOW) } d < 7 -> add(3, tx, 24f); d < 14 -> add(1, tx, 24f); else -> { stuck = 0.35f; off = 999f; hurt() } } } }
    }
    override fun paint(p: Pen) {
        p.rect(0f, 46f, 100f, 104f, 0xFF7CC47F.toInt()); for (i in 0..7) p.poly(0xFF4F9E63.toInt(), i * 14f - 6, 46f, i * 14f + 8, 46f, i * 14f + 1, 22f + i % 3 * 5)
        p.line(tx - 8, 34f, tx - 10, 56f, BROWN, 1.6f); p.line(tx + 8, 34f, tx + 10, 56f, BROWN, 1.6f)
        for ((i, c) in intArrayOf(WHITE, INK, BLUE, RED, YELLOW).withIndex()) p.circle(tx, 34f, 14f - i * 2.9f, c)
        if (stuck > 0 && off < 100) { p.line(tx + off, 34f, tx + off, 41f, INK, 0.9f); p.poly(RED, tx + off - 1.5f, 43f, tx + off + 1.5f, 43f, tx + off, 39f) }
        val pull = draw * 12
        p.arc(ax, 132f, 17f, 205f, 130f, BROWN, 2f); p.line(ax - 15.4f, 124.8f, ax, 124.8f + pull, 0xFFEFE7DA.toInt(), 0.6f); p.line(ax + 15.4f, 124.8f, ax, 124.8f + pull, 0xFFEFE7DA.toInt(), 0.6f)
        val ay = arrow?.y ?: (106f + pull); if (stuck <= 0) { p.line(ax, ay, ax, ay + 17, INK, 1f); p.poly(GREY, ax - 1.8f, ay + 2, ax + 1.8f, ay + 2, ax, ay - 3); p.poly(RED, ax - 1.8f, ay + 18, ax + 1.8f, ay + 18, ax, ay + 12) }
        p.rect(30f, 144f, 40f, 3f, 0x33000000, 1.5f); p.rect(30f, 144f, 40f * draw, 3f, RED, 1.5f)
    }
}

class SkyShield : Game(0xFF1A1030.toInt(), "Tap the sky to blast the missiles.") {
    init { ground = 0xFF3C2A5E.toInt() }
    private val mis = ArrayList<Ob>(); private val blasts = ArrayList<Ob>(); private val shots = ArrayList<Ob>(); private val city = BooleanArray(5) { true }; private var spawn = 0f
    override fun down(x: Float, y: Float) { if (shots.size < 5 && y < 128) { val d = hypot(x - 50, y - 132).coerceAtLeast(1f); shots.add(Ob(50f, 132f, (x - 50) / d * 150, (y - 132) / d * 150, a = d / 150)) } }
    private fun cx(i: Int) = 10f + i * 20
    override fun step(dt: Float) {
        spawn -= dt
        if (spawn <= 0) { spawn = (1.5f - time * 0.013f).coerceAtLeast(0.5f); val t = cx(ri(5)); val sx = r(5f, 95f); val d = hypot(t - sx, 140f); val v = 17f + time * 0.22f; mis.add(Ob(sx, -2f, (t - sx) / d * v, 140 / d * v, 1.4f, k = sx.toInt())) }
        for (s in shots) { s.go(dt); s.a -= dt; if (s.a <= 0) { s.hp = 0; blasts.add(Ob(s.x, s.y, r = 0f)) } }
        for (b in blasts) { b.a += dt; b.r = 11f * sn((b.a / 0.9f * 3.14f).coerceAtMost(3.14f)) }
        for (m in mis) { m.go(dt)
            if (blasts.any { it.hits(m) }) { m.hp = 0; add(1, m.x, m.y); blasts.add(Ob(m.x, m.y, r = 0f)) }
            else if (m.y > 138) { m.hp = 0; burst(m.x, 138f, ORANGE, 16); shake = 1f; bump = true; for (i in 0..4) if (abs(cx(i) - m.x) < 8) city[i] = false; if (city.none { it }) over = true } }
        mis.removeAll { it.hp <= 0 }; shots.removeAll { it.hp <= 0 }; blasts.removeAll { it.a > 0.9f }
        lives = city.count { it }
    }
    override fun paint(p: Pen) {
        stars(p, 0f)
        for (m in mis) { p.line(m.k.toFloat(), -2f, m.x, m.y, 0x66F0473E, 0.6f); p.circle(m.x, m.y, 1.4f, YELLOW) }
        for (s in shots) p.line(50f, 132f, s.x, s.y, 0x883DC8FF.toInt(), 0.7f)
        for (b in blasts) { p.circle(b.x, b.y, b.r, ORANGE); p.circle(b.x, b.y, b.r * 0.6f, YELLOW) }
        p.rect(0f, 142f, 100f, 8f, 0xFF3C2A5E.toInt())
        for (i in 0..4) if (city[i]) { p.rect(cx(i) - 6, 134f, 4f, 8f, TEAL); p.rect(cx(i) - 2, 130f, 4.5f, 12f, BLUE); p.rect(cx(i) + 2.5f, 136f, 3.5f, 6f, TEAL); p.rect(cx(i) - 1, 132f, 1f, 1f, YELLOW); p.rect(cx(i) + 0.6f, 135f, 1f, 1f, YELLOW) } else p.rect(cx(i) - 6, 140f, 12f, 2f, GREY)
        p.poly(WHITE, 45f, 142f, 55f, 142f, 50f, 129f)
    }
}

class BubbleShooter : Game(0xFFEAF2FF.toInt(), "Aim and let go. Match three to pop them.") {
    private val n = 9; private val rows = 14; private val d = 10.5f; private val rh = 9.2f
    private val g = IntArray(n * rows) { if (it < n * 6) ri(4) else -1 }
    private var cur = ri(4); private var nxt = ri(4); private var shot: Ob? = null; private var ang = -1.57f; private var misses = 0
    private val cols = intArrayOf(RED, YELLOW, GREEN, BLUE)
    private fun cx(i: Int) = d / 2 + (i % n) * d + (if ((i / n) % 2 == 1) d / 2 else 0f)
    private fun cy(i: Int) = 7f + (i / n) * rh
    private fun near(i: Int) = (0 until n * rows).filter { it != i && hypot(cx(it) - cx(i), cy(it) - cy(i)) < d * 1.25f }
    override fun down(x: Float, y: Float) = aim(x, y)
    override fun move(x: Float, y: Float) = aim(x, y)
    private fun aim(x: Float, y: Float) { ang = atan2((y - 138).coerceAtMost(-6f), x - 50).coerceIn(-2.95f, -0.19f) }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { if (shot == null) { shot = Ob(50f, 138f, cs(ang) * 150, sn(ang) * 150, d / 2, cur); cur = nxt; nxt = ri(4) } }
    override fun step(dt: Float) {
        val s = shot ?: return
        repeat(3) {
            if (shot == null) return
            s.go(dt / 3); if (s.x < d / 2 && s.vx < 0 || s.x > 100 - d / 2 && s.vx > 0) s.vx = -s.vx
            if (s.y < 7 || g.indices.any { g[it] >= 0 && hypot(cx(it) - s.x, cy(it) - s.y) < d * 0.86f }) settle(s)
        }
    }
    private fun settle(s: Ob) {
        shot = null
        val i = g.indices.filter { g[it] < 0 }.minByOrNull { hypot(cx(it) - s.x, cy(it) - s.y) } ?: run { over = true; return }
        g[i] = s.k
        val same = flood(listOf(i)) { g[it] == s.k }
        if (same.size >= 3) {
            for (k in same) { burst(cx(k), cy(k), cols[g[k]], 6); g[k] = -1 }
            val fixed = flood((0 until n).filter { g[it] >= 0 }) { g[it] >= 0 }
            var fell = 0; for (k in g.indices) if (g[k] >= 0 && k !in fixed) { burst(cx(k), cy(k), cols[g[k]], 4); g[k] = -1; fell++ }
            add(same.size + fell * 2, cx(i), cy(i), INK); bump = true
        } else if (++misses % 5 == 0) { for (k in g.indices.reversed()) g[k] = if (k >= n * 2) g[k - n * 2] else ri(4); shake = 0.6f }
        if ((n * (rows - 2) until n * rows).any { g[it] >= 0 }) over = true
        if (g.all { it < 0 }) { add(50, 50f, 60f, INK); for (k in 0 until n * 6) g[k] = ri(4) }
    }
    private fun flood(from: List<Int>, ok: (Int) -> Boolean): Set<Int> { val seen = HashSet(from); val q = ArrayDeque(from); while (q.isNotEmpty()) for (k in near(q.removeFirst())) if (k !in seen && ok(k)) { seen.add(k); q.add(k) }; return seen }
    private fun bub(p: Pen, x: Float, y: Float, k: Int, r: Float = d / 2 - 0.4f) { p.circle(x, y, r, cols[k]); p.circle(x - r * 0.3f, y - r * 0.35f, r * 0.22f, 0x99FFFFFF.toInt()) }
    override fun paint(p: Pen) {
        p.line(0f, 7f + (rows - 2.5f) * rh, 100f, 7f + (rows - 2.5f) * rh, 0x33000000, 0.5f)
        for (i in g.indices) if (g[i] >= 0) bub(p, cx(i), cy(i), g[i])
        if (held && shot == null) for (i in 1..9) p.circle(50 + cs(ang) * i * 8, 138 + sn(ang) * i * 8, 0.9f, 0x55000000)
        shot?.let { bub(p, it.x, it.y, it.k) }
        bub(p, 50f, 138f, cur); bub(p, 74f, 142f, nxt, 3.4f)
    }
}

class BalloonPop : Game(0xFFCDEBFF.toInt(), "Pop the balloons. Leave the bombs.") {
    private val b = ArrayList<Ob>(); private var spawn = 0f
    init { lives = 3 }
    override fun down(x: Float, y: Float) { b.lastOrNull { hypot(it.x - x, it.y - y) < it.r + 2.5f }?.let { it.hp = 0; if (it.k == 1) { burst(it.x, it.y, INK, 26, 70f); hurt() } else { add(if (it.r < 6) 3 else 1, it.x, it.y, INK); burst(it.x, it.y, it.c); bump = true } } }
    override fun step(dt: Float) {
        spawn -= dt
        if (spawn <= 0) { spawn = (0.85f - time * 0.008f).coerceAtLeast(0.28f); val bomb = chance(0.18f); b.add(Ob(r(8f, 92f), 160f, r(-4f, 4f), -(24f + time * 0.5f) * r(0.8f, 1.3f), if (bomb) 6f else if (chance(0.25f)) 5f else 7.5f, if (bomb) 1 else 0, if (bomb) INK else BRIGHT[ri(6)], a = r(0f, 6f))) }
        for (o in b) { o.go(dt); o.a += dt; o.x += sn(o.a * 2) * 4 * dt; if (o.y < -10 && o.hp > 0) { o.hp = 0; if (o.k == 0) hurt() } }
        b.removeAll { it.hp <= 0 }
    }
    override fun paint(p: Pen) {
        for (i in 0..2) { p.circle(20f + i * 34, 30f + i * 30, 7f, 0xAAFFFFFF.toInt()); p.circle(29f + i * 34, 32f + i * 30, 5f, 0xAAFFFFFF.toInt()) }
        for (o in b) { p.line(o.x, o.y + o.r, o.x + sn(o.a * 3) * 1.5f, o.y + o.r + 8, 0x66000000, 0.4f); p.circle(o.x, o.y, o.r, o.c)
            if (o.k == 1) { p.line(o.x, o.y - o.r, o.x + 3, o.y - o.r - 3, BROWN, 0.9f); p.circle(o.x + 3, o.y - o.r - 3, 1.3f, ORANGE) } else p.poly(o.c, o.x - 1.4f, o.y + o.r + 1.6f, o.x + 1.4f, o.y + o.r + 1.6f, o.x, o.y + o.r - 0.6f)
            p.circle(o.x - o.r * 0.35f, o.y - o.r * 0.35f, o.r * 0.2f, 0x88FFFFFF.toInt()) }
    }
}
