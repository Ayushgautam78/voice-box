package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sign

/** A run and jump adventure over eight levels: coins, bump blocks, walkers, springs, moving lifts and a flag. */
class TreasureRun : PadGame(0xFF7CC6F5.toInt(), "Run to the flag. Jump on enemies, bump the gold blocks, collect the coins", "JUMP", "RUN") {
    private class Bug(var x: Float, var y: Float, val k: Int) { var vx = -9f; var vy = 0f; var dead = 0f; var t = 0f }
    private class Lift(val x: Float, val y: Float, val w: Float, val dx: Float, val dy: Float, val p: Float) { var cx = x; var cy = y; var mx = 0f; var my = 0f }
    private val T = 8f
    private val H = 14
    private var level = 1
    private var map = Array(H) { CharArray(1) }
    private var cols = 1
    private val bugs = ArrayList<Bug>()
    private val lifts = ArrayList<Lift>()
    private val fire = ArrayList<Ob>()
    private val drops = ArrayList<Ob>()
    private val bumps = HashMap<Int, Float>()
    private var x = 20f
    private var y = 60f
    private var vx = 0f
    private var vy = 0f
    private var dir = 1
    private var walk = 0f
    private var floor = false
    private var coyote = 0f
    private var want = 0f
    private var cam = 0f
    private var big = false
    private var flame = false
    private var safe = 0f
    private var banner = 2f
    private var flag = 0f
    private var coins = 0
    private var dead = 0f
    private var on: Lift? = null

    /** Pieces of level: # ground, B brick, ? gold block, o coin, w walker, s spiky walker, ^ spike, | spring, P pillar, f fire bug. */
    private val parts = listOf(
        listOf("............", "............", "............", "...B?B......", "............", "............", ".......w....", "############", "############"),
        listOf("............", "......ooo...", "............", "....BB?BB...", "............", "............", "...w....w...", "############", "############"),
        listOf("............", "............", "....ooo.....", "............", "............", "............", "..P......P..", "##P#...##P##", "####...#####"),
        listOf("............", ".....ooooo..", "............", ".....BBBBB..", "............", "...........", "..|.........", "#####...####", "#####...####"),
        listOf("............", "............", "........oo..", "......####..", "....oo......", "....####....", "............", "####....####", "####....####"),
        listOf("............", "...........", "...?........", "............", "............", "......#.....", ".w...##..w..", "######...###", "######...###"),
        listOf("............", "..o.o.o.o...", "............", "............", "...........", ".......#....", "...^^.##.s..", "############", "############"),
        listOf("............", "............", "...ooo......", "...BBB...f..", "............", "............", "......ww....", "############", "############"),
        listOf("............", "....o...o...", "............", "............", "............", "............", "............", "##..L.....##", "##........##"),
        listOf("............", "............", ".....B?B....", "............", "..B?........", "............", "....s...s...", "############", "############"),
        listOf("...........", "......oo....", "......##....", "....##......", "..##........", "............", "........^^..", "##....######", "##....######"),
        listOf("............", "......?.....", "............", "............", "..P...P.....", "..P...P..P..", "..P.w.P..P..", "############", "############"),
    )

