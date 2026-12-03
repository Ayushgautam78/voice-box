package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sign

/** Run and gun through five levels, each with its own place and its own boss. */
class Commando : PadGame(0xFF5FB7D8.toInt(), "Move and aim with the stick. Fire and jump. Take the crates and beat the boss of every level", "FIRE", "JUMP") {
    private class Foe(var x: Float, var y: Float, val kind: Int, var hp: Int, var dir: Int = -1) { var vx = 0f; var vy = 0f; var t = 0f; var flash = 0f; var gone = false; var awake = false }
    private class Plate(val x: Float, val y: Float, val w: Float)
    private var level = 1
    private var len = 0f
    private val plates = ArrayList<Plate>()
    private val pits = ArrayList<Plate>()
    private val foes = ArrayList<Foe>()
    private val shots = ArrayList<Ob>()
    private val bad = ArrayList<Ob>()
    private val crates = ArrayList<Ob>()
    private var cam = 0f
    private var x = 20f
    private var y = 96f
    private var vy = 0f
    private var dir = 1
    private var floor = true
    private var walk = 0f
    private var duck = false
    private var gun = 0
    private var ammo = 0
    private var cool = 0f
    private var safe = 2f
    private var shield = 0f
    private var ax = 1f
    private var ay = 0f
    private var boss: Foe? = null
    private var banner = 2.2f
    private var won = 0f
    private val FL = 98f
    private val me = Look(top = 0xFF3C7A3A.toInt(), legs = 0xFF2B3A67.toInt(), hair = 0xFF20140E.toInt(), band = RED, skin = SKIN)

    init { lives = 5; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 5); build() }

    private fun build() {
        val g = java.util.Random(40L + level); fun q(a: Float, b: Float) = a + g.nextFloat() * (b - a)
        plates.clear(); pits.clear(); foes.clear(); shots.clear(); bad.clear(); crates.clear(); boss = null; won = 0f
        len = 520f + level * 90; x = 20f; y = FL; vy = 0f; cam = 0f; banner = 2.2f; safe = 2f
        sky = intArrayOf(0xFF5FB7D8.toInt(), 0xFF2A2F52.toInt(), 0xFFBFD9EA.toInt(), 0xFFF2B766.toInt(), 0xFF431A2B.toInt())[level - 1]
        var at = 70f
        while (at < len - 90) {
            if (at > 110 && g.nextInt(3) == 0) { val w = q(12f, 15f + level); pits.add(Plate(at, 0f, w)); if (w > 16) plates.add(Plate(at + 1, 84f, w - 2)); at += w + q(22f, 36f) }
            else {
                val h = if (g.nextBoolean()) 80f else 70f; val w = q(22f, 38f); plates.add(Plate(at, h, w))
                if (g.nextInt(2) == 0) { plates.add(Plate(at + w * 0.5f, h - 19, w * 0.7f)); foes.add(Foe(at + w * 0.8f, h - 19, 1, 2)) }
                if (g.nextInt(3) > 0) foes.add(Foe(at + w * 0.6f, h, if (g.nextInt(3) == 0) 2 else 1, if (level > 2) 3 else 2))
                at += w + q(8f, 20f)
            }
        }
        var e = 90f
        while (e < len - 70) { foes.add(Foe(e, FL, 0, 1)); if (g.nextInt(4) == 0 && level > 1) foes.add(Foe(e + 8, q(30f, 55f), 3, 2)); if (g.nextInt(5) == 0) foes.add(Foe(e + 14, FL, 2, 3)); e += q(17f, 30f) - level }
        foes.removeAll { f -> f.y >= FL && pits.any { f.x > it.x - 4 && f.x < it.x + it.w + 4 } }
        var k = 60f; var n = 0
        while (k < len - 100) { crates.add(Ob(k, 40f + g.nextInt(20), 14f, 0f, 4.5f, 1 + (n++ + level) % 4)); k += q(95f, 140f) }
    }

    private fun under(px: Float, from: Float): Float {
        var best = if (pits.any { px > it.x + 1 && px < it.x + it.w - 1 }) 200f else FL
        for (pl in plates) if (px > pl.x - 2 && px < pl.x + pl.w + 2 && pl.y >= from - 0.6f && pl.y < best) best = pl.y
        return best
    }

    private fun fire() {
        val hx = x + ax * 6; val hy = y - (if (duck) 5f else 10f) + ay * 5
        fun one(a: Float, v: Float = 115f, r: Float = 1.2f, hp: Int = 1, col: Int = YELLOW) { val cs = cs(a); val s = sn(a); shots.add(Ob(hx, hy, (ax * cs - ay * s) * v, (ax * s + ay * cs) * v, r, c = col, hp = hp, a = 0.95f)) }
        when (gun) {
            1 -> { for (i in -2..2) one(i * 0.16f, col = RED); cool = 0.24f }
            2 -> { one(r(-0.03f, 0.03f), 140f); cool = 0.07f }
            3 -> { one(0f, 170f, 2.2f, 6, 0xFF66F2FF.toInt()); cool = 0.3f }
            4 -> { one(0f, 95f, 2.6f, 3, ORANGE); cool = 0.16f }
            else -> { one(0f); cool = 0.15f }
        }
        if (gun > 0 && --ammo <= 0) gun = 0
    }

    private fun die() {
        if (safe > 0 || shield > 0 || won > 0) return
        burst(x - cam, y - 8, RED, 18); hurt(); safe = 2.4f; gun = 0; y = 30f; vy = 0f
        var s = x; while (under(s, 0f) > 150 && s > cam + 6) s -= 2; x = maxOf(cam + 8, s)
    }

    override fun step(dt: Float) {
        c.step(); banner -= dt; cool -= dt; safe -= dt; shield -= dt
        if (won > 0) { won -= dt; if (won <= 0) { if (level == 5) { over = true; verdict = "The army is beaten"; return }; level++; reached = level; lives = minOf(6, lives + 1); build() }; return }
        val mv = if (abs(c.x) > 0.3f) sign(c.x).toInt() else 0
        if (mv != 0) dir = mv
        duck = floor && c.y > 0.6f && abs(c.x) < 0.6f
        ay = if (c.y < -0.4f) -1f else if (c.y > 0.4f && !floor) 1f else 0f
        ax = if (ay != 0f && mv == 0) 0f else dir.toFloat()
        if (ax != 0f && ay != 0f) { ax *= 0.71f; ay *= 0.71f }
        if (!duck && mv != 0) { x += mv * 34 * dt; walk += dt * 13 }
        x = x.coerceIn(cam + 4, minOf(len + 60, if (boss != null) cam + 96 else 9999f))
        if (c.hit[1] && floor) { if (c.y > 0.6f && y < FL - 1) { y += 1.5f; floor = false } else { vy = -92f; floor = false } }
        vy += 215 * dt; val f = under(x, y); y += vy * dt
        if (vy >= 0 && y >= f) { y = f; vy = 0f; floor = true } else if (y < f - 0.5f) floor = false
        if (y > 135) { safe = 0f; shield = 0f; die() }
        if (c.held[0] && cool <= 0) fire()
        val goal = (x - 40).coerceIn(cam, len); cam += (goal - cam) * minOf(1f, dt * 7)
        if (boss == null && cam > len - 6) { cam = len; boss = Foe(len + 78, if (level % 2 == 1) 60f else FL, 9, 60 + level * 30).also { foes.add(it); it.awake = true }; banner = 1.4f }
        for (b in foes) foe(b, dt)
        foes.removeAll { it.gone || it.x < cam - 40 }
        for (s in shots) { s.go(dt); s.a -= dt; for (b in foes) if (!b.gone && b.x < cam + 106 && abs(s.x - b.x) < s.r + size(b) && s.y > b.y - tall(b) - s.r && s.y < b.y + s.r + if (b.kind == 3 || b.kind == 9) 8 else 0) { b.hp -= 1; b.flash = 0.08f; s.hp--; if (s.hp <= 0) s.a = 0f; if (b.hp <= 0) kill(b); if (s.a <= 0) break } }
        shots.removeAll { it.a <= 0 || it.x < cam - 6 || it.x > cam + 106 || it.y < -10 || it.y > 118 }
        val hh = if (duck) 8f else 15f
        for (s in bad) { if (s.k == 1) s.vy += 110 * dt; s.go(dt); s.a -= dt; if (abs(s.x - x) < 2.6f + s.r && s.y > y - hh && s.y < y + 1) { s.a = 0f; die() }; if (s.k == 1 && s.y > under(s.x, s.y - 2)) { burst(s.x - cam, s.y, ORANGE, 8); if (abs(s.x - x) < 8 && abs(s.y - y) < 10) die(); s.a = 0f } }
        bad.removeAll { it.a <= 0 || it.y > 116 }
        for (k in crates) {
            if (k.hp > 0) { if (k.x < cam + 110) { k.a += dt; k.x += 10 * dt; k.y += cs(k.a * 3) * 14 * dt }; for (s in shots) if (hypot(s.x - k.x, s.y - k.y) < 6) { k.hp = 0; s.a = 0f; k.vy = -20f; burst(k.x - cam, k.y, GREY, 10) } }
            else { k.vy += 120 * dt; k.y += k.vy * dt; val u = under(k.x, k.y - 4); if (k.y > u - 4 && k.vy > 0) { k.y = u - 4; k.vy = 0f }; if (hypot(k.x - x, k.y - y + 6) < 9) { k.a = -99f; if (k.k == 4) shield = 8f else { gun = intArrayOf(0, 1, 2, 3, 4)[k.k]; ammo = intArrayOf(0, 45, 140, 35, 60)[k.k] }; add(50, k.x - cam, k.y); say(arrayOf("", "SPREAD", "MACHINE GUN", "LASER", "SHIELD")[k.k], 50f, 30f, YELLOW) } }
        }
        crates.removeAll { it.a < -50 || it.x < cam - 20 }
    }

    private fun size(b: Foe) = when (b.kind) { 9 -> 13f; 2 -> 5f; 3 -> 5f; else -> 3.4f }
    private fun tall(b: Foe) = when (b.kind) { 9 -> 26f; 2 -> 8f; 3 -> 5f; else -> 15f }
    private fun kill(b: Foe) {
        b.gone = true; burst(b.x - cam, b.y - 8, if (b.kind == 9) ORANGE else RED, if (b.kind == 9) 60 else 14, if (b.kind == 9) 90f else 45f); add(when (b.kind) { 9 -> 1000; 2 -> 150; 3 -> 120; else -> 100 }, b.x - cam, b.y - 16)
        if (b.kind == 9) { won = 3f; shake = 1f; bump = true; bad.clear(); for (f in foes) f.gone = true; say("LEVEL CLEAR", 50f, 50f, YELLOW) }
    }

    private fun aim(b: Foe, oy: Float, v: Float, spread: Float = 0f) { val dx = x - b.x; val dy = y - 8 - (b.y - oy); val d = hypot(dx, dy).coerceAtLeast(1f); val a = r(-spread, spread); val q = cs(a); val s = sn(a); bad.add(Ob(b.x, b.y - oy, (dx * q - dy * s) / d * v, (dx * s + dy * q) / d * v, 1.3f, a = 4f)) }

    private fun foe(b: Foe, dt: Float) {
        if (b.x > cam + 108 && b.kind != 9) return
        b.t += dt; b.flash -= dt; val near = abs(b.x - x)
        when (b.kind) {
            0 -> { b.dir = if (b.t < 0.05f) (if (x < b.x) -1 else 1) else b.dir; b.x += b.dir * (20 + level * 2) * dt; b.vy += 215 * dt; b.y += b.vy * dt; val u = under(b.x, b.y - 2); if (b.y >= u && b.vy >= 0) { b.y = u; b.vy = 0f; if (pits.any { p -> b.x + b.dir * 6 > p.x && b.x + b.dir * 6 < p.x + p.w }) b.vy = -85f }; if (b.y > 130) b.gone = true; if (near < 4 && abs(b.y - y) < 12) die() }
            1 -> { b.dir = if (x < b.x) -1 else 1; if (b.t > 1.9f - level * 0.12f && near < 90) { b.t = 0f; aim(b, 10f, 42f + level * 3) } }
            2 -> { b.dir = if (x < b.x) -1 else 1; if (b.t > 1.5f) { if (b.t % 0.22f < dt) aim(b, 6f, 46f, 0.06f); if (b.t > 2.1f) b.t = -0.4f } }
            3 -> { b.x += cs(b.t * 1.4f) * 16 * dt - 5 * dt; b.y += sn(b.t * 2.6f) * 12 * dt; if (b.t > 1.6f) { b.t = 0f; bad.add(Ob(b.x, b.y, 0f, 10f, 1.8f, 1, a = 4f)) }; if (near < 6 && abs(b.y - y + 8) < 8) die() }
            9 -> boss(b, dt)
        }
    }

    private fun boss(b: Foe, dt: Float) {
        val rage = if (b.hp < 40 + level * 12) 0.6f else 1f
        when (level) {
            1, 3, 5 -> { b.x = cam + 78 + sn(time * 0.9f) * 10 * (if (level > 1) 1.6f else 1f); b.y = 52 + sn(time * 1.5f) * 12 + (if (level == 5) 10 else 0); if (b.t > 1.05f * rage) { b.t = 0f; when (ri(3)) { 0 -> for (i in -2..2) { val a = pi + i * 0.22f; bad.add(Ob(b.x - 8, b.y, cs(a) * 42, sn(a) * 42 + 14, 1.6f, a = 4f)) }; 1 -> repeat(3) { aim(b, 0f, 52f + level * 3, 0.15f) }; else -> for (i in 0..2) bad.add(Ob(b.x - 6, b.y, -22f - i * 16, -34f, 2f, 1, a = 5f)) } } }
            else -> { if (b.dir < 0 && b.x < cam + 30) b.dir = 1; if (b.dir > 0 && b.x > cam + 84) b.dir = -1; b.x += b.dir * 16 / rage * dt; if (b.t > 1.2f * rage) { b.t = 0f; if (chance(0.5f)) for (i in -1..1) aim(b, 16f, 48f, 0.1f + abs(i) * 0.2f) else for (i in 0..2) bad.add(Ob(b.x, b.y - 24, (x - b.x) * 0.7f + i * 9 - 9, -55f, 2f, 1, a = 5f)) }; if (abs(b.x - x) < 14 && y > 80) die() }
        }
    }

    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, sky)
        when (level) {
            1 -> { Scene.clouds(p, cam, time, 0x88FFFFFF.toInt()); Scene.hills(p, cam, 0.15f, 78f, 36f, 34f, 0xFF3F8FA0.toInt()); Scene.palms(p, cam, 0.4f, 100f, 27f, 0xFF3B5B3C.toInt(), 0xFF2F7A46.toInt()) }
            2 -> { p.circle(78f, 18f, 8f, 0xFFF3EBC8.toInt()); Scene.towers(p, cam, 0.2f, 66f, 40f, 15f, 0xFF1D2140.toInt(), 0xFFE8B94A.toInt()); Scene.towers(p, cam, 0.45f, 84f, 30f, 21f, 0xFF141730.toInt(), 0xFF7E6A34.toInt()) }
            3 -> { Scene.hills(p, cam, 0.12f, 70f, 46f, 40f, 0xFF93B7CF.toInt()); Scene.hills(p, cam, 0.3f, 90f, 26f, 26f, 0xFFEFF7FB.toInt()); for (i in 0..24) p.circle(((i * 41f - cam * 0.6f - time * 8) % 110 + 110) % 110 - 4, (i * 29f + time * (14 + i % 5)) % 114, 0.7f, WHITE) }
            4 -> { p.circle(26f, 22f, 10f, 0xFFFFE7A8.toInt()); Scene.hills(p, cam, 0.14f, 84f, 30f, 44f, 0xFFD98F4B.toInt()); Scene.hills(p, cam, 0.35f, 98f, 18f, 30f, 0xFFC0703A.toInt()) }
            else -> { Scene.towers(p, cam, 0.2f, 70f, 44f, 18f, 0xFF2B0F1E.toInt(), 0xFFFF5A36.toInt()); Scene.hills(p, cam, 0.4f, 104f, 14f, 20f, 0xFF1A0912.toInt()) }
        }
        val top = intArrayOf(0xFF4CA64C.toInt(), 0xFF7B849C.toInt(), WHITE, 0xFFF4CF87.toInt(), 0xFFFF5A36.toInt())[level - 1]; val body = intArrayOf(0xFF6B4A2E.toInt(), 0xFF3B4056.toInt(), 0xFF7FA2BA.toInt(), 0xFFA9683A.toInt(), 0xFF2A0D14.toInt())[level - 1]
        p.rect(-60f, FL, 220f, 60f, body); p.rect(-60f, FL, 220f, 2.6f, top)
        for (q in pits) if (q.x + q.w > cam - 4 && q.x < cam + 104) { p.rect(q.x - cam, FL - 0.2f, q.w, 60f, Person.dark(body, 0.35f)); p.rect(q.x - cam, 110f, q.w, 8f, if (level == 5 || level == 2) 0xFFFF6A2A.toInt() else 0xFF3C8FC4.toInt()) }
        for (q in plates) if (q.x + q.w > cam - 4 && q.x < cam + 104) { p.rect(q.x - cam, q.y, q.w, 4.6f, body, 1.2f); p.rect(q.x - cam, q.y, q.w, 1.8f, top, 0.9f) }
        for (k in crates) if (k.x < cam + 110) { val sx = k.x - cam; p.rect(sx - 4.5f, k.y - 3.4f, 9f, 6.8f, if (k.hp > 0) 0xFF8D97A8.toInt() else RED, 2f); if (k.hp > 0) { p.poly(WHITE, sx - 4.5f, k.y - 2, sx - 8.5f, k.y - 4, sx - 4.5f, k.y + 1); p.poly(WHITE, sx + 4.5f, k.y - 2, sx + 8.5f, k.y - 4, sx + 4.5f, k.y + 1) }; p.text(arrayOf("", "S", "M", "L", "O")[k.k], sx, k.y, 5f, WHITE) }
        for (b in foes) if (b.x < cam + 112) drawFoe(p, b)
        for (s in bad) { p.circle(s.x - cam, s.y, s.r + 0.5f, 0x66FF3B2F); p.circle(s.x - cam, s.y, s.r, if (s.k == 1) INK else 0xFFFFE3D0.toInt()) }
        for (s in shots) { val v = hypot(s.vx, s.vy); p.line(s.x - cam, s.y, s.x - cam - s.vx / v * 3.2f, s.y - s.vy / v * 3.2f, s.c, s.r * 1.5f) }
        if (safe <= 0 || (time * 14).toInt() % 2 == 0) {
            val sx = x - cam; val gy = if (duck) -0.12f else 0f
            Person.draw(p, sx, y, 16.5f, dir, me, walk, abs(c.x) > 0.3f && floor && !duck, !floor, if (duck) 0.9f else 0f, if (ax == 0f) 0.06f else abs(ax) * 0.3f, ay * 0.26f + 0.06f + gy * 0)
            val hy = y - 16.5f * (if (duck) 0.53f else 0.72f); p.line(sx + ax * 2, hy + ay * 2, sx + ax * 8.5f, hy + ay * 8.5f, INK, 1.5f); p.line(sx + ax * 3, hy + ay * 3, sx + ax * 5, hy + ay * 5, GREY, 2.2f)
            if (shield > 0) p.ring(sx, y - 8, 11f + sn(time * 8), 0xCC66F2FF.toInt(), 0.9f)
        }
        boss?.let { if (!it.gone) { Scene.bar(p, 20f, 5f, 60f, it.hp / (60f + level * 30), RED); p.text("BOSS", 13f, 6.5f, 4f, WHITE) } }
        if (gun > 0) p.text(arrayOf("", "S", "M", "L", "F")[gun] + " $ammo", 96f, 12f, 5f, WHITE, 1)
        if (banner > 0) { p.text(if (boss != null) "WARNING" else "LEVEL $level", 50f, 44f, 13f, if (boss != null) RED else WHITE); if (boss == null) p.text(arrayOf("Jungle", "Night city", "Snow base", "Desert", "Fire fortress")[level - 1], 50f, 56f, 7f, WHITE) }
        c.draw(p)
    }

    private fun drawFoe(p: Pen, b: Foe) {
        val sx = b.x - cam; val hot = b.flash > 0
        when (b.kind) {
            0, 1 -> { val l = if (hot) Look(skin = WHITE, top = WHITE, legs = WHITE, hair = WHITE) else if (b.kind == 0) Look(top = 0xFF8A2F2A.toInt(), legs = 0xFF4A4A52.toInt(), helmet = true, hair = 0xFF5A1D1A.toInt()) else Look(top = 0xFF55606E.toInt(), legs = 0xFF343B46.toInt(), helmet = true, hair = 0xFF2B323C.toInt()); Person.draw(p, sx, b.y, 16f, b.dir, l, time * 12 + b.x, b.kind == 0, b.vy < -5, if (b.kind == 1) 0.25f else 0f, 0.3f, 0.06f); p.line(sx + b.dir * 1f, b.y - 10.6f, sx + b.dir * 8f, b.y - 10.6f, INK, 1.4f) }
            2 -> { p.arc(sx, b.y, 5f, 180f, 180f, if (hot) WHITE else 0xFF6E7787.toInt(), 5f); val dx = x - b.x; val dy = y - b.y - 2; val d = hypot(dx, dy).coerceAtLeast(1f); p.line(sx, b.y - 5, sx + dx / d * 9, b.y - 5 + dy / d * 9, INK, 2.4f); p.rect(sx - 8, b.y - 2, 16f, 2f, 0xFF3A4150.toInt()) }
            3 -> { p.rect(sx - 5, b.y - 2.6f, 10f, 5.2f, if (hot) WHITE else 0xFF39424F.toInt(), 2.4f); p.circle(sx, b.y, 1.6f, RED); val q = sn(time * 40) * 5; p.line(sx - 7 - q * 0.3f, b.y - 4, sx - 2 + q * 0.3f, b.y - 4, GREY, 0.9f); p.line(sx + 2 - q * 0.3f, b.y - 4, sx + 7 + q * 0.3f, b.y - 4, GREY, 0.9f) }
            else -> if (level % 2 == 1) { val k = if (hot) WHITE else intArrayOf(0xFF4D6B3A.toInt(), 0, 0xFF5C87A8.toInt(), 0, 0xFF7A1F1F.toInt())[level - 1]; p.poly(Person.dark(k), sx + 6, b.y - 4, sx + 26, b.y - 10, sx + 26, b.y - 3); p.rect(sx - 13, b.y - 8, 24f, 16f, k, 8f); p.circle(sx - 8, b.y - 1, 4.6f, 0xFF9BE3FF.toInt()); p.line(sx - 20 + sn(time * 50) * 6, b.y - 12, sx + 18 - sn(time * 50) * 6, b.y - 12, INK, 1.4f); p.rect(sx - 14, b.y + 7, 18f, 3.4f, INK, 1.5f) }
            else { val k = if (hot) WHITE else if (level == 2) 0xFF68708A.toInt() else 0xFFA86B2F.toInt(); p.rect(sx - 16, b.y - 10, 32f, 10f, 0xFF2A2D36.toInt(), 5f); for (i in -2..2) p.circle(sx + i * 6, b.y - 4.5f, 2.8f, GREY); p.rect(sx - 13, b.y - 18, 26f, 9f, k, 2f); p.rect(sx - 7, b.y - 25, 15f, 8f, Person.dark(k, 0.85f), 3f); val s = if (x < b.x) -1 else 1; p.line(sx + s * 6, b.y - 21, sx + s * 20, b.y - 21, INK, 3f); p.circle(sx, b.y - 21, 2f, RED) }
        }
    }
}