    init { lives = 4; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 8); build() }

    private fun build() {
        val g = java.util.Random(11L * level); val seq = ArrayList<List<String>>(); seq.add(parts[0].map { it.replace('w', '.').replace('?', 'B').replace('B', '.') })
        val pool = parts.take(minOf(parts.size, 4 + level)); var last = -1
        repeat(7 + level * 2) { var k = g.nextInt(pool.size); if (k == last) k = (k + 1) % pool.size; last = k; seq.add(pool[k]) }
        repeat(2) { seq.add(listOf("............", "............", "............", "............", "............", "............", "............", "############", "############")) }
        cols = seq.size * 12; map = Array(H) { CharArray(cols) { '.' } }; bugs.clear(); lifts.clear(); fire.clear(); drops.clear(); bumps.clear()
        for ((i, s) in seq.withIndex()) for (r in 0 until 9) for (k in 0 until 12) { val ch = s[r].getOrElse(k) { '.' }; val c2 = i * 12 + k; val r2 = r + 5; when (ch) { 'w', 's', 'f' -> bugs.add(Bug(c2 * T + 4, r2 * T + T - 0.1f, "wsf".indexOf(ch))); 'L' -> lifts.add(Lift(c2 * T, r2 * T, 16f, if (i % 2 == 0) 16f else 0f, if (i % 2 == 0) 0f else 22f, i * 1f)); else -> map[r2][c2] = ch } }
        x = 14f; y = 80f; vx = 0f; vy = 0f; cam = 0f; banner = 2f; flag = 0f; dead = 0f; safe = 1f
        sky = intArrayOf(0xFF7CC6F5.toInt(), 0xFFF5B971.toInt(), 0xFF20304F.toInt(), 0xFF9ED9C6.toInt(), 0xFFE8806A.toInt(), 0xFF5E4B8B.toInt(), 0xFFBFD9EA.toInt(), 0xFF3B1826.toInt())[level - 1]
    }

    private fun at(px: Float, py: Float): Char { val k = kotlin.math.floor(px / T).toInt(); val r = kotlin.math.floor(py / T).toInt(); return if (k < 0) '#' else if (k >= cols || r < 0 || r >= H) '.' else map[r][k] }
    private fun solid(ch: Char) = ch == '#' || ch == 'B' || ch == '?' || ch == 'P' || ch == 'u'
    private fun hitBox(px: Float, py: Float, hw: Float, hh: Float) = solid(at(px - hw, py - 0.1f)) || solid(at(px + hw, py - 0.1f)) || solid(at(px - hw, py - hh)) || solid(at(px + hw, py - hh)) || solid(at(px - hw, py - hh / 2)) || solid(at(px + hw, py - hh / 2))

    private fun ouch(hard: Boolean = false) {
        if (dead > 0 || flag > 0 || (safe > 0 && !hard)) return
        if (big && !hard) { big = false; flame = false; safe = 1.8f; shake = 0.6f; bump = true; return }
        big = false; flame = false; dead = 1.1f; vy = -70f; burst(x - cam, y - 6, RED, 14)
    }

    private fun bumpBlock(k: Int, r: Int) {
        if (r !in 0 until H || k !in 0 until cols) return
        val ch = map[r][k]; bumps[r * cols + k] = 0.2f
        for (b in bugs) if (b.dead <= 0 && abs(b.x - (k * T + 4)) < 7 && abs(b.y - r * T) < 2) { b.dead = 0.6f; add(100, b.x - cam, b.y - 8) }
        if (ch == '?') { map[r][k] = 'u'; if ((k * 7 + level) % 3 == 0) drops.add(Ob(k * T + 4, r * T - 2, 12f, 0f, 3.4f, if (big) 2 else 1)) else { coins++; add(50, k * T + 4 - cam, r * T - 4, YELLOW) } }
        else if (ch == 'B') { if (big) { map[r][k] = '.'; burst(k * T + 4 - cam, r * T + 4, 0xFFC07A3E.toInt(), 10); score += 10 } else shake = maxOf(shake, 0.15f) }
    }

    override fun step(dt: Float) {
        c.step(); banner -= dt; safe -= dt; want -= dt; coyote -= dt
        val it = bumps.entries.iterator(); while (it.hasNext()) { val e = it.next(); e.setValue(e.value - dt); if (e.value <= 0) it.remove() }
        if (dead > 0) { dead -= dt; vy += 200 * dt; y += vy * dt; if (dead <= 0) { hurt(); if (!over) build() }; return }
        if (flag > 0) { flag -= dt; x += 18 * dt; walk += dt * 10; if (flag <= 0) { if (level == 8) { over = true; verdict = "Every treasure found"; return }; level++; reached = level; build() }; return }
        val mv = if (abs(c.x) > 0.25f) sign(c.x) else 0f; val top = if (c.held[1]) 56f else 40f
        vx += (mv * top - vx) * minOf(1f, dt * (if (floor) 10 else 6)); if (mv != 0f) dir = mv.toInt(); walk += abs(vx) * dt * 0.35f
        if (c.hit[0] || (c.y < -0.8f && false)) want = 0.12f
        if (c.hit[1] && flame && fire.size < 3) fire.add(Ob(x + dir * 4, y - 8, dir * 70f, 0f, 1.8f, a = 2f))
        if (want > 0 && (floor || coyote > 0)) { vy = -118f; floor = false; coyote = 0f; want = 0f; on = null }
        if (vy < -30 && !c.held[0]) vy += 260 * dt
        vy = (vy + 265 * dt).coerceAtMost(150f)
        val hh = if (big) 14f else 10f; val hw = 2.9f
        val nx = x + vx * dt; if (!hitBox(nx, y - 1, hw, hh - 1)) x = nx else vx = 0f
        x = x.coerceAtLeast(4f)
        for (l in lifts) { val ox = l.cx; val oy = l.cy; l.cx = l.x + sn(time * 1.1f + l.p) * l.dx; l.cy = l.y + sn(time * 1.1f + l.p) * l.dy; l.mx = l.cx - ox; l.my = l.cy - oy }
        on?.let { l -> x += l.mx; y += l.my }
        var ny = y + vy * dt; val was = floor; floor = false
        if (vy >= 0) { if (solid(at(x - hw, ny)) || solid(at(x + hw, ny))) { ny = kotlin.math.floor(ny / T) * T; vy = 0f; floor = true } }
        else if (solid(at(x - hw + 0.8f, ny - hh)) || solid(at(x + hw - 0.8f, ny - hh))) { bumpBlock(kotlin.math.floor(x / T).toInt().let { k -> if (solid(at(x, ny - hh))) k else if (solid(at(x - hw, ny - hh))) kotlin.math.floor((x - hw) / T).toInt() else kotlin.math.floor((x + hw) / T).toInt() }, kotlin.math.floor((ny - hh) / T).toInt()); ny = (kotlin.math.floor((ny - hh) / T) + 1) * T + hh; vy = 10f }
        on = null
        if (vy >= 0) for (l in lifts) if (x > l.cx - 2 && x < l.cx + l.w + 2 && y <= l.cy + 2.5f && ny >= l.cy - 1.5f) { ny = l.cy; vy = 0f; floor = true; on = l }
        y = ny; if (was && !floor && vy >= 0) coyote = 0.08f
        when (at(x, y - 1)) { '^' -> ouch(); '|' -> if (vy >= 0) { vy = -168f; floor = false; burst(x - cam, y, YELLOW, 6) } }
        for (oy in floatArrayOf(2f, hh / 2, hh - 1)) for (o2 in floatArrayOf(-2f, 2f)) { val k = kotlin.math.floor((x + o2) / T).toInt(); val r = kotlin.math.floor((y - oy) / T).toInt(); if (r in 0 until H && k in 0 until cols && map[r][k] == 'o') { map[r][k] = '.'; coins++; add(10, k * T + 4 - cam, r * T, YELLOW); if (coins % 50 == 0) { lives++; say("EXTRA LIFE", 50f, 40f) } } }
        if (y > 132) ouch(true)
        for (b in bugs) {
            if (b.x > cam + 120 || b.x < cam - 40) continue
            if (b.dead > 0) { b.dead -= dt; b.y += 40 * dt; if (b.dead <= 0) b.t = -99f; continue }
            b.t += dt
            if (b.k == 2) { b.y += cs(b.t * 2) * 18 * dt; b.x -= 7 * dt }
            else { val n = b.x + b.vx * dt * (if (b.k == 1) 1.4f else 1f); if (solid(at(n + sign(b.vx) * 3.4f, b.y - 3)) || (b.vy == 0f && !solid(at(n + sign(b.vx) * 3, b.y + 3)))) b.vx = -b.vx else b.x = n; b.vy += 200 * dt; b.y += b.vy * dt; if (solid(at(b.x, b.y))) { b.y = kotlin.math.floor(b.y / T) * T; b.vy = 0f }; if (b.y > 125) b.t = -99f }
            for (f in fire) if (hypot(f.x - b.x, f.y - b.y + 4) < 6) { b.dead = 0.6f; f.a = 0f; add(100, b.x - cam, b.y - 8) }
            if (b.dead <= 0 && abs(b.x - x) < 5.6f && y > b.y - 8 && y - hh < b.y) { if (vy > 5 && y < b.y - 2.5f && b.k != 1) { b.dead = 0.6f; vy = if (c.held[0]) -118f else -75f; add(100, b.x - cam, b.y - 8); bump = true; burst(b.x - cam, b.y - 3, WHITE, 6) } else ouch() }
        }
        bugs.removeAll { b -> b.t < -50 }
        for (f in fire) { f.vy += 170 * dt; f.go(dt); f.a -= dt; if (solid(at(f.x, f.y + 1.5f))) f.vy = -50f; if (solid(at(f.x + sign(f.vx) * 2, f.y))) f.a = 0f }
        fire.removeAll { f -> f.a <= 0 || f.x > cam + 110 || f.y > 120 }
        for (d in drops) { d.vy += 180 * dt; if (solid(at(d.x + sign(d.vx) * 3, d.y))) d.vx = -d.vx; d.go(dt); if (solid(at(d.x, d.y + 3.4f)) && d.vy > 0) { d.y = kotlin.math.floor((d.y + 3.4f) / T) * T - 3.4f; d.vy = 0f }; if (hypot(d.x - x, d.y - y + 6) < 8) { d.hp = 0; if (d.k == 1) big = true else flame = true; add(200, d.x - cam, d.y); say(if (d.k == 1) "BIG" else "FIRE POWER", 50f, 34f, YELLOW) } }
        drops.removeAll { d -> d.hp <= 0 || d.y > 130 }
        cam += ((x - 42).coerceIn(0f, cols * T - 100) - cam) * minOf(1f, dt * 8)
        if (x > cols * T - 60) { flag = 1.8f; val up = ((100 - y) * 10).toInt().coerceAtLeast(50); add(up + 300, 50f, 50f, YELLOW); say("LEVEL CLEAR", 50f, 36f); burst(50f, 50f, YELLOW, 30, 70f) }
    }

    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, sky); val night = level == 3 || level == 8 || level == 6
        if (night) for (i in 0..30) p.circle((i * 37f) % 100, (i * 53f) % 70, 0.5f, WHITE) else Scene.clouds(p, cam, time, 0xAAFFFFFF.toInt())
        Scene.hills(p, cam, 0.15f, 92f, 34f, 40f, Person.dark(sky, 0.86f)); Scene.hills(p, cam, 0.35f, 104f, 20f, 26f, Person.dark(sky, 0.74f))
        val g1 = intArrayOf(0xFF55B04E.toInt(), 0xFFE0A34C.toInt(), 0xFF4B7F8C.toInt(), 0xFF6FB45A.toInt(), 0xFFB5563E.toInt(), 0xFF8E6BC1.toInt(), WHITE, 0xFFFF5A36.toInt())[level - 1]; val g2 = intArrayOf(0xFF9A6236.toInt(), 0xFFB0743A.toInt(), 0xFF2D4152.toInt(), 0xFF7F5A34.toInt(), 0xFF6B2F26.toInt(), 0xFF4A3470.toInt(), 0xFF86A9C2.toInt(), 0xFF2A0D14.toInt())[level - 1]
        val k0 = (cam / T).toInt().coerceAtLeast(0)
        for (k in k0 - 1..k0 + 13) for (r in 0 until H) {
            val kk = k.coerceIn(0, cols - 1); if (kk != k) continue
            val ch = map[r][k]; val sx = k * T - cam; val sy = r * T - (bumps[r * cols + k]?.let { sn(it / 0.2f * pi) * 2.4f } ?: 0f)
            when (ch) {
                '#' -> { p.rect(sx, sy, T + 0.2f, T + 0.2f, g2); if (r > 0 && map[r - 1][k] != '#') { p.rect(sx, sy, T + 0.2f, 2.6f, g1); p.circle(sx + 2, sy + 2.6f, 1.4f, g1); p.circle(sx + 6, sy + 2.6f, 1.4f, g1) } else p.circle(sx + 3 + (k * 7 % 4), sy + 4, 0.8f, Person.dark(g2, 0.85f)) }
                'B' -> { p.rect(sx + 0.2f, sy + 0.2f, T - 0.4f, T - 0.4f, 0xFFC86F3C.toInt(), 0.8f); p.line(sx + 0.5f, sy + 4, sx + 7.5f, sy + 4, 0xFF8F4722.toInt(), 0.6f); p.line(sx + 4, sy + 0.6f, sx + 4, sy + 4, 0xFF8F4722.toInt(), 0.6f); p.line(sx + 2, sy + 4, sx + 2, sy + 7.4f, 0xFF8F4722.toInt(), 0.6f); p.line(sx + 6, sy + 4, sx + 6, sy + 7.4f, 0xFF8F4722.toInt(), 0.6f) }
                '?' -> { p.rect(sx + 0.2f, sy + 0.2f, T - 0.4f, T - 0.4f, 0xFFF2A900.toInt(), 1.2f); p.rect(sx + 1.2f, sy + 1.2f, T - 2.4f, T - 2.4f, 0xFFFFD34D.toInt(), 1f); p.text("?", sx + 4, sy + 4, 6f, 0xFFB06E00.toInt()) }
                'u' -> p.rect(sx + 0.2f, sy + 0.2f, T - 0.4f, T - 0.4f, 0xFF8A6A48.toInt(), 1.2f)
                'P' -> { p.rect(sx + 0.6f, sy, T - 1.2f, T + 0.2f, 0xFF2F9E5A.toInt()); p.rect(sx + 1.6f, sy, 1.6f, T, 0xFF6FD08D.toInt()); if (r > 0 && map[r - 1][k] != 'P') p.rect(sx - 0.4f, sy, T + 0.8f, 3f, 0xFF2F9E5A.toInt(), 0.8f) }
                'o' -> { val w = abs(cs(time * 4 + k)) * 2.4f + 0.4f; p.rect(sx + 4 - w, sy + 1.4f, w * 2, 5.4f, 0xFFF2A900.toInt(), w); p.rect(sx + 4 - w * 0.6f, sy + 2.4f, w * 1.2f, 3.4f, 0xFFFFDC6B.toInt(), w * 0.6f) }
                '^' -> for (i in 0..2) p.poly(0xFFD7DEE8.toInt(), sx + i * 2.66f, sy + T, sx + i * 2.66f + 1.33f, sy + 2.6f, sx + i * 2.66f + 2.66f, sy + T)
                '|' -> { p.rect(sx + 0.8f, sy + 5f, T - 1.6f, 3f, GREY, 0.6f); p.rect(sx + 0.4f, sy + 3f, T - 0.8f, 2.2f, RED, 1f) }
            }
        }
        for (l in lifts) { p.rect(l.cx - cam, l.cy, l.w, 3.4f, 0xFFB0662E.toInt(), 1.4f); p.rect(l.cx - cam, l.cy, l.w, 1.4f, 0xFFE39A55.toInt(), 0.7f) }
        val fx = cols * T - 56 - cam; p.line(fx, 96f, fx, 42f, 0xFFE8ECF2.toInt(), 1.2f); p.circle(fx, 41f, 1.8f, YELLOW); p.poly(RED, fx, 44f, fx + 13 + sn(time * 4) * 1.5f, 49f, fx, 54f); val hx = fx + 26; p.rect(hx, 76f, 22f, 20f, 0xFFB98B5E.toInt()); p.poly(0xFF8F3F2E.toInt(), hx - 3, 76f, hx + 11, 64f, hx + 25, 76f); p.rect(hx + 8, 84f, 7f, 12f, 0xFF4E2F1E.toInt(), 3f)
        for (d in drops) if (d.k == 1) { p.rect(d.x - cam - 2, d.y - 0.5f, 4f, 4f, CREAM, 1.2f); p.arc(d.x - cam, d.y, 2f, 180f, 180f, RED, 3.4f); p.circle(d.x - cam, d.y - 2, 0.9f, WHITE) } else { p.circle(d.x - cam, d.y, 3.2f, ORANGE); p.circle(d.x - cam, d.y, 1.6f, YELLOW) }
        for (b in bugs) if (b.x < cam + 110) { val sx = b.x - cam; val sq = if (b.dead > 0) 0.35f else 1f; val c0 = intArrayOf(0xFF8C4A2F.toInt(), 0xFF6E3B8F.toInt(), 0xFFE0552E.toInt())[b.k]; if (b.k == 1) for (i in -2..2) p.poly(0xFF3A1E4E.toInt(), sx + i * 1.6f - 1, b.y - 5, sx + i * 1.6f, b.y - 8.6f, sx + i * 1.6f + 1, b.y - 5); p.rect(sx - 4, b.y - 7 * sq, 8f, 6 * sq, c0, 3f * sq); p.circle(sx - 1.6f, b.y - 4.4f * sq, 1.1f, WHITE); p.circle(sx + 1.6f, b.y - 4.4f * sq, 1.1f, WHITE); p.circle(sx - 1.6f + sign(b.vx) * 0.4f, b.y - 4.2f * sq, 0.5f, INK); p.circle(sx + 1.6f + sign(b.vx) * 0.4f, b.y - 4.2f * sq, 0.5f, INK); if (b.k == 2) { val f = sn(time * 22) * 3; p.poly(0xCCFFE3B0.toInt(), sx - 3, b.y - 5, sx - 9, b.y - 8 - f, sx - 8, b.y - 4); p.poly(0xCCFFE3B0.toInt(), sx + 3, b.y - 5, sx + 9, b.y - 8 - f, sx + 8, b.y - 4) } else { val q = sn(time * 10 + b.x); p.rect(sx - 4 + q, b.y - 1.6f, 3.4f, 1.8f, INK, 0.9f); p.rect(sx + 0.6f - q, b.y - 1.6f, 3.4f, 1.8f, INK, 0.9f) } }
        for (f in fire) { p.circle(f.x - cam, f.y, 1.9f, ORANGE); p.circle(f.x - cam, f.y, 1f, YELLOW) }
        if (safe <= 0 || (time * 14).toInt() % 2 == 0 || dead > 0) Person.draw(p, x - cam, y, if (big) 17f else 12.5f, dir, if (flame) Look(top = WHITE, legs = RED, hair = 0xFF2A1810.toInt(), helmet = true) else Look(top = 0xFFE8A200.toInt(), legs = 0xFF2E6BFF.toInt(), hair = 0xFF8F3F2E.toInt(), helmet = true), walk, abs(vx) > 3, !floor)
        p.circle(5f, 8f, 2f, YELLOW); p.text("$coins", 9f, 8f, 5f, WHITE, -1)
        if (banner > 0) { p.text("LEVEL $level", 50f, 36f, 13f, WHITE) }
        c.draw(p)
    }
}