/** One on one fights up a ladder of seven rivals. */
class StreetDuel : PadGame(0xFFE89A5B.toInt(), "Punch, kick and jump. Hold back to block. When POWER is full, press it", "KICK", "PUNCH", "POWER") {
    private class F(var x: Float, val look: Look, val name: String) { var y = 0f; var vx = 0f; var vy = 0f; var hp = 100f; var pow = 0f; var act = 0; var t = 0f; var hit = false; var stun = 0f; var block = false; var crouch = false; var walk = 0f; var down = 0f; var push = 0f; var flash = 0f; var combo = 0 }
    private val RIVALS = listOf("Bunty" to Look(top = 0xFF4D96FF.toInt(), legs = 0xFF23305A.toInt()), "Raka" to Look(top = 0xFF2F8F5B.toInt(), legs = 0xFF3A2A20.toInt(), beard = true, skin = 0xFFB57B4F.toInt()), "Viper" to Look(top = 0xFF7A4FE0.toInt(), legs = INK, band = 0xFF1FA7A0.toInt()), "Iron Joe" to Look(top = GREY, legs = 0xFF4A4A52.toInt(), bare = true, skin = 0xFF9A6440.toInt(), beard = true), "Ninja Ro" to Look(top = INK, legs = INK, hair = INK, band = RED, skin = 0xFFE0B08A.toInt()), "Sher Singh" to Look(top = ORANGE, legs = 0xFF5B2B16.toInt(), helmet = true, hair = 0xFFE39A00.toInt(), beard = true), "Kaal" to Look(top = 0xFF8B0F1A.toInt(), legs = INK, bare = true, skin = 0xFF7B4B32.toInt(), band = RED, hair = 0xFFB9B9B9.toInt()))
    private var rung = 0
    private var me = F(28f, Look(top = WHITE, legs = WHITE, band = RED), "You")
    private var it = F(72f, RIVALS[0].second, RIVALS[0].first)
    private var wins = 0
    private var losses = 0
    private var clock = 60f
    private var intro = 1.8f
    private var after = 0f
    private var word = ""
    private val balls = ArrayList<Ob>()
    private var think = 0f
    private var ai = 0
    private var slow = 0f
    private val G = 100f

    init { lives = 3 }
    override fun startAt(n: Int) { rung = (n - 1).coerceIn(0, 6); round(true) }

    private fun round(fresh: Boolean) {
        if (fresh) { wins = 0; losses = 0 }
        me = F(28f, me.look, "You").also { f -> f.pow = if (fresh) 0f else me.pow }; it = F(72f, RIVALS[rung].second, RIVALS[rung].first); balls.clear(); clock = 60f; intro = 1.8f; after = 0f; word = ""
    }

    private fun start(f: F, a: Int) { if (f.act != 0 || f.stun > 0 || f.down > 0) return; f.act = a; f.t = 0f; f.hit = false; if (a == 4) { f.pow = 0f; slow = 0.25f } }

    private fun land(a: F, b: F, dmg: Float, push: Float, knock: Boolean, hx: Float, hy: Float) {
        val d = if (b.x > a.x) 1f else -1f
        if (b.block && b.act == 0 && !knock) { b.hp -= dmg * 0.15f; b.push = d * push * 0.8f; b.stun = 0.12f; burst(hx, hy, SKY, 5, 25f); a.pow = minOf(100f, a.pow + 4) }
        else { b.hp -= dmg; b.act = 0; b.flash = 0.1f; b.push = d * push; a.combo++; a.pow = minOf(100f, a.pow + 11); b.pow = minOf(100f, b.pow + 6); shake = maxOf(shake, if (knock) 0.9f else 0.35f); bump = true; burst(hx, hy, YELLOW, if (knock) 20 else 9, if (knock) 70f else 40f); if (knock || b.y < -2) { b.down = 0.9f; b.vy = -55f } else b.stun = 0.24f; if (a === me) { score += (dmg * 3).toInt(); if (a.combo > 1) say("${a.combo} HITS", 26f, 34f, YELLOW) } }
        if (b.hp <= 0) { b.hp = 0f; b.down = 9f; b.vy = -60f; b.push = d * 60; slow = 0.9f; after = 2.4f; word = "K.O."; if (a === me) wins++ else losses++ }
    }