/** Find the right person in the crowd from a description, then take one clean shot. */
class SniperMission : Game(0xFF1B2230.toInt(), "Read the order, drag to look, press FIRE. Never hit the wrong person") {
    private class P(var x: Float, val row: Int, val top: Int, val hat: Int, val bag: Boolean, val beard: Boolean, var v: Float) { var fallen = 0f; var run = false }
    private val folk = ArrayList<P>()
    private var target: P? = null
    private var sx = 75f
    private var sy = 92f
    private var wind = 0f
    private var bullets = 3
    private var level = 1
    private var flash = 0f
    private var msg = 2.2f
    private var done = 0f
    private var good = false
    private var mx = 0f
    private var my = 0f
    private val rows = floatArrayOf(66f, 96f, 126f)
    private val W = 150f
    private val HATS = listOf("no hat" to 0, "a red cap" to RED, "a yellow cap" to YELLOW, "a blue cap" to BLUE)
    private val TOPS = listOf("red" to RED, "green" to GREEN, "blue" to BLUE, "white" to 0xFFE9ECF2.toInt(), "purple" to PURPLE, "orange" to ORANGE)

    init { lives = 3; deal() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 20); deal() }

    private fun deal() {
        folk.clear(); val n = 22 + minOf(level, 10) * 2; val seen = HashSet<Int>()
        while (folk.size < n) { val t = ri(6); val h = ri(4); val b = ri(2); val e = ri(2); val key = t * 100 + h * 10 + b * 2 + e; val tgt = folk.isEmpty(); if (!tgt && key in seen && key == seen.first()) continue; seen.add(key); if (!tgt && folk[0].let { o -> o.top == TOPS[t].second && o.hat == HATS[h].second && o.bag == (b == 1) && o.beard == (e == 1) }) continue; folk.add(P(r(10f, W - 10), ri(3), TOPS[t].second, HATS[h].second, b == 1, e == 1, (if (chance(0.5f)) 1 else -1) * r(2f, 4f + level * 0.7f))) }
        target = folk[0]; folk.shuffle(rnd); wind = if (level < 3) 0f else r(-3f, 3f) * minOf(2f, 0.6f + level * 0.12f); bullets = 3; msg = 2.6f; done = 0f; left = 45f
    }

    override fun down(x: Float, y: Float) { mx = x; my = y; if (x > 72 && y > 124) shoot() }
    override fun move(x: Float, y: Float) { sx = (sx + (x - mx) * 1.1f).coerceIn(10f, W - 10); sy = (sy + (y - my) * 0.9f).coerceIn(40f, 140f); mx = x; my = y }

    private fun sway() = Pair(sn(time * 1.3f) * 1.1f + sn(time * 2.9f) * 0.5f, cs(time * 1.7f) * 1.0f)

    private fun shoot() {
        if (done > 0 || flash > 0 || msg > 0) return
        flash = 0.25f; bump = true; shake = 0.5f; bullets--
        val (ox, oy) = sway(); val hx = sx + ox + wind; val hy = sy + oy
        val hitP = folk.filter { it.fallen <= 0 && abs(it.x - hx) < 3.2f && hy > rows[it.row] - 19 && hy < rows[it.row] }.maxByOrNull { it.row }
        if (hitP != null) { hitP.fallen = 0.01f; if (hitP === target) { val head = hy < rows[hitP.row] - 12.5f; good = true; done = 2f; add((if (head) 300 else 150) + left.toInt() * 5, 50f, 60f, YELLOW); say(if (head) "PERFECT" else "TARGET DOWN", 50f, 48f) } else { good = false; done = 2f; hurt(); say("WRONG PERSON", 50f, 48f, RED) } }
        else { for (f in folk) { f.run = true; f.v = sign(f.v) * (abs(f.v) + 5) }; if (bullets <= 0) { good = false; done = 1.6f; hurt(); say("OUT OF BULLETS", 50f, 48f, RED) } else say("MISSED", 50f, 48f) }
    }

    override fun step(dt: Float) {
        flash -= dt; if (msg > 0) { msg -= dt; left += dt }
        for (f in folk) { if (f.fallen > 0) f.fallen = minOf(1f, f.fallen + dt * 3) else { f.x += f.v * dt; if (f.x < 6 || f.x > W - 6) f.v = -f.v; if (chance(0.004f)) f.v = -f.v } }
        if (done > 0) { done -= dt; left += dt; if (done <= 0) { if (good) { level++; reached = level }; deal() } }
        if (sx > W - 12) sx = W - 12
    }

    private fun scene(p: Pen, ox: Float, oy: Float, z: Float) {
        fun X(v: Float) = 50 + (v - ox) * z
        fun Y(v: Float) = 80 + (v - oy) * z
        p.rect(-60f, -80f, 220f, 330f, 0xFFB7C9D6.toInt())
        for (i in -1..7) { val bx = i * 27f - 4; val bh = 44f + 14 * abs(sn(i * 3.7f)); p.rect(X(bx), Y(62 - bh), 25 * z, bh * z, intArrayOf(0xFFCFA98A.toInt(), 0xFF9FB0C0.toInt(), 0xFFD9C7A0.toInt())[(i + 3) % 3]); var wy = 62 - bh + 4; while (wy < 54) { for (k in 0..3) p.rect(X(bx + 3 + k * 5.4f), Y(wy), 3.2f * z, 5f * z, 0xFF51677B.toInt()); wy += 9 }; p.rect(X(bx + 2), Y(55f), 20 * z, 4 * z, BRIGHT[(i + 6) % 6]) }
        for ((i, r) in rows.withIndex()) { p.rect(X(-20f), Y(r - 4), 270 * z, 40 * z, intArrayOf(0xFF9A948A.toInt(), 0xFF868079.toInt(), 0xFF726C66.toInt())[i]); p.rect(X(-20f), Y(r - 4), 270 * z, 0.8f * z, 0x44FFFFFF)
            for (f in folk) if (f.row == i) { val fx = X(f.x); val fy = Y(r); val s = 19 * z; val k = Look(top = f.top, legs = 0xFF39414F.toInt(), hair = if (f.hat != 0) f.hat else 0xFF241812.toInt(), helmet = f.hat != 0, beard = f.beard)
                if (f.fallen > 0) p.turn(88f * f.fallen, fx, fy) { Person.draw(p, fx, fy, s, 1, k, 0f, false) } else { if (f.bag) p.rect(fx - s * 0.2f * sign(f.v) - s * 0.09f, fy - s * 0.74f, s * 0.2f, s * 0.28f, 0xFF6B3F22.toInt(), s * 0.05f); Person.draw(p, fx, fy, s, if (f.v > 0) 1 else -1, k, time * (if (f.run) 12 else 7) + f.x * 0f + f.row, true) } } }
    }

    override fun paint(p: Pen) {
        val (ox, oy) = sway(); scene(p, sx + ox, sy + oy, 1.8f)
        // the scope: everything outside the circle is dark
        p.ring(50f, 80f, 141f, 0xFF07090D.toInt(), 200f)
        p.ring(50f, 80f, 41f, 0xFF20242C.toInt(), 2.4f)
        p.line(50f, 40f, 50f, 72f, INK, 0.5f); p.line(50f, 88f, 50f, 120f, INK, 0.5f); p.line(10f, 80f, 42f, 80f, INK, 0.5f); p.line(58f, 80f, 90f, 80f, INK, 0.5f); for (i in 1..4) { p.line(50 + i * 5f, 79f, 50 + i * 5f, 81f, INK, 0.4f); p.line(50 - i * 5f, 79f, 50 - i * 5f, 81f, INK, 0.4f) }; p.circle(50f, 80f, 0.7f, RED)
        p.rect(4f, 3f, 92f, 27f, 0xFFF3E9D2.toInt(), 3f); p.text("MISSION $level", 50f, 7.5f, 4.2f, 0xFF8A6A3A.toInt())
        target?.let { t -> p.text("${TOPS.first { it.second == t.top }.first} shirt, ${HATS.first { it.second == t.hat }.first}", 50f, 15f, 5.4f, INK); p.text("${if (t.bag) "with a bag" else "no bag"}, ${if (t.beard) "beard" else "no beard"}", 50f, 23f, 5.4f, INK) }
        if (wind != 0f) { p.text("Wind", 10f, 128f, 4f, WHITE, -1); val q = wind * 3; p.line(16f, 136f, 16f + q, 136f, SKY, 1.4f); p.poly(SKY, 16f + q + sign(q) * 3, 136f, 16f + q, 133.6f, 16f + q, 138.4f) }
        for (i in 0 until bullets) p.rect(44f + i * 5, 132f, 2.6f, 8f, 0xFFE3B23C.toInt(), 1.2f)
        p.circle(84f, 136f, 11f, RED); p.text("FIRE", 84f, 136f, 5f, WHITE)
        if (flash > 0.15f) p.rect(-60f, -60f, 220f, 280f, 0x88FFFFFF.toInt())
    }
}