    private fun body(f: F, o: F, dt: Float, mx: Float, jump: Boolean, duck: Boolean) {
        f.flash -= dt; f.t += dt
        val face = if (o.x > f.x) 1 else -1
        if (f.down > 0) f.down -= dt
        if (f.stun > 0) f.stun -= dt else if (f.down <= 0) { o.combo = if (f.act == 0 && f.flash < -0.5f) 0 else o.combo }
        val free = f.act == 0 && f.stun <= 0 && f.down <= 0
        f.crouch = free && duck && f.y >= 0; f.block = free && mx * face < -0.35f && f.y >= 0
        if (free && f.y >= 0) { f.vx = if (f.crouch) 0f else mx * (if (f.block) 20f else 34f); if (jump) { f.vy = -105f; f.y = -0.1f } }
        if (!free && f.y >= 0) f.vx = 0f
        if (f.vx != 0f) f.walk += dt * 11
        f.vy += 260 * dt; f.y += f.vy * dt; if (f.y > 0) { f.y = 0f; f.vy = 0f }
        f.x += (f.vx + f.push) * dt; f.push *= (1 - dt * 6).coerceAtLeast(0f)
        f.x = f.x.coerceIn(8f, 92f)
        if (abs(f.x - o.x) < 11 && abs(f.y - o.y) < 14 && f.down <= 0 && o.down <= 0) { val q = (11 - abs(f.x - o.x)) / 2; f.x = (f.x - face * q).coerceIn(8f, 92f) }
        val reach = when (f.act) { 1 -> 16f; 2 -> 20f; else -> 0f }; val at = when (f.act) { 1 -> 0.09f; 2 -> 0.16f; 3 -> 0.14f; else -> 0.2f }; val end = when (f.act) { 1 -> 0.24f; 2 -> 0.38f; 3 -> 0.5f; else -> 0.55f }
        if (f.act in 1..2 && f.t > at && !f.hit && abs(o.x - f.x) < reach && abs(o.y - f.y) < 18 && o.down <= 0) { f.hit = true; val low = o.crouch && f.act == 1 && f.y >= 0; if (!low) land(f, o, if (f.act == 1) 6f else 9f, if (f.act == 1) 30f else 48f, f.act == 2 && f.combo >= 3, o.x - face * 4, G + o.y - 18) }
        if (f.act == 4 && f.t > at && !f.hit) { f.hit = true; balls.add(Ob(f.x + face * 8, G + f.y - 17, face * 75f, 0f, 4f, if (f === me) 0 else 1)) }
        if (f.act > 0 && f.t > end) f.act = 0
    }