/** Guard the flag against waves of tanks in a town of bricks. */
class TankBattle : PadGame(0xFF23201C.toInt(), "Drive with the stick, shoot the enemy tanks, guard your flag", "FIRE") {
    private class Tank(var x: Float, var y: Float, var d: Int, val foe: Boolean, var kind: Int) { var hp = if (kind == 2) 3 else 1; var cool = 1f; var turn = 0f; var safe = 1.2f; var track = 0f }
    private val N = 13
    private val S = 8f
    private val OX = -2f
    private val OY = 6f
    private var g = IntArray(N * N)
    private var me = Tank(0f, 0f, 0, false, 0)
    private val foes = ArrayList<Tank>()
    private val shots = ArrayList<Ob>()
    private var waiting = 0
    private var spawn = 0f
    private var level = 1
    private var banner = 2f
    private var power = 0
    private var gift: Ob? = null
    private var freeze = 0f
    private var base = true
    private var clear = 0f
    private val DX = intArrayOf(0, 1, 0, -1)
    private val DY = intArrayOf(-1, 0, 1, 0)

    init { lives = 3; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 30); build() }

    /** 0 open, 1 brick, 2 steel, 3 water, 4 bush. */
    private fun build() {
        val q = java.util.Random(77L + level); g = IntArray(N * N)
        for (r in 1 until N - 1) for (k in 0..6) { val v = q.nextFloat(); val t = if (r % 2 == 0 || k % 2 == 0) { if (v < 0.42f) 1 else if (v < 0.47f) 2 else if (v < 0.52f && level > 1) 3 else if (v < 0.60f) 4 else 0 } else if (v < 0.12f) 1 else 0; g[r * N + k] = t; g[r * N + N - 1 - k] = t }
        for (r in N - 2 until N) for (k in 5..7) g[r * N + k] = 1
        g[(N - 1) * N + 6] = 5; for (k in intArrayOf(0, 6, 12)) { g[k] = 0; g[N + k] = 0 }; for (k in 3..4) { g[(N - 1) * N + k] = 0; g[(N - 2) * N + k] = 0 }
        me = Tank(4f, 12f, 0, false, 0); foes.clear(); shots.clear(); waiting = 6 + level * 2; spawn = 0.5f; banner = 2f; gift = null; freeze = 0f; base = true; clear = 0f
    }

    private fun free(t: Tank, x: Float, y: Float): Boolean {
        if (x < 0 || y < 0 || x > N - 1 || y > N - 1) return false
        for (ax in 0..1) for (ay in 0..1) { val k = (x + 0.08f + ax * 0.84f).toInt(); val r = (y + 0.08f + ay * 0.84f).toInt(); if (k !in 0 until N || r !in 0 until N || g[r * N + k] in intArrayOf(1, 2, 3, 5)) return false }
        for (o in foes + me) if (o !== t && abs(o.x - x) < 0.9f && abs(o.y - y) < 0.9f && !(abs(o.x - t.x) < 0.9f && abs(o.y - t.y) < 0.9f)) return false
        return true
    }

    private fun drive(t: Tank, d: Int, v: Float, dt: Float): Boolean {
        if (d != t.d) { if (d % 2 != t.d % 2) { t.x = kotlin.math.round(t.x * 2) / 2; t.y = kotlin.math.round(t.y * 2) / 2 }; t.d = d }
        val nx = t.x + DX[d] * v * dt; val ny = t.y + DY[d] * v * dt; t.track += dt * v
        if (free(t, nx, ny)) { t.x = nx; t.y = ny; return true }
        // slide into a gap when nearly lined up
        val rx = kotlin.math.round(t.x); val ry = kotlin.math.round(t.y)
        if (d % 2 == 0 && abs(rx - t.x) in 0.02f..0.6f && free(t, rx, ny)) { t.x += sign(rx - t.x) * minOf(abs(rx - t.x), v * dt); return true }
        if (d % 2 == 1 && abs(ry - t.y) in 0.02f..0.6f && free(t, nx, ry)) { t.y += sign(ry - t.y) * minOf(abs(ry - t.y), v * dt); return true }
        return false
    }

    private fun fire(t: Tank) { val v = if (t.foe) 6.5f + (if (t.kind == 1) 3 else 0) else 9f + power * 1.5f; shots.add(Ob(t.x + 0.5f + DX[t.d] * 0.5f, t.y + 0.5f + DY[t.d] * 0.5f, DX[t.d] * v, DY[t.d] * v, 0.12f, if (t.foe) 1 else 0, hp = if (!t.foe && power >= 2) 2 else 1)) }

    override fun step(dt: Float) {
        c.step(); banner -= dt; freeze -= dt; me.safe -= dt; me.cool -= dt
        if (clear > 0) { clear -= dt; if (clear <= 0) { level++; reached = level; build() }; return }
        if (!base) { over = true; verdict = "The flag fell on level $level"; return }
        if (hypot(c.x, c.y) > 0.35f) drive(me, if (abs(c.x) > abs(c.y)) (if (c.x > 0) 1 else 3) else if (c.y > 0) 2 else 0, 3.4f, dt)
        if (c.held[0] && me.cool <= 0 && shots.count { it.k == 0 } < 1 + power) { fire(me); me.cool = 0.28f }
        spawn -= dt; if (waiting > 0 && foes.size < minOf(6, 3 + level / 2) && spawn <= 0) { val k = intArrayOf(0, 6, 12)[ri(3)]; if (foes.none { abs(it.x - k) < 1.2f && it.y < 1.4f }) { foes.add(Tank(k.toFloat(), 0f, 2, true, if (chance(0.12f + level * 0.04f)) 2 else if (chance(0.3f)) 1 else 0)); waiting--; spawn = 2.2f } }
        for (t in foes) { t.safe -= dt; if (freeze > 0) continue; t.cool -= dt; t.turn -= dt
            var d = t.d; if (t.turn <= 0) { t.turn = r(0.6f, 1.8f); d = if (chance(0.5f)) (if (chance(0.5f)) (if (t.y < 11.5f) 2 else if (t.x > 6) 3 else 1) else if (abs(me.x - t.x) > abs(me.y - t.y)) (if (me.x > t.x) 1 else 3) else if (me.y > t.y) 2 else 0) else ri(4) }
            if (!drive(t, d, if (t.kind == 1) 3.2f else 2f, dt)) { if (chance(0.06f)) t.turn = 0f }
            val lined = (abs(t.x - me.x) < 0.6f && (if (me.y > t.y) 2 else 0) == t.d) || (abs(t.y - me.y) < 0.6f && (if (me.x > t.x) 1 else 3) == t.d)
            if (t.cool <= 0) { fire(t); t.cool = if (lined) 0.8f else r(1f, 2.2f) } }
        for (s in shots) { s.go(dt); val k = kotlin.math.floor(s.x).toInt(); val r = kotlin.math.floor(s.y).toInt()
            if (k !in 0 until N || r !in 0 until N) { s.hp = 0; continue }
            val sxx = OX + s.x * S; val syy = OY + s.y * S
            when (g[r * N + k]) { 1 -> { g[r * N + k] = 0; s.hp = 0; burst(sxx, syy, 0xFFC86F3C.toInt(), 8, 30f) }; 2 -> { if (s.hp > 1) g[r * N + k] = 0; s.hp = 0; burst(sxx, syy, GREY, 5, 25f) }; 5 -> { base = false; s.hp = 0; burst(sxx, syy, ORANGE, 40, 70f); shake = 1f; bump = true } }
            if (s.hp <= 0) continue
            if (s.k == 0) { for (t in foes) if (abs(s.x - t.x - 0.5f) < 0.52f && abs(s.y - t.y - 0.5f) < 0.52f) { s.hp = 0; t.hp--; if (t.hp <= 0) { add(100 + t.kind * 100, sxx, syy); burst(sxx, syy, ORANGE, 22, 60f); t.cool = -99f; bump = true; if (chance(0.22f)) gift = Ob(ri(13).toFloat(), (2 + ri(8)).toFloat(), k = ri(5)) } else burst(sxx, syy, WHITE, 5); break }
                for (o in shots) if (o.k == 1 && o.hp > 0 && hypot(o.x - s.x, o.y - s.y) < 0.4f) { o.hp = 0; s.hp = 0 } }
            else if (abs(s.x - me.x - 0.5f) < 0.48f && abs(s.y - me.y - 0.5f) < 0.48f) { s.hp = 0; if (me.safe <= 0) { burst(sxx, syy, RED, 24, 60f); power = maxOf(0, power - 1); hurt(); me = Tank(4f, 12f, 0, false, 0).also { it.safe = 2.5f } } } }
        shots.removeAll { it.hp <= 0 }; foes.removeAll { it.cool < -50 }
        gift?.let { b -> if (abs(b.x - me.x) < 0.8f && abs(b.y - me.y) < 0.8f) { gift = null; add(200, 50f, 50f, YELLOW); when (b.k) { 0 -> { power = minOf(2, power + 1); say("BETTER GUN", 50f, 40f) }; 1 -> { for (t in foes) { t.cool = -99f; add(50, OX + t.x * S, OY + t.y * S) }; shake = 1f; say("BOMB", 50f, 40f) }; 2 -> { freeze = 7f; say("FREEZE", 50f, 40f) }; 3 -> { lives++; say("EXTRA LIFE", 50f, 40f) }; else -> { me.safe = 9f; say("SHIELD", 50f, 40f) } } } }
        foes.removeAll { it.cool < -50 }
        if (waiting == 0 && foes.isEmpty()) { clear = 1.8f; add(300, 50f, 50f, YELLOW); say("LEVEL CLEAR", 50f, 40f) }
    }

    private fun tank(p: Pen, t: Tank, c1: Int) {
        val x = OX + t.x * S + S / 2; val y = OY + t.y * S + S / 2
        p.turn(t.d * 90f, x, y) { p.rect(x - 3.7f, y - 3.6f, 2f, 7.2f, Person.dark(c1, 0.5f), 0.6f); p.rect(x + 1.7f, y - 3.6f, 2f, 7.2f, Person.dark(c1, 0.5f), 0.6f); for (i in 0..3) { val q = ((t.track * 4 + i * 1.8f) % 7.2f) - 3.6f; p.rect(x - 3.7f, y + q, 2f, 0.5f, INK); p.rect(x + 1.7f, y + q, 2f, 0.5f, INK) }; p.rect(x - 2.5f, y - 2.9f, 5f, 6f, c1, 1f); p.rect(x - 0.6f, y - 5f, 1.2f, 5f, Person.dark(c1, 0.6f), 0.5f); p.circle(x, y + 0.3f, 1.7f, Person.dark(c1, 0.8f)) }
        if (t.safe > 0 && !t.foe) p.ring(x, y, 5f + sn(time * 12) * 0.5f, 0xCC66F2FF.toInt(), 0.7f)
    }

    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, 0xFF17150F.toInt()); p.rect(OX, OY, N * S, N * S, 0xFF2E2B24.toInt())
        for (r in 0 until N) for (k in 0 until N) { val x = OX + k * S; val y = OY + r * S; when (g[r * N + k]) { 1 -> { p.rect(x, y, S, S, 0xFFB4592F.toInt()); for (i in 0..1) { p.line(x, y + 4f * i + 0.2f, x + S, y + 4f * i + 0.2f, 0xFF6E2F16.toInt(), 0.5f); p.line(x + 2 + i * 4, y + 4 * i, x + 2 + i * 4, y + 4 * i + 4, 0xFF6E2F16.toInt(), 0.5f) } }; 2 -> { p.rect(x + 0.2f, y + 0.2f, S - 0.4f, S - 0.4f, 0xFFB9C0C9.toInt(), 0.6f); p.rect(x + 2, y + 2, 4f, 4f, 0xFFE6EAEF.toInt()) }; 3 -> { p.rect(x, y, S, S, 0xFF2C6FB0.toInt()); p.line(x + 1, y + 3 + sn(time * 3 + k) * 0.6f, x + 6, y + 3 - sn(time * 3 + k) * 0.6f, 0xFF7CC6F5.toInt(), 0.6f) }; 5 -> if (base) { p.line(x + 2.4f, y + 7.4f, x + 2.4f, y + 1, WHITE, 0.8f); p.poly(RED, x + 2.6f, y + 1, x + 7, y + 2.8f, x + 2.6f, y + 4.6f) } } }
        for (t in foes) tank(p, t, if (freeze > 0) 0xFF9CC7E8.toInt() else intArrayOf(0xFFB7B0A0.toInt(), 0xFFD98A3D.toInt(), 0xFFC23B3B.toInt())[t.kind]); tank(p, me, 0xFFE3B23C.toInt())
        for (s in shots) p.circle(OX + s.x * S, OY + s.y * S, 1f, WHITE)
        for (r in 0 until N) for (k in 0 until N) if (g[r * N + k] == 4) { val x = OX + k * S; val y = OY + r * S; for (i in 0..3) p.circle(x + 2 + (i % 2) * 4, y + 2 + (i / 2) * 4, 2.5f, if (i % 2 == 0) 0xE63E7D3A.toInt() else 0xE62F6A34.toInt()) }
        gift?.let { if ((time * 5).toInt() % 4 != 0) { val x = OX + it.x * S; val y = OY + it.y * S; p.rect(x, y, S, S, WHITE, 1.6f); p.text(arrayOf("★", "B", "F", "+1", "S")[it.k], x + 4, y + 4, 4.4f, RED) } }
        p.text("Enemies ${waiting + foes.size}", 2f, 2.4f, 4.2f, WHITE, -1); p.text("Level $level", 98f, 2.4f, 4.2f, WHITE, 1)
        if (banner > 0) p.text("LEVEL $level", 50f, 56f, 14f, WHITE)
        c.draw(p)
    }
}