    private fun brain(dt: Float): Triple<Float, Boolean, Boolean> {
        think -= dt; val d = abs(me.x - it.x); val lv = rung + 1
        if (think <= 0) {
            think = r(0.12f, 0.5f - lv * 0.045f)
            ai = when {
                balls.any { b -> b.k == 0 && abs(b.x - it.x) < 34 } && chance(0.2f + lv * 0.1f) -> if (chance(0.5f)) 3 else 2
                me.act in 1..2 && d < 22 && chance(0.12f + lv * 0.1f) -> 2
                it.pow >= 100 && d > 28 && chance(0.5f) -> 7
                d > 24 -> if (chance(0.82f)) 1 else 3
                d < 18 && chance(0.4f + lv * 0.07f) -> if (chance(0.5f)) 5 else 6
                chance(0.4f) -> 2
                else -> if (chance(0.15f)) 3 else 1
            }
            when (ai) { 5 -> start(it, 1); 6 -> start(it, 2); 7 -> start(it, 4) }
        }
        val to = if (me.x > it.x) 1f else -1f
        return Triple(when (ai) { 1 -> to * (0.55f + lv * 0.06f); 2 -> -to * 0.6f; 3 -> to * 0.8f; else -> 0f }, ai == 3 && it.y >= 0, false)
    }

    override fun step(dt: Float) {
        c.step(); slow -= dt
        val q = if (slow > 0) dt * 0.35f else dt
        if (intro > 0) { intro -= dt; return }
        if (after <= 0) { clock -= dt; if (clock <= 0) { after = 2f; word = "TIME"; if (me.hp >= it.hp) wins++ else losses++ } }
        else { after -= dt; if (after <= 0) { if (wins == 2) { add(500, 50f, 40f); rung++; reached = rung + 1; if (rung == 7) { rung = 6; over = true; verdict = "Champion of the street"; return }; round(true) } else if (losses == 2) { hurt(); if (!over) round(true) } else round(false); return } }
        if (after <= 0 && me.down <= 0) { if (c.hit[1]) start(me, 1); if (c.hit[0]) start(me, 2); if (c.hit[2] && me.pow >= 100) start(me, 4) }
        val live = after <= 0
        body(me, it, q, if (live) c.x else 0f, live && c.y < -0.55f && me.y >= 0, c.y > 0.6f)
        val (bx, bj, bd) = if (live) brain(q) else Triple(0f, false, false)
        body(it, me, q, bx, bj, bd)
        for (b in balls) { b.x += b.vx * q; val o = if (b.k == 0) it else me; val a = if (b.k == 0) me else it; if (abs(b.x - o.x) < 7 && abs(b.y - (G + o.y - 16)) < 13 && o.down <= 0) { b.hp = 0; land(a, o, 22f, 70f, true, b.x, b.y) } }
        balls.removeAll { it.hp <= 0 || it.x < -8 || it.x > 108 }
    }

    private fun figure(p: Pen, f: F, o: F) {
        val face = if (o.x > f.x) 1 else -1; val y = G + f.y; val k = if (f.flash > 0) Look(skin = WHITE, top = WHITE, legs = WHITE, hair = WHITE) else f.look
        p.rect(f.x - 8, G - 0.8f, 16f, 2.2f, 0x44000000, 1.1f)
        if (f.down > 0 && f.y >= -2) { p.turn(-90f * face, f.x, G - 4) { Person.draw(p, f.x, G + 8, 34f, face, k, 0f, false) }; return }
        val e = if (f.act > 0) sn(minOf(1f, f.t / (if (f.act == 1) 0.24f else 0.38f)) * pi) else 0f
        val ax = when { f.act == 1 -> 0.12f + 0.36f * e; f.act == 4 -> 0.4f; f.block -> 0.14f; else -> 0.2f }; val ay = when { f.act == 4 -> 0.05f; f.block -> -0.12f; else -> -0.02f + sn(time * 5 + f.x) * 0.015f }
        Person.draw(p, f.x, y, 34f, face, k, f.walk, abs(f.vx) > 2 && f.y >= 0, f.y < -2, if (f.crouch) 0.9f else if (f.stun > 0) 0.2f else 0.08f, ax, ay, if (f.act == 4) 0.36f else 0.24f, if (f.block) -0.16f else 0.03f, if (f.act == 2) e else 0f, if (f.stun > 0) -0.08f else 0.04f)
    }

    override fun paint(p: Pen) {
        val skyC = intArrayOf(0xFFE89A5B.toInt(), 0xFF6FB6D6.toInt(), 0xFF2B2350.toInt(), 0xFF8A93A3.toInt(), 0xFFB94A55.toInt(), 0xFFF0C25A.toInt(), 0xFF2A0D18.toInt())[rung]; sky = skyC
        p.rect(-60f, -80f, 220f, 200f, skyC)
        if (rung % 3 == 2) p.circle(50f, 34f, 14f, 0xFFF3EBC8.toInt()) else Scene.clouds(p, 0f, time, 0x55FFFFFF)
        Scene.towers(p, rung * 40f, 0.5f, 60f, 34f, 17f, Person.dark(skyC, 0.62f), if (rung % 3 == 2) 0xFFE8B94A.toInt() else Person.dark(skyC, 0.78f))
        for (i in 0..8) { val bx = 4f + i * 11.5f; p.circle(bx, 78 + sn(time * 4 + i) * 1.2f, 3.4f, Person.dark(intArrayOf(SKIN, 0xFFB57B4F.toInt(), 0xFFE0B08A.toInt())[i % 3], 0.75f)); p.rect(bx - 4, 81 + sn(time * 4 + i) * 1.2f, 8f, 12f, Person.dark(BRIGHT[i % 6], 0.6f), 2f) }
        p.rect(-60f, 88f, 220f, 2.5f, Person.dark(skyC, 0.4f)); p.rect(-60f, 90f, 220f, 60f, 0xFF6E5540.toInt()); p.rect(-60f, 90f, 220f, 1.4f, 0xFF8C6E54.toInt()); for (i in -3..8) p.line(i * 18f, 114f, 20f + i * 11f, 91f, 0x33000000, 0.6f)
        figure(p, it, me); figure(p, me, it)
        for (b in balls) { p.circle(b.x, b.y, b.r + 1.5f + sn(time * 30), 0x5566F2FF); p.circle(b.x, b.y, b.r, if (b.k == 0) 0xFF66F2FF.toInt() else ORANGE); p.circle(b.x, b.y, b.r * 0.5f, WHITE) }
        Scene.bar(p, 5f, 6f, 36f, me.hp / 100, if (me.hp < 30) RED else GREEN); Scene.bar(p, 59f, 6f, 36f, it.hp / 100, if (it.hp < 30) RED else GREEN)
        p.text("You", 5f, 13.5f, 4.4f, WHITE, -1); p.text(it.name, 95f, 13.5f, 4.4f, WHITE, 1); p.text("${clock.toInt()}", 50f, 8f, 8f, WHITE)
        Scene.bar(p, 5f, 17f, 22f, me.pow / 100, if (me.pow >= 100 && (time * 6).toInt() % 2 == 0) WHITE else 0xFFE39A00.toInt()); Scene.bar(p, 73f, 17f, 22f, it.pow / 100, 0xFFE39A00.toInt())
        for (i in 0..1) { p.circle(38f - i * 5, 14f, 1.6f, if (wins > i) YELLOW else 0x55000000); p.circle(62f + i * 5, 14f, 1.6f, if (losses > i) YELLOW else 0x55000000) }
        if (intro > 0) { p.text(if (intro > 0.6f) "ROUND ${wins + losses + 1}" else "FIGHT", 50f, 44f, 14f, WHITE); if (intro > 0.6f) p.text("Fight ${rung + 1} of 7: ${it.name}", 50f, 57f, 6f, WHITE) }
        if (after > 0) p.text(word, 50f, 46f, 20f, WHITE)
        c.draw(p)
    }
}
