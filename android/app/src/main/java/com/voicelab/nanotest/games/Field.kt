package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sign

/** Fly a jet across six missions: guns for aircraft, bombs for the marked targets, a warship at the end. */
class JetStrike : PadGame(0xFF6FB6D6.toInt(), "Guns hit aircraft, bombs hit the ground. Destroy the marked targets, then the warship", "GUN", "BOMB") {
    private val foes = ArrayList<Ob>()
    private val shots = ArrayList<Ob>()
    private val bombs = ArrayList<Ob>()
    private val bad = ArrayList<Ob>()
    private val gifts = ArrayList<Ob>()
    private var y = 40f
    private var x = 20f
    private var cam = 0f
    private var level = 1
    private var hp = 100f
    private var cool = 0f
    private var bcool = 0f
    private var power = 1
    private var need = 0
    private var boss: Ob? = null
    private var banner = 2f
    private var end = 0f
    private var spawn = 1f
    init { lives = 3; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 6); build() }
    private fun gy(q: Float) = 100f - 7 * abs(sn(q * 0.021f + level)) - 4 * abs(sn(q * 0.057f))
    private fun build() { foes.clear(); shots.clear(); bombs.clear(); bad.clear(); gifts.clear(); cam = 0f; y = 40f; x = 20f; hp = 100f; boss = null; end = 0f; banner = 2f; val n = 6 + level * 2; for (i in 0 until n) { val q = 130f + i * 75 + r(0f, 30f); foes.add(Ob(q, gy(q), r = 5f, k = 10 + ri(3), hp = 1)); val z = q + 35; if (chance(0.6f)) foes.add(Ob(z, gy(z), r = 4f, k = 20, hp = 2)) }; need = maxOf(3, n * 2 / 3); sky = intArrayOf(0xFF6FB6D6.toInt(), 0xFFF2B766.toInt(), 0xFF2A2F52.toInt(), 0xFF9ED9C6.toInt(), 0xFFE8806A.toInt(), 0xFF26324A.toInt())[level - 1] }
    private fun hit(d: Float) { hp -= d; shake = 0.4f; if (hp <= 0) { burst(x, y, ORANGE, 30, 70f); hurt(); hp = 100f; power = 1; y = 30f } }
    override fun step(dt: Float) {
        c.step(); banner -= dt; cool -= dt; bcool -= dt
        if (end > 0) { end -= dt; if (end <= 0) { if (level == 6) { over = true; verdict = "All missions done"; return }; level++; reached = level; build() }; return }
        val sp = 26f + level; cam += (if (boss == null) sp else 8f) * dt; x = (x + c.x * 40 * dt).coerceIn(8f, 80f); y = (y + c.y * 46 * dt).coerceIn(6f, 106f)
        if (y > gy(cam + x) - 3) { y = gy(cam + x) - 6; hit(25f) }
        if (c.held[0] && cool <= 0) { cool = 0.13f; for (i in 0 until power) shots.add(Ob(x + 8, y + (i - (power - 1) / 2f) * 3, 130f, 0f, 1f)) }
        if (c.hit[1] && bcool <= 0) { bcool = 0.45f; bombs.add(Ob(x, y + 3, 14f, 10f, 1.8f)) }
        spawn -= dt; if (spawn <= 0 && boss == null) { spawn = r(1.1f, 2.2f) - level * 0.1f; foes.add(Ob(cam + 110, r(10f, 70f), -r(8f, 22f), 0f, 4f, ri(2), hp = 1 + ri(2), a = r(0f, 6f))) }
        for (f in foes) { if (f.x > cam + 115) continue; f.a += dt; if (f.k < 10) { f.x += f.vx * dt; f.y = (f.y + sn(f.a * 2) * 12 * dt).coerceAtMost(gy(f.x) - 8); if (f.a % 1.6f < dt) bad.add(Ob(f.x - 4, f.y, -50f, 0f, 1.2f)) } else if (f.k == 20 && f.a % 1.8f < dt) { val dx = cam + x - f.x; val dy = y - f.y; val d = hypot(dx, dy); bad.add(Ob(f.x, f.y - 5, dx / d * 36, dy / d * 36, 1.2f)) }; if (f.k < 10 && abs(f.x - cam - x) < 8 && abs(f.y - y) < 5) { f.hp = 0; hit(30f); burst(f.x - cam, f.y, ORANGE) } }
        for (s in shots) { s.go(dt); for (f in foes) if (f.hp > 0 && abs(f.x - cam - s.x) < f.r + 2 && abs(f.y - 2 - s.y) < f.r + 1 && (f.k < 10 || f.k == 20)) { s.x = 999f; f.hp--; if (f.hp <= 0) boom(f) }; boss?.let { b -> if (abs(b.x - s.x) < 16 && s.y > b.y - 12 && s.y < b.y + 6) { s.x = 999f; b.hp--; burst(b.x - 10, s.y.coerceAtLeast(b.y - 8), YELLOW, 3, 20f) } } }
        for (b in bombs) { b.vy += 90 * dt; b.vx *= 1 - dt * 0.5f; b.go(dt); boss?.let { q -> if (abs(q.x - b.x) < 18 && b.y > q.y - 6) { b.r = 0f; q.hp -= 6; burst(b.x, b.y, ORANGE, 16) } }; if (b.r > 0 && b.y > gy(cam + b.x)) { b.r = 0f; burst(b.x, b.y, ORANGE, 18, 50f); for (f in foes) if (f.hp > 0 && f.k >= 10 && abs(f.x - cam - b.x) < 11) { f.hp = 0; boom(f) } } }
        for (b in bad) { b.go(dt); if (abs(b.x - cam - x) < 6 && abs(b.y - y) < 3.4f) { b.r = 0f; hit(12f) } }
        for (g in gifts) { g.y += 6 * dt; if (abs(g.x - cam - x) < 8 && abs(g.y - y) < 7) { g.r = 0f; if (g.k == 0) { power = minOf(3, power + 1); say("MORE GUNS", 50f, 30f, YELLOW) } else { hp = minOf(100f, hp + 40); say("REPAIR", 50f, 30f, GREEN) } } }
        shots.removeAll { it.x > 110 }; bombs.removeAll { it.r <= 0f || it.y > 120 }; bad.removeAll { it.r <= 0f || it.x < cam - 10 || it.y < -10 || it.y > 116 || it.x > cam + 130 }; gifts.removeAll { it.r <= 0f || it.x < cam - 10 || it.y > 110 }; foes.removeAll { it.hp <= 0 || it.x < cam - 12 }
        if (boss == null && (need <= 0 || foes.none { it.k in 10..12 })) { boss = Ob(84f, 92f, hp = 50 + level * 15); banner = 1.5f; bad.clear() }
        boss?.let { b -> b.a += dt; b.x = 80 + sn(time * 0.7f) * 10; if (b.a > 0.9f - level * 0.06f) { b.a = 0f; if (chance(0.5f)) for (i in -1..1) { val dx = x - b.x; val dy = y - b.y; val d = hypot(dx, dy); bad.add(Ob(cam + b.x - 8, b.y - 8, dx / d * 40 + i * 5, dy / d * 40 + i * 9, 1.3f)) } else for (i in 0..3) bad.add(Ob(cam + b.x, b.y - 10, -20f - i * 12, -34f, 1.4f)) }; if (b.hp <= 0) { burst(b.x, b.y, ORANGE, 60, 90f); shake = 1f; add(800, 50f, 50f, YELLOW); if (need > 0) say("SOME TARGETS LEFT", 50f, 40f) else say("MISSION DONE", 50f, 40f, YELLOW); boss = null; end = 2.4f } }
    }
    private fun boom(f: Ob) { burst(f.x - cam, f.y - 3, ORANGE, 18, 55f); add(if (f.k in 10..12) 100 else 60, f.x - cam, f.y - 8); bump = true; if (f.k in 10..12) need-- else if (chance(0.22f)) gifts.add(Ob(f.x, f.y, r = 4f, k = if (chance(0.5f)) 0 else 1)) }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, sky); Scene.clouds(p, cam, time, 0x66FFFFFF); Scene.hills(p, cam, 0.25f, 96f, 34f, 36f, Person.dark(sky, 0.82f)); Scene.hills(p, cam, 0.5f, 104f, 22f, 26f, Person.dark(sky, 0.68f))
        val g = intArrayOf(0xFF4E8A4A.toInt(), 0xFFC98A45.toInt(), 0xFF39405E.toInt(), 0xFF3F8A6A.toInt(), 0xFF8A4A34.toInt(), 0xFF2F3A4A.toInt())[level - 1]; var q = -4f; while (q < 104) { p.poly(g, q, gy(cam + q), q + 4.2f, gy(cam + q + 4), q + 4.2f, 116f, q, 116f); q += 4 }
        for (f in foes) { val s = f.x - cam; if (s > 112) continue; when (f.k) { 10 -> { p.rect(s - 5, f.y - 8, 10f, 8f, 0xFF7B4B2E.toInt(), 1f); p.poly(0xFF5B3320.toInt(), s - 6, f.y - 8, s, f.y - 13, s + 6, f.y - 8) }; 11 -> { p.rect(s - 4.5f, f.y - 10, 9f, 10f, 0xFFB9C0C9.toInt(), 3f); p.rect(s - 4.5f, f.y - 6, 9f, 1.6f, RED) }; 12 -> { p.line(s, f.y, s, f.y - 10, GREY, 1.6f); p.arc(s, f.y - 11, 4f, time * 60, 180f, WHITE, 1.4f) }; 20 -> { p.rect(s - 4, f.y - 4, 8f, 4f, 0xFF39424F.toInt(), 1.4f); p.line(s, f.y - 4, s - 3, f.y - 9, 0xFF39424F.toInt(), 1.6f) }; else -> { p.poly(if (f.k == 0) 0xFF7A2F2A.toInt() else 0xFF39424F.toInt(), s - 8, f.y, s + 4, f.y - 2.4f, s + 7, f.y - 5, s + 7, f.y + 2.4f, s + 2, f.y + 2.4f); p.circle(s - 3, f.y - 0.6f, 1.3f, 0xFF9BE3FF.toInt()) } }
            if (f.k in 10..12) p.poly(RED, s - 2.4f, f.y - 19 + sn(time * 5), s + 2.4f, f.y - 19 + sn(time * 5), s, f.y - 15.6f + sn(time * 5)) }
        boss?.let { b -> p.poly(0xFF4A5362.toInt(), b.x - 20, b.y, b.x + 22, b.y, b.x + 17, b.y + 10, b.x - 14, b.y + 10); p.rect(b.x - 8, b.y - 8, 18f, 8f, 0xFF6A7484.toInt(), 1f); p.rect(b.x - 2, b.y - 14, 8f, 6f, 0xFF8590A0.toInt(), 1f); p.line(b.x - 10, b.y - 2, b.x - 20, b.y - 5, INK, 2f); p.rect(-60f, b.y + 8, 220f, 20f, 0xFF2C6FB0.toInt()); Scene.bar(p, 25f, 10f, 50f, b.hp / (50f + level * 15), RED) }
        for (g2 in gifts) { p.circle(g2.x - cam, g2.y, 4f, if (g2.k == 0) ORANGE else GREEN); p.text(if (g2.k == 0) "P" else "+", g2.x - cam, g2.y, 5f, WHITE) }
        for (b in bombs) { p.rect(b.x - 2, b.y - 1.2f, 4f, 2.4f, INK, 1.2f) }; for (s in shots) p.line(s.x, s.y, s.x - 3, s.y, YELLOW, 1.1f); for (b in bad) p.circle(b.x - cam, b.y, b.r, 0xFFFFE3D0.toInt())
        p.poly(0xFFDCE3EA.toInt(), x + 11, y, x + 2, y - 2.6f, x - 8, y - 2, x - 8, y + 2, x + 2, y + 2.4f); p.poly(0xFF2E6BFF.toInt(), x - 8, y - 2, x - 11, y - 7, x - 5, y - 2); p.poly(0xFF9AA7B5.toInt(), x + 2, y + 1, x - 6, y + 5, x - 5, y + 1); p.circle(x + 4, y - 1, 1.6f, 0xFF123A5C.toInt()); p.poly(ORANGE, x - 8, y - 1.2f, x - 12 - sn(time * 40) * 2, y, x - 8, y + 1.2f)
        Scene.bar(p, 4f, 4f, 30f, hp / 100, if (hp < 30) RED else GREEN); p.text("Targets ${maxOf(0, need)}", 96f, 6f, 4.6f, WHITE, 1); if (banner > 0) p.text(if (boss != null) "WARSHIP" else "MISSION $level", 50f, 44f, 12f, WHITE); c.draw(p)
    }
}

/** Eat every dot while four ghosts hunt in four different ways. */
class GhostMaze : Game(0xFF0B0D1C.toInt(), "Swipe to turn. Eat all the dots, stay away from the ghosts, big dots let you eat them") {
    private val M = listOf("###############", "#......#......#", "#o##.#.#.#.##o#", "#....#...#....#", "####.##.##.####", "#....#...#....#", "#.##...#...##.#", "#.#..##-##..#.#", "....##   ##....", "#.#.#######.#.#", "#.#....@....#.#", "#...##.#.##...#", "#.#....#....#.#", "#o##.#.#.#.##o#", "#....#...#....#", "#.####.#.####.#", "#.............#", "###############")
    private val R = M.size
    private val C = 15
    private val S = 6.6f
    private val X0 = 0.5f
    private val Y0 = 14f
    private val dots = HashMap<Int, Int>()
    private class G(var x: Float, var y: Float, val k: Int) { var dx = 0; var dy = 0; var tx = 0f; var ty = 0f; var home = 0f; var dead = false }
    private val gs = ArrayList<G>()
    private var x = 7f
    private var y = 10f
    private var dx = 0
    private var dy = 0
    private var wx = -1
    private var wy = 0
    private var fright = 0f
    private var chain = 0
    private var level = 1
    private var ready = 1.6f
    private var fruit = 0f
    init { lives = 3; fill(); place() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 12) }
    private fun fill() { dots.clear(); for (r in 0 until R) for (c in 0 until C) when (M[r][c]) { '.' -> dots[r * C + c] = 1; 'o' -> dots[r * C + c] = 2 } }
    private fun place() { x = 7f; y = 10f; dx = 0; dy = 0; gs.clear(); for (k in 0..3) gs.add(G(7f + (k - 1.5f).let { floor(it) + 0f } * 0f, if (k == 0) 6f else 8f, k).also { it.home = k * 2.5f; if (k > 0) it.x = 5f + k }); ready = 1.6f; fright = 0f }
    private fun wall(c: Int, r: Int, ghost: Boolean = false): Boolean { if (r !in 0 until R) return true; val ch = M[r][(c + C) % C]; return ch == '#' || (ch == '-' && !ghost) }
    override fun swipe(sx: Int, sy: Int) { wx = sx; wy = sy }
    override fun move(x: Float, y: Float) {}
    override fun tap(x: Float, y: Float) { val qx = x - (X0 + (this.x + 0.5f) * S); val qy = y - (Y0 + (this.y + 0.5f) * S); if (abs(qx) > abs(qy)) swipe(if (qx > 0) 1 else -1, 0) else swipe(0, if (qy > 0) 1 else -1) }
    override fun step(dt: Float) {
        if (ready > 0) { ready -= dt; return }
        fright -= dt; var left1 = 5.6f * dt
        while (left1 > 0) { val st = minOf(left1, 0.08f); left1 -= st; val cx = Math.round(x); val cy = Math.round(y)
            if ((wx == -dx && wy == -dy && (dx != 0 || dy != 0))) { dx = wx; dy = wy }
            if (hypot(x - cx, y - cy) < 0.09f) { if ((wx != dx || wy != dy) && !wall(cx + wx, cy + wy)) { x = cx.toFloat(); y = cy.toFloat(); dx = wx; dy = wy }; if (wall(cx + dx, cy + dy) && (dx * (x - cx) + dy * (y - cy)) >= 0) { x = cx.toFloat(); y = cy.toFloat(); dx = 0; dy = 0 } }
            x += dx * st; y += dy * st; if (x < -0.5f) x += C; if (x > C - 0.5f) x -= C
            val key = Math.round(y) * C + (Math.round(x) + C) % C; when (dots.remove(key)) { 1 -> score += 1; 2 -> { score += 5; fright = maxOf(2f, 7.5f - level * 0.5f); chain = 0; bump = true; for (g in gs) if (g.home <= 0) { g.dx = -g.dx; g.dy = -g.dy } } } }
        if (dots.isEmpty()) { add(100, 50f, 60f, YELLOW); level++; reached = level; fill(); place(); return }
        for (g in gs) { ghost(g, dt); if (hypot(g.x - x, g.y - y) < 0.7f && !g.dead) { if (fright > 0) { g.dead = true; chain++; add(10 shl chain, X0 + x * S, Y0 + y * S, SKY); bump = true } else { burst(X0 + (x + 0.5f) * S, Y0 + (y + 0.5f) * S, YELLOW, 20); hurt(); if (!over) place(); return } } }
    }
    private fun ghost(g: G, dt: Float) {
        if (g.home > 0) { g.home -= dt; if (g.home <= 0) { g.x = 7f; g.y = 6f; g.dx = if (chance(0.5f)) 1 else -1; g.dy = 0 }; return }
        var l = (if (g.dead) 9f else if (fright > 0) 3f else minOf(5.5f, 4.3f + level * 0.15f)) * dt
        while (l > 0) { val st = minOf(l, 0.07f); l -= st; val cx = Math.round(g.x); val cy = Math.round(g.y)
            if (hypot(g.x - cx, g.y - cy) <= st * 0.6f + 0.005f) {
                g.x = cx.toFloat(); g.y = cy.toFloat(); if (g.dead && cx == 7 && cy == 6) { g.dead = false; g.home = 1f; g.x = 7f; g.y = 8f; return }
                val rest = (time % 27) < 6 && !g.dead
                val t = when { g.dead -> 7f to 6f; rest -> (if (g.k % 2 == 0) 13f else 1f) to (if (g.k < 2) 1f else 16f); g.k == 0 -> x to y; g.k == 1 -> x + dx * 4 to y + dy * 4; g.k == 2 -> 2 * (x + dx * 2) - gs[0].x to 2 * (y + dy * 2) - gs[0].y; else -> if (hypot(g.x - x, g.y - y) > 6) x to y else 1f to 16f }
                val o = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).filter { (a, b) -> !wall(cx + a, cy + b) && !(a == -g.dx && b == -g.dy) }.ifEmpty { listOf(-g.dx to -g.dy) }
                val k = if (fright > 0 && !g.dead) o[ri(o.size)] else o.minByOrNull { (a, b) -> hypot(cx + a - t.first, cy + b - t.second) }!!; g.dx = k.first; g.dy = k.second }
            g.x += g.dx * st; g.y += g.dy * st; if (g.x < -0.5f) g.x += C; if (g.x > C - 0.5f) g.x -= C }
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg); p.text("Level $level", 50f, 8f, 5f, WHITE)
        val w0 = intArrayOf(0xFF3D6BFF.toInt(), 0xFF2FB573.toInt(), 0xFFF25C9A.toInt(), 0xFFFF7A2F.toInt())[(level - 1) % 4]
        for (r in 0 until R) for (c in 0 until C) { val sx = X0 + c * S; val sy = Y0 + r * S; if (M[r][c] == '#') { p.rect(sx + 0.5f, sy + 0.5f, S - 1, S - 1, Person.dark(w0, 0.35f), 1.6f); for ((a, b) in listOf(1 to 0, 0 to 1)) if (c + a < C && r + b < R && M[r + b][c + a] == '#') p.rect(sx + 0.5f + a * 2, sy + 0.5f + b * 2, S - 1, S - 1, Person.dark(w0, 0.35f)) } else if (M[r][c] == '-') p.rect(sx, sy + S * 0.4f, S, 1.2f, PINK); when (dots[r * C + c]) { 1 -> p.circle(sx + S / 2, sy + S / 2, 0.75f, 0xFFFFE6B0.toInt()); 2 -> p.circle(sx + S / 2, sy + S / 2, 1.9f + sn(time * 6) * 0.4f, 0xFFFFE6B0.toInt()) } }
        val sx = X0 + (x + 0.5f) * S; val sy = Y0 + (y + 0.5f) * S; val a = if (dx > 0) 0f else if (dx < 0) 180f else if (dy > 0) 90f else if (dy < 0) 270f else 0f; val f = 2f + abs(sn(time * 22)) * 1.4f; p.circle(sx, sy, 4.6f, 0x33FFE27A); p.turn(a, sx, sy) { p.circle(sx - 1.7f, sy, 1.7f, 0xFFFFE27A.toInt()); p.circle(sx, sy, 1.5f, 0xFF7A5230.toInt()); p.circle(sx + 1.7f, sy, 1.3f, 0xFF3B2A1C.toInt()); p.circle(sx - 0.2f, sy - f, 1.4f, 0xAAD8F3FF.toInt()); p.circle(sx - 0.2f, sy + f, 1.4f, 0xAAD8F3FF.toInt()) }
        for (g in gs) { val gx = X0 + (g.x + 0.5f) * S; val gy = Y0 + (g.y + 0.5f) * S; val cc = if (fright > 0 && g.home <= 0) (if (fright < 2 && (time * 8).toInt() % 2 == 0) WHITE else 0xFF2E50D8.toInt()) else intArrayOf(0xFFE8ECF5.toInt(), 0xFFB9A7F0.toInt(), 0xFF8FE3B4.toInt(), 0xFFF0A3A3.toInt())[g.k]; if (!g.dead) { p.circle(gx, gy - 0.8f, 2.5f, cc); val w = sn(time * 7 + g.k) * 1.2f; p.poly(cc, gx - 2.5f, gy - 0.6f, gx + 2.5f, gy - 0.6f, gx + 1f + w, gy + 3.4f, gx + w * 1.6f, gy + 4.4f) }; for (e in intArrayOf(-1, 1)) { p.circle(gx + e * 1.2f, gy - 0.8f, 1f, WHITE); p.circle(gx + e * 1.2f + g.dx * 0.4f, gy - 0.8f + g.dy * 0.4f, 0.5f, 0xFF1B2FA0.toInt()) } }
        if (ready > 0) p.text("READY", 50f, Y0 + 12.5f * S - 13, 6f, YELLOW)
    }
}

/** Blow open the bricks, trap the monsters, find the door. */
class BombMaze : PadGame(0xFF2F4A34.toInt(), "Drop bombs, hide from the blast. Clear the monsters, then find the door under a brick", "BOMB") {
    private val C = 13
    private val R = 13
    private val S = 8f
    private val OX = -2f
    private val OY = 8f
    private var g = IntArray(169)
    private class Mob(var x: Float, var y: Float, val k: Int) { var d = 0; var goal = -1; var out = false }
    private val mobs = ArrayList<Mob>()
    private val bombs = ArrayList<Ob>()
    private val fire = HashMap<Int, Float>()
    private val gifts = HashMap<Int, Int>()
    private var door = 0
    private var x = 1f
    private var y = 1f
    private var max = 1
    private var range = 2
    private var speed = 3.4f
    private var level = 1
    private var safe = 2f
    private var banner = 2f
    private var dir = 1
    private var walk = 0f
    init { lives = 3; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 20); max = 1 + minOf(2, level / 3); range = 2 + minOf(2, level / 4); build() }
    private fun build() { g = IntArray(169) { i -> val r = i / C; val c = i % C; if (r == 0 || c == 0 || r == R - 1 || c == C - 1 || (r % 2 == 0 && c % 2 == 0)) 1 else if (r + c > 3 && chance(0.36f)) 2 else 0 }; g[14] = 0; g[15] = 0; g[27] = 0; val br = g.indices.filter { g[it] == 2 }.shuffled(rnd); door = br[0]; gifts.clear(); for (i in 1..minOf(4, 2 + level / 2)) gifts[br[i]] = ri(3); mobs.clear(); val fr = g.indices.filter { g[it] == 0 && it % C + it / C > 7 }.shuffled(rnd); for (i in 0 until minOf(fr.size, 2 + level)) mobs.add(Mob((fr[i] % C).toFloat(), (fr[i] / C).toFloat(), if (chance(level * 0.08f)) 2 else if (chance(0.3f + level * 0.05f)) 1 else 0)); bombs.clear(); fire.clear(); x = 1f; y = 1f; safe = 2f; banner = 1.8f }
    private fun solid(c: Int, r: Int) = g[r * C + c] in 1..2 || bombs.any { it.k == r * C + c && !(abs(x - c) < 0.75f && abs(y - r) < 0.75f) }
    private fun go(mx: Float, my: Float) {
        fun free(nx: Float, ny: Float): Boolean { for (a in intArrayOf(0, 1)) for (b in intArrayOf(0, 1)) { val c = floor(nx + 0.12f + a * 0.76f).toInt(); val r = floor(ny + 0.12f + b * 0.76f).toInt(); if (solid(c, r)) return false }; return true }
        if (mx != 0f && free(x + mx, y)) x += mx else if (mx != 0f) { val t = Math.round(y).toFloat(); if (abs(t - y) > 0.02f && !solid((x + 0.5f + sign(mx)).toInt().coerceIn(0, 12), t.toInt())) y += sign(t - y) * minOf(abs(t - y), abs(mx)) }
        if (my != 0f && free(x, y + my)) y += my else if (my != 0f) { val t = Math.round(x).toFloat(); if (abs(t - x) > 0.02f && !solid(t.toInt(), (y + 0.5f + sign(my)).toInt().coerceIn(0, 12))) x += sign(t - x) * minOf(abs(t - x), abs(my)) }
    }
    private fun blast(b: Ob) { b.hp = 0; shake = 0.5f; bump = true; fun put(i: Int): Boolean { if (g[i] == 1) return false; fire[i] = 0.5f; bombs.firstOrNull { it.k == i && it.hp > 0 }?.let { blast(it) }; if (g[i] == 2) { g[i] = 0; score += 5; burst(OX + (i % C + 0.5f) * S, OY + (i / C + 0.5f) * S, 0xFFC08A50.toInt(), 8, 30f); return false }; return true }
        put(b.k); for (d in intArrayOf(1, -1, C, -C)) for (n in 1..range) if (!put(b.k + d * n)) break }
    private fun die() { if (safe > 0) return; burst(OX + (x + 0.5f) * S, OY + (y + 0.5f) * S, RED, 18); hurt(); x = 1f; y = 1f; safe = 2.5f }
    override fun step(dt: Float) {
        c.step(); safe -= dt; banner -= dt
        if (hypot(c.x, c.y) > 0.35f) { walk += dt * 12; if (abs(c.x) > abs(c.y)) { go(sign(c.x) * speed * dt, 0f); dir = sign(c.x).toInt() } else go(0f, sign(c.y) * speed * dt) }
        val at = Math.round(y) * C + Math.round(x)
        if (c.hit[0] && bombs.size < max && bombs.none { it.k == at } && g[at] == 0) bombs.add(Ob(0f, 0f, k = at, a = 2.2f))
        for (b in bombs.toList()) { b.a -= dt; if (b.a <= 0 && b.hp > 0) blast(b) }; bombs.removeAll { it.hp <= 0 }
        val itr = fire.entries.iterator(); while (itr.hasNext()) { val e = itr.next(); e.setValue(e.value - dt); if (e.value <= 0) itr.remove() }
        if (at in fire) die()
        gifts[at]?.let { k -> if (g[at] == 0) { gifts.remove(at); add(50, OX + x * S, OY + y * S, YELLOW); when (k) { 0 -> { max++; say("MORE BOMBS", 50f, 40f) }; 1 -> { range++; say("BIGGER BLAST", 50f, 40f) }; else -> { speed = minOf(5f, speed + 0.6f); say("FASTER", 50f, 40f) } } } }
        for (m in mobs) { val sp = 1.6f + m.k * 0.6f + level * 0.04f; if (m.goal < 0) { val cx = Math.round(m.x); val cy = Math.round(m.y); m.x = cx.toFloat(); m.y = cy.toFloat(); val o = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).filter { (a, b) -> g[(cy + b) * C + cx + a] == 0 && bombs.none { it.k == (cy + b) * C + cx + a } }; if (o.isNotEmpty()) { val k = if (m.k > 0 && chance(if (m.k == 2) 0.85f else 0.5f)) o.minByOrNull { (a, b) -> hypot(cx + a - x, cy + b - y) }!! else o.firstOrNull { (a, b) -> b * C + a == m.d && chance(0.8f) } ?: o[ri(o.size)]; m.d = k.second * C + k.first; m.goal = cy * C + cx + m.d } }
            else { val gx = m.goal % C; val gy = m.goal / C; if (bombs.any { it.k == m.goal }) { m.d = -m.d; m.goal += m.d; if (g[m.goal] != 0) m.goal = -1 } else { m.x += sign(gx - m.x) * minOf(sp * dt, abs(gx - m.x)); m.y += sign(gy - m.y) * minOf(sp * dt, abs(gy - m.y)); if (abs(gx - m.x) + abs(gy - m.y) < 0.02f) m.goal = -1 } }
            if (Math.round(m.y) * C + Math.round(m.x) in fire) { m.out = true; add(100 + m.k * 50, OX + m.x * S, OY + m.y * S); burst(OX + (m.x + 0.5f) * S, OY + (m.y + 0.5f) * S, PURPLE, 14) } else if (hypot(m.x - x, m.y - y) < 0.65f) die() }
        mobs.removeAll { it.out }
        if (at == door && g[door] == 0 && mobs.isEmpty()) { add(200, 50f, 50f, YELLOW); level++; reached = level; build() }
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, 0xFF24382A.toInt())
        for (i in g.indices) { val sx = OX + i % C * S; val sy = OY + i / C * S; p.rect(sx, sy, S + 0.1f, S + 0.1f, if ((i / C + i % C) % 2 == 0) 0xFF6FA85A.toInt() else 0xFF679E53.toInt()); if (g[i] == 0 && i == door) { p.rect(sx + 1, sy + 0.6f, S - 2, S - 0.6f, 0xFF5B3A26.toInt(), 1.6f); p.rect(sx + 2, sy + 1.6f, S - 4, S - 1.6f, if (mobs.isEmpty()) YELLOW else 0xFF2E1C12.toInt(), 1.2f) }; if (g[i] == 0) gifts[i]?.let { k -> p.rect(sx + 1, sy + 1, S - 2, S - 2, WHITE, 1.4f); p.text(arrayOf("B", "F", "S")[k], sx + S / 2, sy + S / 2, 5f, RED) }
            if (g[i] == 1) { p.rect(sx, sy, S, S, 0xFF59636E.toInt(), 1f); p.rect(sx + 0.5f, sy + 0.5f, S - 1, S - 2.4f, 0xFF8793A0.toInt(), 1f) }; if (g[i] == 2) { p.rect(sx + 0.2f, sy + 0.2f, S - 0.4f, S - 0.4f, 0xFFB57A42.toInt(), 0.8f); p.line(sx + 0.4f, sy + 4, sx + 7.6f, sy + 4, 0xFF7F4F26.toInt(), 0.6f); p.line(sx + 4, sy + 0.4f, sx + 4, sy + 4, 0xFF7F4F26.toInt(), 0.6f); p.line(sx + 2.4f, sy + 4, sx + 2.4f, sy + 7.6f, 0xFF7F4F26.toInt(), 0.6f) } }
        for (b in bombs) { val sx = OX + (b.k % C + 0.5f) * S; val sy = OY + (b.k / C + 0.5f) * S; val q = 3f + sn(time * 10) * 0.4f; p.circle(sx, sy, q, INK); p.circle(sx - 1, sy - 1, 0.8f, WHITE); p.line(sx + 1.4f, sy - 2, sx + 2.6f, sy - 4, GREY, 0.7f); p.circle(sx + 2.6f, sy - 4, 0.9f, if ((time * 12).toInt() % 2 == 0) YELLOW else RED) }
        for ((i, t) in fire) { val sx = OX + (i % C + 0.5f) * S; val sy = OY + (i / C + 0.5f) * S; p.circle(sx, sy, 4.6f * minOf(1f, t * 3), ORANGE); p.circle(sx, sy, 2.8f * minOf(1f, t * 3), YELLOW) }
        for (m in mobs) { val sx = OX + (m.x + 0.5f) * S; val sy = OY + (m.y + 0.5f) * S; val cc = intArrayOf(PURPLE, ORANGE, RED)[m.k]; p.circle(sx, sy, 3.3f, cc); p.rect(sx - 3.3f, sy, 6.6f, 2.8f + sn(time * 10 + m.x), cc, 1f); for (e in intArrayOf(-1, 1)) { p.circle(sx + e * 1.3f, sy - 0.6f, 1.1f, WHITE); p.circle(sx + e * 1.3f, sy - 0.4f, 0.5f, INK) } }
        if (safe <= 0 || (time * 12).toInt() % 2 == 0) Person.draw(p, OX + (x + 0.5f) * S, OY + (y + 0.95f) * S, 9f, dir, Look(top = WHITE, legs = BLUE, helmet = true, hair = RED), walk, hypot(c.x, c.y) > 0.35f)
        p.text("Monsters ${mobs.size}", 2f, 3f, 4.2f, WHITE, -1); p.text("Level $level", 98f, 3f, 4.2f, WHITE, 1); if (banner > 0) p.text("LEVEL $level", 50f, 52f, 13f, WHITE); c.draw(p)
    }
}

/** First person corridors: find the key, beat the guards, reach the lift. */
class Bunker : PadGame(0xFF15171C.toInt(), "Stick to walk and turn. Find the key card, then the lift. Watch your health and bullets", "FIRE", "STEP") {
    private val N = 16
    private var m = IntArray(256)
    private var x = 1.5f
    private var y = 1.5f
    private var a = 0f
    private class E(var x: Float, var y: Float, var hp: Int, val k: Int) { var cool = 1f; var flash = 0f; var seen = false; var dead = 0f }
    private val es = ArrayList<E>()
    private val things = ArrayList<Ob>()
    private var hp = 100f
    private var ammo = 30
    private var key = false
    private var exit = 0
    private var level = 1
    private var fire = 0f
    private var ouch = 0f
    private var banner = 2f
    private var msg = ""
    private var msgT = 0f
    private var bob = 0f
    private val Z = FloatArray(52)
    init { lives = 3; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 15); build() }
    private fun build() {
        m = IntArray(256) { 1 + (it / 16 / 5 + it % 16 / 5) % 3 }; val st = ArrayList<Int>(); st.add(17); m[17] = 0
        while (st.isNotEmpty()) { val i = st.last(); val o = intArrayOf(2, -2, 32, -32).filter { d -> val j = i + d; val c = i % 16 + (if (abs(d) == 2) d else 0); j in 17..254 && c in 1..14 && j / 16 in 1..14 && m[j] != 0 }; if (o.isEmpty()) { st.removeAt(st.size - 1); continue }; val d = o[ri(o.size)]; m[i + d / 2] = 0; m[i + d] = 0; st.add(i + d) }
        repeat(26) { val r = 1 + ri(13); val c = 1 + ri(13); m[r * 16 + c] = 0 }; repeat(3) { val r = 2 + ri(9); val c = 2 + ri(9); for (q in 0..2) for (z in 0..2) m[(r + q) * 16 + c + z] = 0 }
        val dist = IntArray(256) { -1 }; val q = ArrayDeque<Int>(); q.add(17); dist[17] = 0; while (q.isNotEmpty()) { val i = q.removeFirst(); for (d in intArrayOf(1, -1, 16, -16)) if (m[i + d] == 0 && dist[i + d] < 0) { dist[i + d] = dist[i] + 1; q.add(i + d) } }
        val far = dist.indices.filter { dist[it] > 0 }.sortedByDescending { dist[it] }; exit = far[0]; es.clear(); things.clear(); val kk = far.drop(3).first { abs(it % 16 - exit % 16) + abs(it / 16 - exit / 16) > 6 }; fun put(i: Int, k: Int) { things.add(Ob(i % 16 + 0.5f, i / 16 + 0.5f, k = k)) }; put(kk, 0)
        val open = far.filter { dist[it] > 5 }.shuffled(rnd); for (i in 0 until minOf(open.size, 4 + level)) es.add(E(open[i] % 16 + 0.5f, open[i] / 16 + 0.5f, if (chance(level * 0.06f)) 4 else 2, if (chance(level * 0.06f)) 1 else 0)); for (i in 0..5) put(open[(open.size - 1 - i).coerceAtLeast(0)], 1 + i % 2); put(exit, 3)
        x = 1.5f; y = 1.5f; a = if (m[18] == 0) 0f else pi / 2; key = false; banner = 2f; hp = maxOf(hp, 60f); ammo = maxOf(ammo, 20)
    }
    private fun wall(px: Float, py: Float) = m.getOrElse(floor(py).toInt() * 16 + floor(px).toInt()) { 1 } != 0
    private fun slide(dx: Float, dy: Float) { if (!wall(x + dx + sign(dx) * 0.2f, y)) x += dx; if (!wall(x, y + dy + sign(dy) * 0.2f)) y += dy }
    private fun sees(e: E): Boolean { val d = hypot(e.x - x, e.y - y); var t = 0f; while (t < d) { if (wall(x + (e.x - x) * t / d, y + (e.y - y) * t / d)) return false; t += 0.15f }; return true }
    private fun off(tx: Float, ty: Float): Float { var d = atan2(ty - y, tx - x) - a; while (d > pi) d -= 2 * pi; while (d < -pi) d += 2 * pi; return d }
    override fun step(dt: Float) {
        c.step(); fire -= dt; ouch -= dt; banner -= dt; msgT -= dt
        if (c.held[1]) { slide(-sn(a) * c.x * 2.2f * dt, cs(a) * c.x * 2.2f * dt) } else a += c.x * abs(c.x) * 2.5f * dt
        if (abs(c.y) > 0.15f) { slide(cs(a) * -c.y * 2.6f * dt, sn(a) * -c.y * 2.6f * dt); bob += dt * 9 }
        if (c.held[0] && fire <= -0.12f) { if (ammo > 0) { ammo--; fire = 0.16f; shake = 0.12f; val e = es.filter { it.dead <= 0 && abs(off(it.x, it.y)) < 0.35f / hypot(it.x - x, it.y - y).coerceAtLeast(0.6f) && sees(it) }.minByOrNull { hypot(it.x - x, it.y - y) }; if (e != null) { e.hp--; e.flash = 0.12f; e.seen = true; if (e.hp <= 0) { e.dead = 0.01f; add(100 + e.k * 100, 50f, 50f); bump = true; if (chance(0.5f)) things.add(Ob(e.x, e.y, k = 1)) } } } else if (c.hit[0]) { msg = "No bullets"; msgT = 1f } }
        for (e in es) { if (e.dead > 0) { e.dead = minOf(1f, e.dead + dt * 3); continue }; e.flash -= dt; val d = hypot(e.x - x, e.y - y); if (sees(e)) { if (!e.seen && d < 9) { e.seen = true; e.cool = 0.8f }; if (e.seen) { e.cool -= dt; if (d > 2) { val sx = (x - e.x) / d * 1f * dt; val sy = (y - e.y) / d * 1f * dt; if (!wall(e.x + sx * 4, e.y + sy * 4) && es.none { it !== e && it.dead <= 0 && hypot(it.x - e.x - sx, it.y - e.y - sy) < 0.5f && hypot(it.x - e.x, it.y - e.y) > hypot(it.x - e.x - sx, it.y - e.y - sy) }) { e.x += sx; e.y += sy } }; if (e.cool <= 0) { e.cool = r(1.1f, 2f) - minOf(0.6f, level * 0.05f); if (chance(0.75f - d * 0.06f)) { hp -= 6 + e.k * 5 + ri(4); ouch = 0.3f; bump = true; if (hp <= 0) { hurt(); hp = 100f; ammo = maxOf(ammo, 20); x = 1.5f; y = 1.5f; msg = "Back to the start"; msgT = 1.6f } } } } } else if (e.seen) { e.cool = 0.7f } }
        for (t in things) if (hypot(t.x - x, t.y - y) < 0.5f) when (t.k) { 0 -> { key = true; t.hp = 0; msg = "Key card"; msgT = 1.5f; score += 100 }; 1 -> { ammo += 12; t.hp = 0; msg = "Bullets"; msgT = 1f }; 2 -> if (hp < 100) { hp = minOf(100f, hp + 35); t.hp = 0; msg = "Health"; msgT = 1f }; 3 -> if (key) { add(300, 50f, 50f, YELLOW); level++; reached = level; build(); return } else { msg = "Find the key card"; msgT = 1f } }
        things.removeAll { it.hp <= 0 }
    }
    override fun paint(p: Pen) {
        val mid = 55f + sn(bob) * 0.8f; val tone = intArrayOf(0xFF8E3B34.toInt(), 0xFF4F6B8A.toInt(), 0xFF6F7B57.toInt()); p.rect(-60f, -80f, 220f, 80f + mid, 0xFF2A2D36.toInt()); p.rect(-60f, mid, 220f, 114 - mid, 0xFF3E3A35.toInt()); for (i in 1..5) p.rect(-60f, mid + i * i * 2f, 220f, 2f, Person.dark(0xFF3E3A35.toInt(), 1f - 0.06f * (5 - i)))
        for (i in 0 until 52) { val off = (i + 0.5f) / 52 - 0.5f; val ra = a + kotlin.math.atan(off * 1.25f); val dx = cs(ra); val dy = sn(ra); var mx = floor(x).toInt(); var my = floor(y).toInt(); val ddx = abs(1 / (if (dx == 0f) 1e-5f else dx)); val ddy = abs(1 / (if (dy == 0f) 1e-5f else dy)); val sx = if (dx < 0) -1 else 1; val sy = if (dy < 0) -1 else 1; var ex = if (dx < 0) (x - mx) * ddx else (mx + 1 - x) * ddx; var ey = if (dy < 0) (y - my) * ddy else (my + 1 - y) * ddy; var side = 0; var n = 0
            while (n++ < 40) { if (ex < ey) { ex += ddx; mx += sx; side = 0 } else { ey += ddy; my += sy; side = 1 }; if (mx !in 0..15 || my !in 0..15 || m[my * 16 + mx] != 0) break }
            val d = ((if (side == 0) ex - ddx else ey - ddy) * cs(ra - a)).coerceAtLeast(0.08f); Z[i] = d; val hh = minOf(170f, 62f / d); val u = (if (side == 0) y + (if (side == 0) ex - ddx else 0f) * dy else x + (ey - ddy) * dx).let { it - floor(it) }; val kind = m.getOrElse(my * 16 + mx) { 1 }.coerceIn(1, 3); var f = (1f / (1 + d * 0.16f)) * (if (side == 1) 0.75f else 1f); if (u < 0.05f || u > 0.95f) f *= 0.7f; p.rect(i * 2f - 2, mid - hh / 2, 2.1f, hh, Person.dark(tone[kind - 1], f)); if (d < 6) { p.rect(i * 2f - 2, mid - hh * 0.06f, 2.1f, hh * 0.05f, Person.dark(tone[kind - 1], f * 0.6f)) } }
        val all = es.map { Triple(it.x, it.y, it as Any) } + things.map { Triple(it.x, it.y, it as Any) }
        for ((tx, ty, o) in all.sortedByDescending { hypot(it.first - x, it.second - y) }) { val q = off(tx, ty); if (abs(q) > 0.9f) continue; val d = hypot(tx - x, ty - y) * cs(q); if (d < 0.25f) continue; val sx = 50 + kotlin.math.tan(q) / 1.25f * 104; val col = ((sx + 2) / 2).toInt(); if (col !in 0..51 || Z[col] < d) continue; val s = 62f / d; val fy = mid + s / 2; val f = 1f / (1 + d * 0.12f)
            if (o is E) { val l = if (o.flash > 0) Look(skin = WHITE, top = WHITE, legs = WHITE, hair = WHITE) else Look(skin = Person.dark(SKIN, f), top = Person.dark(if (o.k == 1) RED else 0xFF55703A.toInt(), f), legs = Person.dark(0xFF39424F.toInt(), f), helmet = true, hair = Person.dark(0xFF2E3A22.toInt(), f)); if (o.dead > 0) p.turn(85f * o.dead, sx, fy) { Person.draw(p, sx, fy, s * 0.78f, 1, l, 0f, false) } else { Person.draw(p, sx, fy, s * 0.78f, if (q > 0) -1 else 1, l, time * 8, o.seen, ax = 0.22f, ay = 0.1f); if (o.seen && o.cool < 0.14f) p.circle(sx, fy - s * 0.5f, s * 0.08f, YELLOW) } }
            else when ((o as Ob).k) { 0 -> { p.rect(sx - s * 0.1f, fy - s * 0.28f, s * 0.2f, s * 0.13f, YELLOW, s * 0.02f); p.rect(sx - s * 0.06f, fy - s * 0.24f, s * 0.06f, s * 0.05f, INK) }; 1 -> { p.rect(sx - s * 0.1f, fy - s * 0.13f, s * 0.2f, s * 0.13f, 0xFF7B6A3A.toInt(), s * 0.02f); for (k in -1..1) p.rect(sx + k * s * 0.05f - s * 0.015f, fy - s * 0.18f, s * 0.03f, s * 0.06f, 0xFFE3B23C.toInt()) }; 2 -> { p.rect(sx - s * 0.11f, fy - s * 0.17f, s * 0.22f, s * 0.17f, WHITE, s * 0.02f); p.rect(sx - s * 0.02f, fy - s * 0.15f, s * 0.04f, s * 0.13f, RED); p.rect(sx - s * 0.065f, fy - s * 0.105f, s * 0.13f, s * 0.04f, RED) }; else -> { p.rect(sx - s * 0.3f, fy - s * 0.8f, s * 0.6f, s * 0.8f, 0xFF9AA3B2.toInt()); p.rect(sx - s * 0.02f, fy - s * 0.8f, s * 0.04f, s * 0.8f, INK); p.circle(sx, fy - s * 0.9f, s * 0.05f, if (key) GREEN else RED) } } }
        val gy = 114 - 22f + abs(sn(bob)) * 1.5f + (if (fire > 0) 3 else 0); if (fire > 0.06f) { p.circle(50f, gy - 4, 5f, YELLOW); p.circle(50f, gy - 4, 3f, WHITE) }; p.rect(47f, gy, 6f, 26f, 0xFF30343D.toInt(), 1.4f); p.rect(45f, gy + 8, 10f, 18f, 0xFF454B57.toInt(), 2f); p.rect(49f, gy - 2, 2f, 3f, INK); p.circle(44f, 112f, 5f, SKIN); p.circle(56f, 113f, 5f, SKIN)
        p.circle(50f, mid, 0.7f, WHITE); if (ouch > 0) p.rect(-60f, -80f, 220f, 194f, 0x66FF2B1F)
        for (r in 0..15) for (cc in 0..15) if (m[r * 16 + cc] == 0) p.rect(78f + cc * 1.25f, 3f + r * 1.25f, 1.25f, 1.25f, 0x55FFFFFF); p.circle(78 + x * 1.25f, 3 + y * 1.25f, 0.9f, GREEN); p.line(78 + x * 1.25f, 3 + y * 1.25f, 78 + (x + cs(a) * 2) * 1.25f, 3 + (y + sn(a) * 2) * 1.25f, GREEN, 0.4f); if (key) p.circle(78 + (exit % 16 + 0.5f) * 1.25f, 3 + (exit / 16 + 0.5f) * 1.25f, 0.9f, YELLOW)
        Scene.bar(p, 4f, 5f, 26f, hp / 100, if (hp < 30) RED else GREEN); p.text("$ammo", 35f, 6.5f, 5f, YELLOW, -1); if (key) p.rect(4f, 11f, 7f, 4.6f, YELLOW, 0.8f); if (msgT > 0) p.text(msg, 50f, 30f, 6f, WHITE); if (banner > 0) p.text("FLOOR $level", 50f, 42f, 13f, WHITE); c.draw(p)
    }
}

/** Steal every file without being seen. */
class SpyMission : PadGame(0xFF1D232E.toInt(), "Collect the files and reach the door. Stay out of the light cones. A thrown coin draws guards away", "COIN", "RUN") {
    private val C = 20
    private val R = 20
    private val S = 5.4f
    private val OX = -4f
    private val OY = 4f
    private var m = BooleanArray(400)
    private class G(var x: Float, var y: Float, val path: List<Int>) { var at = 1; var a = 0f; var alert = 0f; var go: FloatArray? = null; var wait = 0f; var route = ArrayDeque<Int>() }
    private val gs = ArrayList<G>()
    private val files = HashSet<Int>()
    private var exit = 0
    private var start = 0
    private var x = 0f
    private var y = 0f
    private var level = 1
    private var coins = 3
    private var coin: FloatArray? = null
    private var coinT = 0f
    private var walk = 0f
    private var dir = 1
    private var ax = 1f
    private var ay = 0f
    private var banner = 2f
    private var seen = 0f
    init { lives = 3; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 20); build() }
    private fun route(a: Int, b: Int): List<Int> { val pr = IntArray(400) { -1 }; val q = ArrayDeque<Int>(); q.add(a); pr[a] = a; while (q.isNotEmpty()) { val i = q.removeFirst(); if (i == b) break; for (d in intArrayOf(1, -1, C, -C)) { val j = i + d; if (j in 0..399 && !m[j] && pr[j] < 0) { pr[j] = i; q.add(j) } } }; if (pr[b] < 0) return emptyList(); val o = ArrayList<Int>(); var i = b; while (i != a) { o.add(0, i); i = pr[i] }; return o }
    private fun build() {
        while (true) {
            m = BooleanArray(400) { it / C == 0 || it / C == R - 1 || it % C == 0 || it % C == C - 1 }
            for (k in 0..1) { val c = 6 + k * 7; for (r in 1 until R - 1) m[r * C + c] = true; val rr = 5 + k * 7 + ri(2); for (c2 in 1 until C - 1) m[rr * C + c2] = true }
            repeat(22) { val i = (1 + ri(18)) * C + 1 + ri(18); val v = (0..8).count { q -> val j = i + (q / 3 - 1) * C + q % 3 - 1; m[j] }; if (m[i]) { val hor = m[i - 1] && m[i + 1] && !m[i - C] && !m[i + C]; val ver = m[i - C] && m[i + C] && !m[i - 1] && !m[i + 1]; if (hor || ver) m[i] = false } else if (v == 0) m[i] = true }
            start = 18 * C + 1; exit = 1 * C + 18; m[start] = false; m[exit] = false; m[start - C] = false; m[start + 1] = false
            val reach = (0..399).filter { !m[it] && route(start, it).isNotEmpty() }; if (exit !in reach || reach.size < 200) continue
            files.clear(); for (i in reach.filter { abs(it % C - start % C) + abs(it / C - start / C) > 8 }.shuffled(rnd).take(2 + minOf(4, level / 2))) files.add(i)
            gs.clear(); val far = reach.filter { abs(it % C - start % C) + abs(it / C - start / C) > 9 }; for (k in 0 until minOf(8, 2 + level)) { val a = far[ri(far.size)]; val b = far.filter { abs(it % C - a % C) + abs(it / C - a / C) in 5..12 }.let { if (it.isEmpty()) a else it[ri(it.size)] }; val q = listOf(a) + route(a, b); gs.add(G(a % C + 0.5f, a / C + 0.5f, q + q.reversed().drop(1))) }
            break }
        spawn(); banner = 2f; coins = 3 + level / 3
    }
    private fun spawn() { x = start % C + 0.5f; y = start / C + 0.5f; coin = null; seen = 0f; for (g in gs) { g.x = g.path[0] % C + 0.5f; g.y = g.path[0] / C + 0.5f; g.at = 1; g.alert = 0f; g.go = null; g.route.clear() } }
    private fun wall(px: Float, py: Float) = m.getOrElse(floor(py).toInt() * C + floor(px).toInt()) { true }
    private fun clear(x1: Float, y1: Float, x2: Float, y2: Float): Boolean { val d = hypot(x2 - x1, y2 - y1); var t = 0f; while (t < d) { if (wall(x1 + (x2 - x1) * t / d, y1 + (y2 - y1) * t / d)) return false; t += 0.2f }; return true }
    private fun inCone(g: G): Boolean { val d = hypot(x - g.x, y - g.y); if (d < 0.9f) return true; if (d > 5.6f) return false; var q = atan2(y - g.y, x - g.x) - g.a; while (q > pi) q -= 2 * pi; while (q < -pi) q += 2 * pi; return abs(q) < 0.5f && clear(g.x, g.y, x, y) }
    override fun step(dt: Float) {
        c.step(); banner -= dt; coinT -= dt
        val l = hypot(c.x, c.y); if (l > 0.25f) { val sp = if (c.held[1]) 4.6f else 2.9f; ax = c.x / l; ay = c.y / l; if (c.x != 0f) dir = if (c.x > 0) 1 else -1; walk += dt * sp * 4; val dx = ax * sp * dt; val dy = ay * sp * dt; fun ok(px: Float, py: Float) = !wall(px - 0.28f, py - 0.28f) && !wall(px + 0.28f, py - 0.28f) && !wall(px - 0.28f, py + 0.28f) && !wall(px + 0.28f, py + 0.28f)
if (ok(x + dx, y)) x += dx; if (ok(x, y + dy)) y += dy }
        if (c.hit[0] && coins > 0) { coins--; var d = 0.5f; while (d < 6.5f && !wall(x + ax * (d + 0.4f), y + ay * (d + 0.4f))) d += 0.25f; val t = floatArrayOf(x + ax * d, y + ay * d); if (wall(t[0], t[1])) { t[0] = x; t[1] = y }; coin = t; coinT = 3f; for (g in gs) if (hypot(g.x - t[0], g.y - t[1]) < 7) { g.go = t; g.route = ArrayDeque(route(floor(g.y).toInt() * C + floor(g.x).toInt(), floor(t[1]).toInt() * C + floor(t[0]).toInt())); g.wait = 2.2f } }
        var any = false
        for (g in gs) {
            if (c.held[1] && l > 0.25f && g.go == null && hypot(g.x - x, g.y - y) < 3 && !inCone(g)) { g.go = floatArrayOf(x, y); g.route = ArrayDeque(route(floor(g.y).toInt() * C + floor(g.x).toInt(), floor(y).toInt() * C + floor(x).toInt())); g.wait = 0.8f }
            if (inCone(g)) { any = true; g.alert += dt * (if (hypot(x - g.x, y - g.y) < 2.4f) 3f else 1.7f); g.a = atan2(y - g.y, x - g.x); if (g.alert > 1f) { burst(OX + x * S, OY + y * S, RED, 14); say("CAUGHT", 50f, 50f, RED); hurt(); if (!over) spawn(); return }; continue }
            g.alert = maxOf(0f, g.alert - dt * 0.6f)
            val t = if (g.go != null) (g.route.firstOrNull() ?: -1) else g.path[g.at % g.path.size]
            if (t < 0) { g.wait -= dt; g.a += dt * 1.6f; if (g.wait <= 0) { g.go = null; val here = floor(g.y).toInt() * C + floor(g.x).toInt(); val k = g.path.indices.minByOrNull { abs(g.path[it] % C - here % C) + abs(g.path[it] / C - here / C) }!!; g.route = ArrayDeque(route(here, g.path[k])); g.at = k; if (g.route.isNotEmpty()) { g.go = floatArrayOf(0f, 0f); g.wait = 0.1f } }; continue }
            val tx = t % C + 0.5f; val ty = t / C + 0.5f; val d = hypot(tx - g.x, ty - g.y); val sp = (if (g.go != null) 2.4f else 1.7f) * dt; if (d < sp) { g.x = tx; g.y = ty; if (g.go != null) g.route.removeFirstOrNull() else g.at = (g.at + 1) % g.path.size } else { g.x += (tx - g.x) / d * sp; g.y += (ty - g.y) / d * sp; var q = atan2(ty - g.y, tx - g.x) - g.a; while (q > pi) q -= 2 * pi; while (q < -pi) q += 2 * pi; g.a += q * minOf(1f, dt * 6) }
        }
        val i = floor(y).toInt() * C + floor(x).toInt(); if (files.remove(i)) { add(100, OX + x * S, OY + y * S, YELLOW); bump = true }
        if (i == exit && files.isEmpty()) { add(300, 50f, 50f, YELLOW); say("CLEAN", 50f, 44f); level++; reached = level; build() }
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, 0xFF12161E.toInt()); p.rect(OX, OY, C * S, R * S, 0xFF2B3443.toInt()); for (i in 0..399) if (!m[i] && (i / C + i % C) % 2 == 0) p.rect(OX + i % C * S, OY + i / C * S, S, S, 0xFF303A4B.toInt())
        for (g in gs) { val pts = ArrayList<Float>(); pts.add(OX + g.x * S); pts.add(OY + g.y * S); for (k in -5..5) { val q = g.a + k * 0.1f; var d = 0f; while (d < 5.6f && !wall(g.x + cs(q) * d, g.y + sn(q) * d)) d += 0.2f; pts.add(OX + (g.x + cs(q) * d) * S); pts.add(OY + (g.y + sn(q) * d) * S) }; p.poly(if (g.alert > 0.05f) 0x77FF5A3C else 0x44FFE08A, *pts.toFloatArray()) }
        for (i in 0..399) if (m[i]) { p.rect(OX + i % C * S, OY + i / C * S, S + 0.1f, S + 0.1f, 0xFF5B6578.toInt()); p.rect(OX + i % C * S, OY + i / C * S, S + 0.1f, S * 0.6f, 0xFF76829A.toInt()) }
        val ex = OX + exit % C * S; val ey = OY + exit / C * S; p.rect(ex, ey, S, S, if (files.isEmpty()) GREEN else 0xFF7A2F2A.toInt(), 1f); p.text("EXIT", ex + S / 2, ey + S / 2, 2.2f, WHITE)
        for (f in files) { val fx = OX + (f % C + 0.5f) * S; val fy = OY + (f / C + 0.5f) * S; p.rect(fx - 1.8f, fy - 2.2f, 3.6f, 4.4f, 0xFFFFF3C4.toInt(), 0.5f); p.line(fx - 1, fy - 0.8f, fx + 1, fy - 0.8f, RED, 0.5f); p.line(fx - 1, fy + 0.5f, fx + 1, fy + 0.5f, GREY, 0.4f) }
        coin?.let { if (coinT > 0) p.circle(OX + it[0] * S, OY + it[1] * S, 1.2f + (3 - coinT) % 1, YELLOW) }
        for (g in gs) { Person.draw(p, OX + g.x * S, OY + g.y * S + 2.4f, 8f, if (cs(g.a) >= 0) 1 else -1, Look(top = 0xFF7A2F2A.toInt(), legs = INK, helmet = true, hair = 0xFF3B1512.toInt()), time * 8, g.wait <= 0 || g.go == null); if (g.alert > 0.05f) { p.text("!", OX + g.x * S, OY + g.y * S - 8, 6f, RED); Scene.bar(p, OX + g.x * S - 4, OY + g.y * S - 12, 8f, g.alert, RED) } else if (g.go != null) p.text("?", OX + g.x * S, OY + g.y * S - 8, 5f, YELLOW) }
        Person.draw(p, OX + x * S, OY + y * S + 2.4f, 8.4f, dir, Look(top = INK, legs = INK, hair = INK, band = BLUE), walk, hypot(c.x, c.y) > 0.25f)
        p.text("Files ${files.size}", 2f, 3f, 4f, WHITE, -1); p.text("Coins $coins", 50f, 3f, 4f, YELLOW); p.text("Level $level", 98f, 3f, 4f, WHITE, 1); if (banner > 0) p.text("LEVEL $level", 50f, 52f, 13f, WHITE); c.draw(p)
    }
}

/** Hold out against waves; pick one upgrade after each. */
class LastStand : PadGame(0xFF33402B.toInt(), "Move with the stick. Your gun aims at the nearest. After each wave choose an upgrade", "FIRE", "BOMB", "DASH") {
    private val zs = ArrayList<Ob>()
    private val shots = ArrayList<Ob>()
    private val drops = ArrayList<Ob>()
    private val decor = List(26) { Ob(r(-4f, 104f), r(6f, 112f), k = ri(3)) }
    private var x = 50f
    private var y = 60f
    private var hp = 100f
    private var maxHp = 100f
    private var wave = 0
    private var leftZ = 0
    private var spawn = 0f
    private var cool = 0f
    private var rate = 0.26f
    private var dmg = 1
    private var multi = 1
    private var pierce = 1
    private var speed = 24f
    private var bombs = 1
    private var dash = 0f
    private var dashCool = 0f
    private var aim = 0f
    private var dir = 1
    private var walk = 0f
    private var pick: List<Int>? = null
    private var banner = 0f
    private var safe = 0f
    private val UP = listOf("Faster fire", "More damage", "Extra bullet", "Bullets pass through", "Run faster", "More health", "Two more bombs", "Heal fully")
    init { lives = 3; next() }
    override fun startAt(n: Int) { wave = (n - 1).coerceIn(0, 30); for (i in 0 until wave) when (i % 4) { 0 -> rate *= 0.85f; 1 -> dmg++; 2 -> if (multi < 5) multi++; else -> maxHp += 20 }; hp = maxHp; next() }
    private fun next() { wave++; reached = wave; leftZ = 8 + wave * 4; spawn = 1f; banner = 2f; pick = null }
    private fun choose(i: Int) { when (pick!![i]) { 0 -> rate *= 0.8f; 1 -> dmg++; 2 -> multi = minOf(6, multi + 1); 3 -> pierce++; 4 -> speed = minOf(44f, speed + 4); 5 -> { maxHp += 30; hp += 30 }; 6 -> bombs += 2; else -> hp = maxHp }; next() }
    override fun step(dt: Float) {
        c.step(); pick?.let { for (i in 0..2) if (c.hit[intArrayOf(1, 2, 0)[i]]) { choose(i); return }; return }
        banner -= dt; cool -= dt; dash -= dt; dashCool -= dt; safe -= dt
        val l = hypot(c.x, c.y); if (c.hit[2] && dashCool <= 0 && l > 0.2f) { dash = 0.2f; dashCool = 1.2f; safe = maxOf(safe, 0.3f) }
        if (l > 0.2f) { val sp = if (dash > 0) 95f else speed; x = (x + c.x * sp * dt).coerceIn(-2f, 102f); y = (y + c.y * sp * dt).coerceIn(10f, 110f); walk += dt * 12 }
        val t = zs.minByOrNull { hypot(it.x - x, it.y - y) }; if (t != null) aim = atan2(t.y - y, t.x - x) else if (l > 0.2f) aim = atan2(c.y, c.x); dir = if (cs(aim) >= 0) 1 else -1
        if (c.held[0] && cool <= 0) { cool = rate; for (i in 0 until multi) { val a = aim + (i - (multi - 1) / 2f) * 0.13f; shots.add(Ob(x + cs(a) * 5, y - 5 + sn(a) * 4, cs(a) * 120, sn(a) * 120, 1f, hp = pierce)) } }
        if (c.hit[1] && bombs > 0) { bombs--; shake = 1f; bump = true; burst(x, y, ORANGE, 50, 110f); for (z in zs) if (hypot(z.x - x, z.y - y) < 38) z.hp -= 12 + dmg * 3 }
        spawn -= dt; if (leftZ > 0 && spawn <= 0) { spawn = maxOf(0.18f, 1.1f - wave * 0.06f); leftZ--; val a = r(0f, 2 * pi); val k = if (wave % 5 == 0 && leftZ == 0) 3 else if (chance(wave * 0.04f)) 2 else if (chance(0.25f)) 1 else 0; zs.add(Ob(50 + cs(a) * 70, (60 + sn(a) * 66).coerceIn(-6f, 116f), r = if (k == 3) 8f else if (k == 2) 4.4f else 3.2f, k = k, hp = when (k) { 3 -> 40 + wave * 6; 2 -> 6 + wave / 2; 1 -> 1 + wave / 4; else -> 2 + wave / 3 }, a = r(0f, 6f))) }
        for (z in zs) { z.a += dt; val d = hypot(x - z.x, y - z.y).coerceAtLeast(0.1f); val sp = when (z.k) { 1 -> 17f; 2 -> 7f; 3 -> 9f; else -> 10f } + wave * 0.25f; z.vx += ((x - z.x) / d * sp - z.vx) * minOf(1f, dt * 4); z.vy += ((y - z.y) / d * sp - z.vy) * minOf(1f, dt * 4); z.go(dt); if (d < z.r + 2.6f && safe <= 0) { hp -= if (z.k == 3) 25 else if (z.k == 2) 16 else 9; safe = 0.6f; shake = 0.4f; bump = true; if (hp <= 0) { hurt(); hp = maxHp; safe = 2.5f; for (o in zs) { val q = hypot(o.x - x, o.y - y).coerceAtLeast(1f); if (q < 40) { o.x += (o.x - x) / q * 30; o.y += (o.y - y) / q * 30 } } } } }
        for (i in zs.indices) for (j in i + 1 until zs.size) { val a = zs[i]; val b = zs[j]; val d = hypot(a.x - b.x, a.y - b.y); if (d < a.r + b.r - 1 && d > 0.01f) { val o = (a.r + b.r - 1 - d) / 2; a.x += (a.x - b.x) / d * o; a.y += (a.y - b.y) / d * o; b.x -= (a.x - b.x) / d * o; b.y -= (a.y - b.y) / d * o } }
        for (s in shots) { s.go(dt); for (z in zs) if (z.hp > 0 && hypot(z.x - s.x, z.y - 4 - s.y) < z.r + 2.4f) { z.hp -= dmg; s.hp--; z.vx += s.vx * 0.1f; z.vy += s.vy * 0.1f; burst(s.x, s.y, 0xFF8BC34A.toInt(), 3, 20f); if (s.hp <= 0) break } }
        for (z in zs) if (z.hp <= 0) { add(10 + z.k * 15, z.x, z.y - 8); burst(z.x, z.y - 4, 0xFF6E8F3A.toInt(), 10); if (chance(0.06f) || z.k == 3) drops.add(Ob(z.x, z.y, k = ri(2), a = 9f)) }
        zs.removeAll { it.hp <= 0 }; shots.removeAll { it.hp <= 0 || it.x < -10 || it.x > 110 || it.y < -10 || it.y > 120 }
        for (d in drops) { d.a -= dt; if (hypot(d.x - x, d.y - y) < 7) { d.a = 0f; if (d.k == 0) { hp = minOf(maxHp, hp + 25); say("HEALTH", x, y - 14, GREEN) } else { bombs++; say("BOMB", x, y - 14, ORANGE) } } }; drops.removeAll { it.a <= 0 }
        if (leftZ == 0 && zs.isEmpty()) { add(wave * 20, 50f, 50f, YELLOW); pick = UP.indices.shuffled(rnd).take(3); shots.clear() }
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, 0xFF4A5A3A.toInt()); for (d in decor) when (d.k) { 0 -> p.circle(d.x, d.y, 2.2f, 0xFF425233.toInt()); 1 -> { p.rect(d.x - 2, d.y - 4, 4f, 5f, 0xFF6E757E.toInt(), 1.6f); p.rect(d.x - 3, d.y + 0.6f, 6f, 1f, 0xFF425233.toInt(), 0.5f) }; else -> for (i in -1..1) p.line(d.x + i, d.y, d.x + i * 1.8f, d.y - 2.6f, 0xFF5F7347.toInt(), 0.6f) }
        for (d in drops) { p.circle(d.x, d.y, 3f, if (d.k == 0) WHITE else INK); p.text(if (d.k == 0) "+" else "B", d.x, d.y, 4.6f, if (d.k == 0) RED else WHITE) }
        for (z in zs.sortedBy { it.y }) { val s = z.r * 3.6f; p.rect(z.x - z.r, z.y - 0.6f, z.r * 2, 1.6f, 0x44000000, 0.8f); Person.draw(p, z.x, z.y, s, if (x > z.x) 1 else -1, Look(skin = 0xFF8BA65A.toInt(), top = intArrayOf(0xFF5B6B8A.toInt(), 0xFF8A3B3B.toInt(), 0xFF4A4A52.toInt(), 0xFF6A2E6E.toInt())[z.k], legs = 0xFF3A3A34.toInt(), hair = 0xFF2E3320.toInt()), z.a * 8, true, ax = 0.3f, ay = 0.02f, bx = 0.28f, by = 0.06f); if (z.k == 3) Scene.bar(p, z.x - 8, z.y - s - 5, 16f, z.hp / (40f + wave * 6), RED) }
        for (s in shots) p.line(s.x, s.y, s.x - s.vx * 0.025f, s.y - s.vy * 0.025f, YELLOW, 1f)
        if (safe <= 0 || (time * 14).toInt() % 2 == 0) { Person.draw(p, x, y, 13f, dir, Look(top = 0xFF2E6BFF.toInt(), legs = 0xFF39301F.toInt(), helmet = true, hair = 0xFF6E5A2E.toInt()), walk, hypot(c.x, c.y) > 0.2f, ax = abs(cs(aim)) * 0.28f + 0.04f, ay = sn(aim) * 0.24f + 0.06f); p.line(x + cs(aim) * 2, y - 7 + sn(aim) * 2, x + cs(aim) * 8, y - 7 + sn(aim) * 8, INK, 1.4f) }
        Scene.bar(p, 4f, 4f, 30f, hp / maxHp, if (hp < maxHp * 0.3f) RED else GREEN); p.text("Bombs $bombs", 40f, 5.5f, 4.4f, WHITE, -1); p.text("Wave $wave", 96f, 5.5f, 4.4f, WHITE, 1); if (banner > 0) p.text("WAVE $wave", 50f, 44f, 13f, WHITE)
        c.draw(p); pick?.let { l -> p.rect(6f, 22f, 88f, 76f, 0xEE15181F.toInt(), 5f); p.text("Choose an upgrade", 50f, 31f, 6f, WHITE); for (i in 0..2) { val cc = intArrayOf(0xFF2E6BFF.toInt(), 0xFFE39A00.toInt(), 0xFFE8402F.toInt())[i]; p.rect(12f, 39f + i * 19, 76f, 16f, cc, 4f); p.text(UP[l[i]], 50f, 47f + i * 19, 6f, WHITE) } }
    }
}

/** Build and upgrade towers along the road. */
class TowerDefence : Game(0xFF4F7A45.toInt(), "Tap a plot to build, tap a tower to upgrade. Do not let the army reach your gate") {
    private class T(val i: Int, val k: Int) { var lv = 1; var cool = 0f; var a = 0f }
    private val C = 10
    private val R = 11
    private val g = Grid(C, R, 0f, 14f, 10f)
    private var path = listOf<Int>()
    private val ts = ArrayList<T>()
    private val foes = ArrayList<Ob>()
    private val shots = ArrayList<Ob>()
    private var gold = 120
    private var wave = 0
    private var queue = ArrayList<Int>()
    private var spawn = 0f
    private var rest = 5f
    private var sel = -1
    private val COST = intArrayOf(40, 60, 70, 100)
    private val NAMES = arrayOf("Arrow", "Cannon", "Frost", "Laser")
    private val COL = intArrayOf(0xFF8A5A3B.toInt(), 0xFF4A5362.toInt(), 0xFF45B8F0.toInt(), 0xFFB04FE0.toInt())
    init { lives = 10; route() }
    private fun route() { while (true) { val p = ArrayList<Int>(); var c = 1 + ri(3); for (r in 0 until R) { p.add(r * C + c); if (r % 2 == 1 && r < R - 1) { var t = 1 + ri(C - 2); while (abs(t - c) < 3) t = 1 + ri(C - 2); while (c != t) { c += if (t > c) 1 else -1; p.add(r * C + c) } } }; if (p.size in 26..44) { path = p; return } } }
    override fun startAt(n: Int) {}
    private fun at(d: Float): FloatArray { val i = floor(d).toInt().coerceIn(0, path.size - 1); val j = minOf(path.size - 1, i + 1); val f = d - floor(d); return floatArrayOf(g.cx(path[i] % C) + (g.cx(path[j] % C) - g.cx(path[i] % C)) * f, g.cy(path[i] / C) + (g.cy(path[j] / C) - g.cy(path[i] / C)) * f) }
    private fun up(t: T) = COST[t.k] * t.lv
    override fun tap(x: Float, y: Float) {
        if (sel >= 0 && y > 126) { val t = ts.firstOrNull { it.i == sel }; if (t == null) { val k = (x / 25).toInt().coerceIn(0, 3); if (gold >= COST[k]) { gold -= COST[k]; ts.add(T(sel, k)); bump = true; sel = -1 } else say("Not enough gold", 50f, 118f, RED) } else if (x < 50) { if (t.lv < 4 && gold >= up(t)) { gold -= up(t); t.lv++; bump = true } else if (t.lv < 4) say("Not enough gold", 50f, 118f, RED) } else { gold += COST[t.k] * t.lv / 2; ts.remove(t); sel = -1 }; return }
        if (sel < 0 && y > 126) { if (queue.isEmpty() && foes.isEmpty()) { gold += rest.toInt().coerceAtLeast(0) * 2; rest = 0f }; return }
        val i = g.at(x, y); sel = if (i < 0 || i in path) -1 else i
    }
    private fun range(t: T) = floatArrayOf(22f, 19f, 18f, 27f)[t.k] + t.lv * 2
    override fun step(dt: Float) {
        if (queue.isEmpty() && foes.isEmpty()) { rest -= dt; if (rest <= 0) { wave++; reached = wave; queue.clear(); repeat(6 + wave * 2) { queue.add(if (wave % 6 == 0 && it == 0) 3 else if (wave > 2 && chance(0.25f)) 1 else if (wave > 4 && chance(0.2f)) 2 else 0) }; rest = 8f; say("WAVE $wave", 50f, 50f, YELLOW) } }
        spawn -= dt; if (queue.isNotEmpty() && spawn <= 0) { spawn = maxOf(0.35f, 1f - wave * 0.02f); val k = queue.removeAt(0); val hp = ((when (k) { 1 -> 14; 2 -> 60; 3 -> 260; else -> 24 }) * Math.pow(1.17, (wave - 1).toDouble())).toInt(); foes.add(Ob(0f, 0f, k = k, hp = hp, r = hp.toFloat(), a = 0f)) }
        for (f in foes) { f.vy -= dt; f.a += (when (f.k) { 1 -> 2.6f; 2 -> 0.95f; 3 -> 0.75f; else -> 1.45f }) * (if (f.vy > 0) 0.45f else 1f) * dt; val q = at(f.a); f.x = q[0]; f.y = q[1]; if (f.a >= path.size - 1) { f.hp = 0; f.k = 9; shake = 0.6f; bump = true; hurt() } }
        for (t in ts) { t.cool -= dt; val x = g.cx(t.i % C); val y = g.cy(t.i / C); val f = foes.filter { it.hp > 0 && hypot(it.x - x, it.y - y) < range(t) }.maxByOrNull { it.a } ?: continue; t.a = atan2(f.y - y, f.x - x); if (t.cool <= 0) when (t.k) { 0 -> { t.cool = 0.55f - t.lv * 0.05f; shots.add(Ob(x, y, r = 0.9f, k = 0, hp = 5 + t.lv * 4, a = 110f, c = foes.indexOf(f))) ; aim(f) }; 1 -> { t.cool = 1.5f; shots.add(Ob(x, y, r = 1.8f, k = 1, hp = 10 + t.lv * 9, a = 70f)); aim(f) }; 2 -> { t.cool = 0.9f; shots.add(Ob(x, y, r = 1.3f, k = 2, hp = 2 + t.lv * 3, a = 90f)); aim(f) }; else -> { t.cool = 0.1f; f.hp -= 1 + t.lv; f.vx = 0.1f; reward(f) } } }
        for (s in shots) { val f = tgt[s]; if (f == null || f.hp <= 0) { s.hp = 0; continue }; val d = hypot(f.x - s.x, f.y - s.y); val sp = s.a * dt; if (d < sp + 1) { when (s.k) { 1 -> { burst(f.x, f.y, ORANGE, 10, 30f); for (o in foes) if (hypot(o.x - f.x, o.y - f.y) < 11) { o.hp -= s.hp; reward(o) } }; 2 -> { f.vy = 1.6f; f.hp -= s.hp; reward(f) }; else -> { f.hp -= s.hp; reward(f) } }; s.hp = 0 } else { s.x += (f.x - s.x) / d * sp; s.y += (f.y - s.y) / d * sp } }
        tgt.keys.removeAll { it.hp <= 0 }; shots.removeAll { it.hp <= 0 }; foes.removeAll { it.hp <= 0 }
    }
    private val tgt = HashMap<Ob, Ob>()
    private fun aim(f: Ob) { tgt[shots.last()] = f }
    private fun reward(f: Ob) { if (f.hp <= 0 && f.k < 9) { gold += when (f.k) { 1 -> 6; 2 -> 14; 3 -> 60; else -> 7 } ; add(10 + f.k * 10, f.x, f.y - 4); burst(f.x, f.y, RED, 8, 30f); f.k = 9 } }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg); for (i in 0 until C * R) if (i in path) p.rect(g.x + i % C * 10, g.y + i / C * 10, 10.1f, 10.1f, 0xFFD2B07A.toInt()) else { p.rect(g.x + i % C * 10 + 0.3f, g.y + i / C * 10 + 0.3f, 9.4f, 9.4f, if (i == sel) 0xFF8FCB7E.toInt() else 0xFF588650.toInt(), 1.4f); if ((i * 7) % 5 == 0 && ts.none { it.i == i }) p.circle(g.cx(i % C) + 1, g.cy(i / C) - 1, 1f, 0xFF6A9A5E.toInt()) }
        val e = at(path.size - 1f); p.rect(e[0] - 6, e[1] - 5, 12f, 10f, 0xFF6B5544.toInt(), 1f); for (k in -1..1) p.rect(e[0] + k * 4.4f - 1.4f, e[1] - 8, 2.8f, 4f, 0xFF6B5544.toInt()); p.rect(e[0] - 2.4f, e[1] - 1, 4.8f, 6f, 0xFF2E2019.toInt(), 2f)
        for (t in ts) { val x = g.cx(t.i % C); val y = g.cy(t.i / C); if (t.i == sel) p.ring(x, y, range(t), 0x88FFFFFF.toInt(), 0.6f); p.circle(x, y, 4.4f, 0xFF39424F.toInt()); p.circle(x, y, 3.3f, COL[t.k]); p.line(x, y, x + cs(t.a) * 5, y + sn(t.a) * 5, INK, 1.4f + t.k % 2 * 0.8f); for (k in 0 until t.lv) p.circle(x - 3 + k * 2, y + 4.4f, 0.8f, YELLOW); if (t.k == 3 && t.cool > 0.02f) foes.filter { it.hp > 0 && hypot(it.x - x, it.y - y) < range(t) }.maxByOrNull { it.a }?.let { p.line(x, y, it.x, it.y, 0xFFE78BFF.toInt(), 0.9f) } }
        for (f in foes) { Person.draw(p, f.x, f.y + 3, if (f.k == 3) 14f else if (f.k == 2) 10.5f else 8f, if (at(f.a + 0.5f)[0] >= f.x) 1 else -1, Look(top = intArrayOf(0xFFB03A2E.toInt(), 0xFFE39A00.toInt(), 0xFF59636E.toInt(), 0xFF5B2B7A.toInt(), INK)[minOf(4, f.k)], legs = if (f.vy > 0) SKY else 0xFF39301F.toInt(), helmet = f.k >= 2, hair = INK), f.a * 9, true); Scene.bar(p, f.x - 3.4f, f.y - 9, 6.8f, f.hp / f.r, RED) }
        for (s in shots) p.circle(s.x, s.y, s.r, intArrayOf(YELLOW, INK, 0xFFBFEFFF.toInt())[s.k])
        p.text("Gold $gold", 4f, 8f, 5.4f, YELLOW, -1); p.text("Wave $wave", 96f, 8f, 5.4f, WHITE, 1); p.rect(-60f, 126f, 220f, 90f, 0xFF2E4A29.toInt())
        if (sel >= 0) { val t = ts.firstOrNull { it.i == sel }; if (t == null) for (k in 0..3) { p.rect(k * 25f + 1.4f, 128f, 22.2f, 19f, if (gold >= COST[k]) 0xFF47663F.toInt() else 0xFF38502F.toInt(), 3f); p.circle(k * 25f + 12.5f, 133f, 3.2f, COL[k]); p.text(NAMES[k], k * 25f + 12.5f, 139f, 4f, WHITE); p.text("${COST[k]}", k * 25f + 12.5f, 144f, 4f, YELLOW) } else { p.rect(3f, 129f, 45f, 17f, 0xFF47663F.toInt(), 3f); p.text(if (t.lv < 4) "Upgrade ${up(t)}" else "Full level", 25f, 137.5f, 5f, WHITE); p.rect(52f, 129f, 45f, 17f, 0xFF7A3B32.toInt(), 3f); p.text("Sell ${COST[t.k] * t.lv / 2}", 74f, 137.5f, 5f, WHITE) } }
        else p.text(if (queue.isEmpty() && foes.isEmpty()) "Next wave in ${rest.toInt() + 1}. Tap here to start" else "Tap a green square to build", 50f, 137f, 4.6f, WHITE)
    }
}

/** Two cannons, wind, and hills that blow apart. */
class CannonDuel : Game(0xFF7FB8E6.toInt(), "Drag back from your cannon to aim, let go to fire. Mind the wind and the hills") {
    private val land = FloatArray(101)
    private var level = 1
    private var hp = floatArrayOf(100f, 100f)
    private val at = intArrayOf(12, 88)
    private var wind = 0f
    private var turn = 0
    private var ball: Ob? = null
    private var wait = 0f
    private var aimX = 0f
    private var aimY = 0f
    private var aiming = false
    private var lastErr = 0f
    private var lastV = 0f
    private var ang = floatArrayOf(0.8f, pi - 0.8f)
    private var end = 0f
    private var kind = 0
    private val ammo = intArrayOf(99, 2, 2)
    private val trail = ArrayList<Float>()
    init { build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 12); build() }
    private fun build() { val a = r(0f, 6f); val b = r(0f, 6f); for (i in 0..100) land[i] = 100f - 13 * sn(i * 0.055f + a) - 6 * sn(i * 0.13f + b) - (if (level % 3 == 2) 26 * maxOf(0f, 1 - abs(i - 50) / 22f) else 0f); at[0] = 8 + ri(14); at[1] = 78 + ri(14); for (c in at) for (k in -4..4) land[(c + k).coerceIn(0, 100)] = land[c]; hp = floatArrayOf(100f, 60f + level * 12); wind = r(-1f, 1f) * (4 + level * 1.4f); turn = 0; ball = null; end = 0f; ammo[1] = 2; ammo[2] = 2; kind = 0; lastV = 0f }
    private fun fire(i: Int, vx: Float, vy: Float) { trail.clear(); ball = Ob(at[i].toFloat() + sign(vx) * 4, land[at[i]] - 6, vx, vy, 1.6f, k = if (i == 0) kind else 0); if (i == 0 && kind > 0) ammo[kind]--; bump = true }
    override fun down(x: Float, y: Float) { if (turn != 0 || ball != null || wait > 0 || end > 0) return; if (y > 128) { val k = (x / 33.4f).toInt().coerceIn(0, 2); if (ammo[k] > 0) kind = k; return }; aiming = true; aimX = x; aimY = y; px0 = x; py0 = y }
    private var px0 = 0f
    private var py0 = 0f
    override fun move(x: Float, y: Float) { if (aiming) { aimX = x; aimY = y; val dx = px0 - x; val dy = py0 - y; if (hypot(dx, dy) > 4) ang[0] = atan2(-dy, dx).coerceIn(0f, pi) } }
    override fun up(x: Float, y: Float, dx: Float, dy: Float) { if (!aiming) return; aiming = false; val d = hypot(px0 - x, py0 - y); if (d < 6) return; val v = minOf(1f, d / 45) * 120; fire(0, (px0 - x) / d * v, (py0 - y) / d * v); if (ammo[kind] <= 0) kind = 0 }
    private fun fly(b: Ob, dt: Float) { b.vx += wind * dt; b.vy += 60 * dt; b.go(dt) }
    private fun think() { val sx = at[1].toFloat(); var best = floatArrayOf(-60f, -60f); var top = 1e9f; for (t in 0..60) { val a = r(0.35f, 1.35f); val v = r(45f, 118f); val b = Ob(sx - 4, land[at[1]] - 6, -cs(a) * v, -sn(a) * v); var n = 0; while (n++ < 400 && b.y < 140 && b.x > -30 && b.x < 130 && b.y < land[b.x.toInt().coerceIn(0, 100)]) fly(b, 0.03f); val e = abs(b.x - at[0]); if (e < top) { top = e; best = floatArrayOf(b.vx, -cs(a) * v, -sn(a) * v) } }; val er = maxOf(0.01f, 0.2f - level * 0.016f); val k = 1 + r(-er, er); ang[1] = atan2(-best[2], best[1]); fire(1, best[1] * k, best[2] * (1 + r(-er, er))) }
    private fun boom(b: Ob) { val rad = if (b.k == 1) 17f else 10f; burst(b.x, b.y, ORANGE, 40, 70f); shake = 0.9f; bump = true; for (i in 0..100) { val d = abs(i - b.x); if (d < rad) land[i] = minOf(122f, maxOf(land[i], b.y + kotlin.math.sqrt(rad * rad - d * d) * 0.7f)) }; for (i in 0..1) { val d = hypot(at[i] - b.x, land[at[i]] - 3 - b.y); if (d < rad + 5) { val q = (1 - d / (rad + 5)) * (if (b.k == 1) 70 else 55) + 4; hp[i] -= q; say("-${q.toInt()}", at[i].toFloat(), land[at[i]] - 16, RED); if (i == 1 && turn == 0) score += q.toInt() } }; ball = null }
    override fun step(dt: Float) {
        if (end > 0) { end -= dt; if (end <= 0) { if (hp[1] <= 0 && hp[0] > 0) { level++; reached = level; build() } else { over = true; verdict = "Beaten on level $level" } }; return }
        ball?.let { b -> fly(b, dt); trail.add(b.x); trail.add(b.y); if (trail.size > 160) { trail.removeAt(0); trail.removeAt(0) }; val foe = 1 - turn; if (b.k == 2 && b.vy > 0 && b.a == 0f) { b.a = 1f; val o = Ob(b.x, b.y, b.vx * 0.8f, b.vy); for (i in -1..1) { var q = Ob(o.x, o.y, o.vx + i * 12, o.vy, 1.6f); var n = 0; while (n++ < 300 && q.y < 140 && q.x > -10 && q.x < 110 && q.y < land[q.x.toInt().coerceIn(0, 100)]) fly(q, 0.02f); if (q.x in 0f..100f) boom(q) }; ball = null; done(); return }
            if (b.x < -30 || b.x > 130 || b.y > 140) { ball = null; say("OUT", 50f, 40f); done() } else if (b.x in 0f..100f && (b.y > land[b.x.toInt()] || hypot(b.x - at[foe], b.y - land[at[foe]] + 3) < 4.4f)) { boom(b); done() }; return }
        if (wait > 0) { wait -= dt; return }
        if (turn == 1) { think() }
    }
    private fun done() { if (hp[0] <= 0 || hp[1] <= 0) { end = 2f; if (hp[1] <= 0 && hp[0] > 0) { add(200 + level * 20, 50f, 40f, YELLOW); say("VICTORY", 50f, 50f, YELLOW) } }; turn = 1 - turn; wait = 1f; wind = (wind + r(-3f, 3f)).coerceIn(-16f, 16f) }
    private fun cannon(p: Pen, i: Int) { val x = at[i].toFloat(); val y = land[at[i]]; val a = ang[i]; val cc = if (i == 0) BLUE else RED; p.line(x, y - 4, x + cs(a) * 7.5f, y - 4 - sn(a) * 7.5f, 0xFF2B323C.toInt(), 2.8f); p.circle(x, y - 3.4f, 3.4f, cc); p.rect(x - 5, y - 2.4f, 10f, 3f, Person.dark(cc, 0.6f), 1.4f); p.circle(x - 3, y, 1.6f, INK); p.circle(x + 3, y, 1.6f, INK); Scene.bar(p, x - 7, y - 16, 14f, hp[i] / (if (i == 0) 100f else 60f + level * 12), if (i == 0) GREEN else RED) }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, 0xFF7FB8E6.toInt()); Scene.clouds(p, 0f, time * (if (wind > 0) -1 else 1) * 2, 0x99FFFFFF.toInt()); Scene.hills(p, 30f, 0.2f, 92f, 30f, 34f, 0xFF6BA3CF.toInt())
        for (i in 0 until 100) { p.poly(0xFF7A5434.toInt(), i.toFloat(), land[i], i + 1.1f, land[i + 1], i + 1.1f, 126f, i.toFloat(), 126f); p.poly(0xFF5FB04C.toInt(), i.toFloat(), land[i], i + 1.1f, land[i + 1], i + 1.1f, land[i + 1] + 2.2f, i.toFloat(), land[i] + 2.2f) }
        for (i in trail.indices step 8) if (i + 1 < trail.size) p.circle(trail[i], trail[i + 1], 0.5f, 0x99FFFFFF.toInt()); cannon(p, 0); cannon(p, 1); ball?.let { p.circle(it.x, it.y, it.r, INK) }
        if (aiming) { val dx = px0 - aimX; val dy = py0 - aimY; val d = hypot(dx, dy); if (d > 6) { val v = minOf(1f, d / 45) * 120; val b = Ob(at[0] + sign(dx) * 4, land[at[0]] - 6, dx / d * v, dy / d * v); for (n in 0 until 12) { repeat(3) { fly(b, 0.025f) }; p.circle(b.x, b.y, 0.8f, WHITE) }; Scene.bar(p, 35f, 24f, 30f, v / 120, if (v > 95) RED else GREEN) } }
        p.text("Level $level", 4f, 9f, 5f, WHITE, -1); p.text("Wind", 50f, 9f, 4.4f, WHITE); val q = wind * 1.2f; p.line(50f, 15f, 50 + q, 15f, WHITE, 1.4f); p.poly(WHITE, 50 + q + sign(q) * 3, 15f, 50 + q, 12.8f, 50 + q, 17.2f); p.text(if (turn == 0) "Your shot" else "Enemy shot", 96f, 9f, 5f, WHITE, 1)
        p.rect(-60f, 126f, 220f, 90f, 0xFF3B2A1C.toInt()); for (k in 0..2) { p.rect(k * 33.3f + 1.6f, 129f, 30f, 16f, if (k == kind) 0xFFE39A00.toInt() else 0xFF5B4430.toInt(), 3f); p.text(arrayOf("Shell", "Big bomb", "Triple")[k], k * 33.3f + 16.6f, 135f, 4.6f, WHITE); p.text(if (k == 0) "no limit" else "${ammo[k]} left", k * 33.3f + 16.6f, 141f, 3.8f, WHITE) }
    }
}

/** A turn based dungeon that is new every time. */
class DungeonQuest : Game(0xFF15121C.toInt(), "Swipe or tap to walk. Each step is a turn. Walk into monsters to fight, find the stairs, go as deep as you can") {
    private val C = 11
    private val R = 13
    private val g = Grid(C, R, 0.5f, 14f, 9f)
    private var m = IntArray(143)
    private class E(var i: Int, val k: Int, var hp: Int) { var fx = 0f; var fy = 0f; var hit = 0f; val max = hp }
    private val es = ArrayList<E>()
    private val items = HashMap<Int, Int>()
    private val seen = BooleanArray(143)
    private var me = 0
    private var fx = 0f
    private var fy = 0f
    private var hp = 20
    private var maxHp = 20
    private var atk = 3
    private var def = 0
    private var potions = 1
    private var bombs = 1
    private var xp = 0
    private var lv = 1
    private var floor1 = 1
    private var stairs = 0
    private var note = ""
    private val NAMES = arrayOf("Rat", "Bat", "Goblin", "Skeleton", "Ogre", "Wizard", "Dragon")
    init { build() }
    override fun startAt(n: Int) { floor1 = n.coerceIn(1, 20); repeat(floor1 - 1) { maxHp += 4; atk += 1; if (it % 3 == 2) def++ }; hp = maxHp; build() }
    private fun build() {
        while (true) { m = IntArray(143) { 1 }; val rooms = ArrayList<IntArray>(); repeat(30) { val ww = 2 + ri(3); val hh = 2 + ri(3); val c = 1 + ri(C - ww - 1); val r = 1 + ri(R - hh - 1); if (rooms.none { c < it[0] + it[2] + 1 && c + ww + 1 > it[0] && r < it[1] + it[3] + 1 && r + hh + 1 > it[1] }) rooms.add(intArrayOf(c, r, ww, hh)) }; if (rooms.size < 4) continue
            for (q in rooms) for (r in q[1] until q[1] + q[3]) for (c in q[0] until q[0] + q[2]) m[r * C + c] = 0
            for ((a, b) in rooms.zipWithNext()) { var c = a[0] + a[2] / 2; var r = a[1] + a[3] / 2; val c2 = b[0] + b[2] / 2; val r2 = b[1] + b[3] / 2; while (c != c2) { m[r * C + c] = 0; c += sign((c2 - c).toFloat()).toInt() }; while (r != r2) { m[r * C + c] = 0; r += sign((r2 - r).toFloat()).toInt() }; m[r * C + c] = 0 }
            val a = rooms.first(); me = (a[1] + a[3] / 2) * C + a[0] + a[2] / 2; val z = rooms.last(); stairs = (z[1] + z[3] / 2) * C + z[0] + z[2] / 2; break }
        es.clear(); items.clear(); seen.fill(false); fx = g.cx(me % C); fy = g.cy(me / C); val free = m.indices.filter { m[it] == 0 && it != me && it != stairs && abs(it % C - me % C) + abs(it / C - me / C) > 3 }.shuffled(rnd)
        val n = minOf(free.size / 2, 3 + floor1 / 2); for (i in 0 until n) { val k = minOf(5, ri(2 + floor1 / 2).coerceAtMost(floor1)); es.add(E(free[i], k, intArrayOf(4, 5, 8, 11, 18, 9, 40)[k] + floor1)) }; if (floor1 % 5 == 0) es.add(E(stairs, 6, 30 + floor1 * 3)); for (e in es) { e.fx = g.cx(e.i % C); e.fy = g.cy(e.i / C) }
        for (i in n until minOf(free.size, n + 4)) items[free[i]] = ri(5); look()
    }
    private fun look() { for (i in m.indices) { val dx = i % C - me % C; val dy = i / C - me / C; if (dx * dx + dy * dy <= 12) seen[i] = true } }
    private fun dist(from: Int): IntArray { val d = IntArray(143) { -1 }; val q = ArrayDeque<Int>(); q.add(from); d[from] = 0; while (q.isNotEmpty()) { val i = q.removeFirst(); for (k in intArrayOf(1, -1, C, -C)) { val j = i + k; if (j in 0..142 && m[j] == 0 && d[j] < 0) { d[j] = d[i] + 1; q.add(j) } } }; return d }
    private fun step1(d: Int) {
        if (over) return; val t = me + d; if (t !in 0..142 || m[t] == 1) return; val e = es.firstOrNull { it.i == t }
        if (e != null) { val q = maxOf(1, atk + ri(3) - 1); e.hp -= q; e.hit = 0.2f; say("-$q", g.cx(t % C), g.cy(t / C) - 4, YELLOW); bump = true; if (e.hp <= 0) kill(e) }
        else { me = t; items.remove(me)?.let { k -> when (k) { 0 -> { potions++; note = "A potion" }; 1 -> { bombs++; note = "A bomb" }; 2 -> { atk++; note = "Sharper sword" }; 3 -> { def++; note = "Better shield" }; else -> { add(50 + floor1 * 10, g.cx(me % C), g.cy(me / C), YELLOW); note = "Gold" } } }
            if (me == stairs) { if (es.any { it.k == 6 }) note = "Beat the dragon first" else { floor1++; reached = floor1; add(100, 50f, 60f, YELLOW); hp = minOf(maxHp, hp + 4); note = "Floor $floor1"; build(); return } } }
        turn(); look()
    }
    private fun kill(e: E) { es.remove(e); burst(g.cx(e.i % C), g.cy(e.i / C), RED, 14, 35f); add(20 + e.k * 20, g.cx(e.i % C), g.cy(e.i / C) - 8); xp += 2 + e.k * 2; note = "${NAMES[e.k]} beaten"; if (xp >= lv * 10) { xp -= lv * 10; lv++; maxHp += 5; hp = minOf(maxHp, hp + 10); atk++; say("LEVEL UP", 50f, 60f, GREEN); note = "Level $lv" } }
    private fun turn() {
        val d = dist(me)
        for (e in es.toList()) { if (d[e.i] < 0) continue; repeat(if (e.k == 1) 2 else 1) { val far = d[e.i]; if (far <= 1) { if (far == 1) bite(e) } else if (e.k == 5 && far <= 4 && (e.i % C == me % C || e.i / C == me / C) && chance(0.5f)) bite(e) else if (far < 7 || chance(0.3f)) { val o = intArrayOf(1, -1, C, -C).map { e.i + it }.filter { it in 0..142 && m[it] == 0 && it != me && es.none { x -> x.i == it } }; val t = if (e.k == 1 && chance(0.4f)) o.randomOrNull(kotlin.random.Random(rnd.nextInt())) else o.minByOrNull { d[it] }; if (t != null && (d[t] < far || chance(0.2f))) e.i = t } } }
    }
    private fun bite(e: E) { val q = maxOf(1, intArrayOf(2, 2, 3, 4, 6, 5, 9)[e.k] + floor1 / 3 - def + ri(3) - 1); hp -= q; shake = 0.4f; say("-$q", fx, fy - 6, RED); if (hp <= 0) { hp = 0; over = true; verdict = "Beaten by a ${NAMES[e.k].lowercase()} on floor $floor1" } }
    override fun swipe(sx: Int, sy: Int) = step1(sx + sy * C)
    override fun tap(x: Float, y: Float) {
        if (y > 133) { if (x < 33) { if (potions > 0 && hp < maxHp) { potions--; hp = minOf(maxHp, hp + 12); say("+12", fx, fy - 6, GREEN); turn() } } else if (x < 66) { if (bombs > 0) { bombs--; shake = 0.8f; burst(fx, fy, ORANGE, 40, 80f); for (e in es.toList()) if (abs(e.i % C - me % C) <= 2 && abs(e.i / C - me / C) <= 2) { e.hp -= 10 + floor1; e.hit = 0.2f; if (e.hp <= 0) kill(e) }; turn() } } else { hp = minOf(maxHp, hp + 1); turn() }; return }
        val dx = x - fx; val dy = y - fy; step1(if (abs(dx) > abs(dy)) (if (dx > 0) 1 else -1) else if (dy > 0) C else -C)
    }
    override fun step(dt: Float) { val k = minOf(1f, dt * 14); fx += (g.cx(me % C) - fx) * k; fy += (g.cy(me / C) - fy) * k; for (e in es) { e.fx += (g.cx(e.i % C) - e.fx) * k; e.fy += (g.cy(e.i / C) - e.fy) * k; e.hit -= dt } }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 330f, bg)
        for (i in m.indices) if (seen[i]) { val x = g.x + i % C * 9; val y = g.y + i / C * 9; val near = (i % C - me % C).let { it * it } + (i / C - me / C).let { it * it } <= 12; if (m[i] == 1) { p.rect(x, y, 9.1f, 9.1f, if (near) 0xFF4A4258.toInt() else 0xFF322C3E.toInt()); p.rect(x, y + 6, 9.1f, 3f, if (near) 0xFF36304A.toInt() else 0xFF262136.toInt()) } else { p.rect(x, y, 9.1f, 9.1f, if (near) (if ((i / C + i % C) % 2 == 0) 0xFF8A7A68.toInt() else 0xFF827260.toInt()) else 0xFF4B4238.toInt()); if (i == stairs) for (k in 0..3) p.rect(x + 1 + k, y + 1.4f + k * 1.7f, 7f - k * 2, 1.4f, WHITE) }
            items[i]?.let { k -> val cx = x + 4.5f; val cy = y + 4.5f; when (k) { 0 -> { p.circle(cx, cy + 1, 2.2f, RED); p.rect(cx - 0.8f, cy - 3, 1.6f, 2.6f, WHITE) }; 1 -> { p.circle(cx, cy + 0.5f, 2.2f, INK); p.circle(cx + 1.6f, cy - 2, 0.8f, YELLOW) }; 2 -> { p.line(cx - 2.4f, cy + 2.4f, cx + 2.4f, cy - 2.4f, 0xFFDCE3EA.toInt(), 1.2f); p.line(cx - 2.2f, cy, cx, cy + 2.2f, BROWN, 1f) }; 3 -> p.poly(BLUE, cx - 2.4f, cy - 2.4f, cx + 2.4f, cy - 2.4f, cx + 2f, cy + 1, cx, cy + 3, cx - 2, cy + 1); else -> { p.circle(cx, cy, 2.2f, 0xFFF2A900.toInt()); p.circle(cx, cy, 1.2f, 0xFFFFDC6B.toInt()) } } } }
        for (e in es) { if (!seen[e.i] || (e.i % C - me % C).let { it * it } + (e.i / C - me / C).let { it * it } > 14) continue; val x = e.fx; val y = e.fy; val h = e.hit > 0; when (e.k) { 0 -> { p.rect(x - 3, y - 0.6f, 6f, 3.4f, if (h) WHITE else 0xFF6E655C.toInt(), 1.7f); p.line(x + 3, y + 1.4f, x + 5, y - 0.6f, 0xFFD9A0A0.toInt(), 0.5f); p.circle(x - 2.4f, y + 0.4f, 0.5f, RED) }; 1 -> { val q = sn(time * 18) * 2; p.poly(if (h) WHITE else 0xFF4B3A66.toInt(), x, y, x - 4.6f, y - 2 - q, x - 2, y + 1.6f); p.poly(if (h) WHITE else 0xFF4B3A66.toInt(), x, y, x + 4.6f, y - 2 - q, x + 2, y + 1.6f); p.circle(x, y, 1.6f, INK) }; 6 -> { p.circle(x, y, 4.6f, if (h) WHITE else 0xFFB03A2E.toInt()); p.poly(0xFF7A1F1F.toInt(), x - 4, y - 2, x - 9, y - 7, x - 3, y + 2); p.poly(0xFF7A1F1F.toInt(), x + 4, y - 2, x + 9, y - 7, x + 3, y + 2); p.circle(x - 1.6f, y - 1, 0.9f, YELLOW); p.circle(x + 1.6f, y - 1, 0.9f, YELLOW) }; else -> Person.draw(p, x, y + 4, if (e.k == 4) 10f else 8.4f, if (fx > x) 1 else -1, if (h) Look(skin = WHITE, top = WHITE, legs = WHITE, hair = WHITE) else when (e.k) { 2 -> Look(skin = 0xFF6E9F3A.toInt(), top = BROWN, legs = 0xFF4A3A20.toInt()); 3 -> Look(skin = 0xFFEDE7D6.toInt(), top = 0xFFCFC8B4.toInt(), legs = 0xFFB9B29C.toInt(), hair = 0xFFEDE7D6.toInt()); 4 -> Look(skin = 0xFF7F9A6A.toInt(), top = 0xFF7A5A3A.toInt(), legs = 0xFF4A3A20.toInt(), bare = true); else -> Look(top = PURPLE, legs = PURPLE, helmet = true, hair = 0xFF3B2166.toInt(), beard = true) }, time * 5, false) }; Scene.bar(p, x - 3.4f, y - 7, 6.8f, e.hp / e.max.toFloat(), RED) }
        Person.draw(p, fx, fy + 4, 9f, 1, Look(top = 0xFF2E6BFF.toInt(), legs = 0xFF39424F.toInt(), helmet = true, hair = 0xFFB9C0C9.toInt()), time * 8, abs(fx - g.cx(me % C)) + abs(fy - g.cy(me / C)) > 0.6f, ax = 0.26f, ay = 0.05f); p.line(fx + 2.6f, fy - 0.6f, fx + 5f, fy - 4f, 0xFFDCE3EA.toInt(), 0.9f)
        Scene.bar(p, 4f, 5f, 40f, hp / maxHp.toFloat(), RED); p.text("$hp of $maxHp", 48f, 6.6f, 4.4f, WHITE, -1); p.text("Floor $floor1", 96f, 6.6f, 4.8f, WHITE, 1); p.text("Level $lv  Attack $atk  Shield $def", 4f, 12f, 3.8f, 0xFFC9BFD9.toInt(), -1); p.text(note, 96f, 12f, 3.8f, YELLOW, 1)
        for ((i, s) in listOf("Potion $potions", "Bomb $bombs", "Wait").withIndex()) { p.rect(i * 33.3f + 2, 136f, 29.4f, 11f, 0xFF3A3250.toInt(), 3f); p.text(s, i * 33.3f + 16.7f, 141.5f, 4.8f, WHITE) }
    }
}

/** Race through changing country against the clock and the traffic. */
class RoadRush : PadGame(0xFF7CC6F5.toInt(), "Steer with the stick. TURBO for speed, BRAKE for bends. Reach each checkpoint in time", "TURBO", "BRAKE") {
    private var pos = 0f
    private var x = 0f
    private var v = 0f
    private var turbo = 100f
    private var stage = 1
    private val cars = ArrayList<Ob>()
    private var spin = 0f
    private val L = 4200f
    private var banner = 2f
    private var passed = 0
    init { left = 50f; for (i in 0..15) cars.add(Ob(r(-0.8f, 0.8f), 250f + i * 260, vy = r(60f, 110f), k = ri(5))) }
    override fun startAt(n: Int) { stage = n.coerceIn(1, 20); pos = (stage - 1) * L; for (q in cars) q.y += pos }
    private fun bend(z: Float) = (sn(z * 0.0011f + 1) * 1.4f + sn(z * 0.0029f) * 0.9f) * minOf(1.6f, 0.75f + stage * 0.07f)
    private fun hill(z: Float) = sn(z * 0.0018f) * 22 + sn(z * 0.0047f) * 7
    override fun step(dt: Float) {
        c.step(); banner -= dt; spin -= dt
        val boost = c.held[0] && turbo > 0; if (boost) turbo -= 26 * dt else turbo = minOf(100f, turbo + 7 * dt)
        val top = (if (boost) 330f else 230f) * (if (abs(x) > 1.05f) 0.4f else 1f); v += ((if (c.held[1]) 0f else top) - v) * dt * (if (c.held[1]) 2.2f else if (v > top) 2f else 0.7f)
        pos += v * dt; x += (c.x * 1.9f * minOf(1f, v / 140) - bend(pos) * v / 230 * 0.85f) * dt; x = x.coerceIn(-1.9f, 1.9f)
        for (q in cars) { q.y += (q.vy + stage * 4) * dt; if (abs(q.x) > 0.75f) q.vx = -abs(q.vx) * sign(q.x); q.x += q.vx * dt; val d = q.y - pos; if (d in -8f..14f && abs(q.x - x) < 0.36f && spin <= 0) { spin = 0.9f; v *= 0.3f; shake = 1f; bump = true; say("CRASH", 50f, 50f, RED) }; if (d < -8 && q.hp == 1) { q.hp = 0; passed++; add(20, 50f, 40f) }; if (d < -30) { q.y = pos + 1500 + r(0f, 1400f); q.x = r(-0.75f, 0.75f); q.hp = 1; q.k = ri(5); q.vy = r(60f, 115f); q.vx = if (chance(0.3f + stage * 0.03f)) r(-0.25f, 0.25f) else 0f } }
        if (pos > stage * L) { stage++; reached = stage; left += maxOf(17f, 25f - stage * 0.6f); add(300, 50f, 40f, YELLOW); say("CHECKPOINT", 50f, 30f, YELLOW); banner = 1.4f }
    }
    override fun paint(p: Pen) {
        val th = (stage - 1) % 4; val sk = intArrayOf(0xFF7CC6F5.toInt(), 0xFFF5B06A.toInt(), 0xFF1E2444.toInt(), 0xFFCFE3EF.toInt())[th]; sky = sk; val gr = arrayOf(intArrayOf(0xFF5FA84E.toInt(), 0xFF579E47.toInt()), intArrayOf(0xFFD9A35A.toInt(), 0xFFCF9850.toInt()), intArrayOf(0xFF2A3350.toInt(), 0xFF262E48.toInt()), intArrayOf(0xFFEEF5F9.toInt(), 0xFFE2ECF2.toInt()))[th]
        p.rect(-60f, -80f, 220f, 200f, sk); val hz = 48f; if (th == 2) Scene.towers(p, bend(pos) * 60 + pos * 0.01f, 1f, hz - 4, 20f, 14f, 0xFF141A33.toInt(), 0xFFE8B94A.toInt()) else { if (th == 1) p.circle(70f, 26f, 9f, 0xFFFFE7A8.toInt()) else Scene.clouds(p, pos * 0.02f, time, 0x99FFFFFF.toInt()); Scene.hills(p, bend(pos) * 60 + pos * 0.01f, 1f, hz + 6, 24f, 30f, Person.dark(sk, 0.8f)) }
        p.rect(-60f, hz, 220f, 70f, gr[0])
        // segments from far to near
        class Seg(val y: Float, val cx: Float, val w: Float, val z: Float); val segs = ArrayList<Seg>(); var cx = 0f; var dx = 0f; val h0 = hill(pos)
        var z = 8f; while (z < 900) { val s = 100f / z * 9; dx += bend(pos + z) * 0.0009f * (z * 0.09f); cx += dx * (if (z < 30) 0.3f else 1f); segs.add(Seg(hz + (66f - (hill(pos + z) - h0) * 0.9f) * 8 / z * 1.0f, 50 + cx * 1.3f - x * 46 * 8 / z * 1.0f, 46f * 8 / z, pos + z)); z *= 1.07f }
        var clip = 200f; val draw = ArrayList<Pair<Seg, Seg>>(); for (i in 0 until segs.size - 1) { val a = segs[i]; val b = segs[i + 1]; if (b.y < clip) { draw.add(a to b); clip = b.y } }
        for ((a, b) in draw.reversed()) { val alt = (a.z / 60).toInt() % 2 == 0; p.rect(-60f, b.y, 220f, a.y - b.y + 0.4f, gr[if (alt) 0 else 1]); p.poly(if (alt) WHITE else RED, a.cx - a.w * 1.12f, a.y + 0.3f, b.cx - b.w * 1.12f, b.y, b.cx + b.w * 1.12f, b.y, a.cx + a.w * 1.12f, a.y + 0.3f); p.poly(if (alt) 0xFF565B66.toInt() else 0xFF5C616C.toInt(), a.cx - a.w, a.y + 0.3f, b.cx - b.w, b.y, b.cx + b.w, b.y, a.cx + a.w, a.y + 0.3f); if (alt) for (l in intArrayOf(-1, 1)) p.poly(0xDDFFFFFF.toInt(), a.cx + l * a.w * 0.34f - a.w * 0.02f, a.y, b.cx + l * b.w * 0.34f - b.w * 0.02f, b.y, b.cx + l * b.w * 0.34f + b.w * 0.02f, b.y, a.cx + l * a.w * 0.34f + a.w * 0.02f, a.y) }
        for (i in segs.indices.reversed()) { val s = segs[i]; val k = (s.z / 90).toInt(); val n = segs.getOrNull(i + 1); if (n != null && (n.z / 90).toInt() != k && s.y < 114) { val side = if (k % 2 == 0) -1 else 1; val sx = s.cx + side * s.w * (1.5f + (k * 37 % 10) * 0.08f); val q = s.w * 0.5f; when (th) { 0 -> { p.line(sx, s.y, sx, s.y - q, BROWN, q * 0.16f); p.circle(sx, s.y - q * 1.2f, q * 0.5f, 0xFF2F7A46.toInt()) }; 1 -> { p.line(sx, s.y, sx, s.y - q, 0xFF3F7A4A.toInt(), q * 0.2f); p.line(sx, s.y - q * 0.5f, sx + q * 0.3f, s.y - q * 0.8f, 0xFF3F7A4A.toInt(), q * 0.15f) }; 2 -> { p.line(sx, s.y, sx, s.y - q * 1.6f, GREY, q * 0.07f); p.circle(sx - side * q * 0.2f, s.y - q * 1.6f, q * 0.13f, YELLOW) }; else -> { p.poly(0xFF2E6B55.toInt(), sx - q * 0.4f, s.y, sx, s.y - q * 1.5f, sx + q * 0.4f, s.y) } } }
            for (o in cars) { val near = if (n != null) n.z else s.z + 1; if (o.y >= s.z && o.y < near && s.y < 116) car(p, s.cx + o.x * s.w, s.y, s.w * 0.36f, intArrayOf(RED, BLUE, YELLOW, GREEN, PURPLE)[o.k]) }
            val gate = stage * L; if (n != null && gate >= s.z && gate < n.z) { p.line(s.cx - s.w * 1.2f, s.y, s.cx - s.w * 1.2f, s.y - s.w, WHITE, s.w * 0.06f); p.line(s.cx + s.w * 1.2f, s.y, s.cx + s.w * 1.2f, s.y - s.w, WHITE, s.w * 0.06f); p.rect(s.cx - s.w * 1.2f, s.y - s.w, s.w * 2.4f, s.w * 0.24f, RED) } }
        p.turn(if (spin > 0) sn(spin * 20) * 14 else c.x * 4, 50f, 104f) { car(p, 50f, 111f, 15f, 0xFFE8402F.toInt(), c.held[0] && turbo > 0, true) }
        p.text("${(v * 0.8f).toInt()} km/h", 4f, 6f, 5f, WHITE, -1); Scene.bar(p, 4f, 11f, 24f, turbo / 100, ORANGE); p.text("Stage $stage", 96f, 6f, 5f, WHITE, 1); Scene.bar(p, 72f, 11f, 24f, (pos - (stage - 1) * L) / L, GREEN); if (banner > 0) p.text("STAGE $stage", 50f, 30f, 11f, WHITE); c.draw(p)
    }
    private fun car(p: Pen, x: Float, y: Float, w: Float, c1: Int, fire: Boolean = false, me: Boolean = false) { p.rect(x - w * 0.55f, y - w * 0.1f, w * 1.1f, w * 0.14f, 0x55000000, w * 0.07f); p.rect(x - w * 0.5f, y - w * 0.2f, w * 0.22f, w * 0.2f, INK, w * 0.04f); p.rect(x + w * 0.28f, y - w * 0.2f, w * 0.22f, w * 0.2f, INK, w * 0.04f); p.poly(Person.dark(c1, 0.8f), x - w * 0.32f, y - w * 0.36f, x - w * 0.24f, y - w * 0.62f, x + w * 0.24f, y - w * 0.62f, x + w * 0.32f, y - w * 0.36f); p.poly(0xFF1D2733.toInt(), x - w * 0.27f, y - w * 0.38f, x - w * 0.21f, y - w * 0.57f, x + w * 0.21f, y - w * 0.57f, x + w * 0.27f, y - w * 0.38f); p.rect(x - w * 0.5f, y - w * 0.4f, w, w * 0.27f, c1, w * 0.07f); p.rect(x - w * 0.46f, y - w * 0.33f, w * 0.16f, w * 0.08f, 0xFFFF6A5A.toInt()); p.rect(x + w * 0.3f, y - w * 0.33f, w * 0.16f, w * 0.08f, 0xFFFF6A5A.toInt()); p.rect(x - w * 0.12f, y - w * 0.28f, w * 0.24f, w * 0.1f, WHITE); if (fire) for (s in intArrayOf(-1, 1)) p.circle(x + s * w * 0.18f, y - w * 0.06f, w * (0.1f + abs(sn(time * 40)) * 0.05f), 0xFF66C8FF.toInt()); if (me) p.rect(x - w * 0.5f, y - w * 0.47f, w, w * 0.05f, Person.dark(c1, 0.6f)) }
}

/** Fly low, land, pick people up, bring them home. */
class HeliRescue : PadGame(0xFFF2C98A.toInt(), "Land gently beside the people, let them board, and fly them back to base. Shoot the tanks", "FIRE") {
    private val W = 420f
    private var x = 30f
    private var y = 60f
    private var vx = 0f
    private var vy = 0f
    private var face = 1
    private var hp = 100f
    private var cool = 0f
    private var aboard = 0
    private var saved = 0
    private var lost = 0
    private var level = 1
    private var cam = 0f
    private val people = ArrayList<Ob>()
    private val tanks = ArrayList<Ob>()
    private val shots = ArrayList<Ob>()
    private val bad = ArrayList<Ob>()
    private val huts = ArrayList<Ob>()
    private val jets = ArrayList<Ob>()
    private var banner = 2f
    private var total = 0
    private val G = 98f
    private var spin = 0f
    init { lives = 3; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 12); build() }
    private fun build() { people.clear(); tanks.clear(); shots.clear(); bad.clear(); huts.clear(); jets.clear(); x = 30f; y = G - 5; vx = 0f; vy = 0f; hp = 100f; aboard = 0; saved = 0; lost = 0; banner = 2f; for (i in 0 until 3 + level / 3) huts.add(Ob(130f + i * (250f / (3 + level / 3)), G, k = 4, hp = 3)); total = huts.size * 4; for (i in 0 until 2 + level) tanks.add(Ob(r(110f, W - 20), G, r(-8f, 8f), hp = 2, a = r(0f, 2f))); sky = intArrayOf(0xFFF2C98A.toInt(), 0xFF8CC7E8.toInt(), 0xFF2A2F52.toInt(), 0xFFE8A08A.toInt())[(level - 1) % 4] }
    private fun hit(d: Float) { hp -= d; shake = 0.4f; if (hp <= 0) crash() }
    private fun crash() { burst(x - cam, y, ORANGE, 40, 80f); lost += aboard; aboard = 0; hurt(); x = 30f; y = G - 5; vx = 0f; vy = 0f; hp = 100f }
    override fun step(dt: Float) {
        c.step(); banner -= dt; cool -= dt; spin += dt * 40
        vx += (c.x * 42 - vx) * minOf(1f, dt * 1.6f); vy += (c.y * 30 - vy) * minOf(1f, dt * 2.2f); if (abs(c.x) > 0.25f) face = sign(c.x).toInt()
        x = (x + vx * dt).coerceIn(6f, W - 6); y += vy * dt; if (y < 12) { y = 12f; vy = 0f }
        val land = y >= G - 5; if (land) { if (vy > 24) { hit(50f); say("TOO HARD", x - cam, y - 14, RED) }; y = G - 5; vy = minOf(0f, vy); vx *= 1 - minOf(1f, dt * 6) }
        if (c.held[0] && cool <= 0) { cool = 0.22f; shots.add(Ob(x + face * 8, y + 2, face * 95f + vx, 26f, 1.2f)) }
        for (b in huts) if (b.hp > 0) { if (abs(b.x - x) < 34 && b.k > 0) { b.a -= dt; if (b.a <= 0) { b.a = 0.7f; b.k--; people.add(Ob(b.x, G, 0f, k = 0, a = r(0f, 6f))) } } }
        for (q in people) { q.a += dt; if (q.k == 0) { if (land && abs(q.x - x) < 26 && aboard < 8 && x > 70) { q.vx = sign(x - q.x) * 13; if (abs(q.x - x) < 4) { q.k = 9; aboard++; add(20, x - cam, y - 10, YELLOW); bump = true } } else { if (chance(0.02f)) q.vx = r(-5f, 5f) }; q.x += q.vx * dt } else if (q.k == 1) { q.x -= 14 * dt; if (q.x < 12) { q.k = 9; saved++; add(100, q.x - cam, G - 16, GREEN) } } }
        if (land && x < 48 && aboard > 0 && chance(0.06f)) { aboard--; people.add(Ob(x - 4, G, k = 1)) }
        for (t in tanks) { t.a += dt; t.x += t.vx * dt; if (t.x < 100 || t.x > W - 8) t.vx = -t.vx; if (abs(t.x - x) < 75 && t.a > 2.2f - level * 0.08f) { t.a = 0f; val dx = x - t.x; val dy = y - G + 5; val d = hypot(dx, dy); bad.add(Ob(t.x, G - 6, dx / d * 34, dy / d * 34, 1.3f)) }; for (q in people) if (q.k == 0 && abs(q.x - t.x) < 4) { q.k = 9; lost++; burst(q.x - cam, G - 3, RED, 8); say("LOST", q.x - cam, G - 14, RED) } }
        if (level > 2 && chance(0.002f + level * 0.0004f) && jets.isEmpty()) { val s = if (chance(0.5f)) 1 else -1; jets.add(Ob(if (s > 0) cam - 20 else cam + 120, r(20f, 60f), s * 60f, hp = 2, a = 0f)) }
        for (j in jets) { j.x += j.vx * dt; j.a += dt; if (j.a > 0.5f && abs(j.x - x) < 55) { j.a = -0.6f; val d = hypot(x - j.x, y - j.y); bad.add(Ob(j.x, j.y, (x - j.x) / d * 60, (y - j.y) / d * 60, 1.2f)) } }
        for (s in shots) { s.vy += 30 * dt; s.go(dt); for (t in tanks) if (abs(t.x - s.x) < 6 && s.y > G - 8) { s.r = 0f; t.hp--; if (t.hp <= 0) { burst(t.x - cam, G - 4, ORANGE, 22, 55f); add(80, t.x - cam, G - 14); bump = true } }; for (j in jets) if (hypot(j.x - s.x, j.y - s.y) < 6) { s.r = 0f; j.hp--; if (j.hp <= 0) { burst(j.x - cam, j.y, ORANGE, 20); add(120, j.x - cam, j.y) } }; for (q in people) if (q.k == 0 && abs(q.x - s.x) < 2 && s.y > G - 7) { s.r = 0f; q.k = 9; lost++; say("CAREFUL", q.x - cam, G - 14, RED) }; if (s.y > G) { s.r = 0f; burst(s.x - cam, G, 0xFFB98A4E.toInt(), 5, 20f) } }
        for (b in bad) { b.go(dt); if (abs(b.x - x) < 7 && abs(b.y - y) < 5) { b.r = 0f; hit(18f) } }
        shots.removeAll { it.r <= 0 || abs(it.x - x) > 120 }; bad.removeAll { it.r <= 0 || it.y < -5 || it.y > 120 || abs(it.x - x) > 160 }; tanks.removeAll { it.hp <= 0 }; jets.removeAll { it.hp <= 0 || abs(it.x - x) > 170 }; people.removeAll { it.k == 9 }
        cam += ((x - 50 + face * 14).coerceIn(0f, W - 100) - cam) * minOf(1f, dt * 3)
        if (saved + lost >= total) { if (saved * 2 >= total) { add(200 + saved * 10, 50f, 50f, YELLOW); say("$saved OF $total SAVED", 50f, 40f); level++; reached = level; build() } else { say("TOO FEW SAVED", 50f, 40f, RED); hurt(); if (!over) build() } }
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, sky); Scene.clouds(p, cam, time, 0x66FFFFFF); Scene.hills(p, cam, 0.25f, 92f, 28f, 38f, Person.dark(sky, 0.8f)); Scene.hills(p, cam, 0.5f, 100f, 16f, 24f, Person.dark(sky, 0.66f)); p.rect(-60f, G, 220f, 20f, 0xFFB98A4E.toInt()); p.rect(-60f, G, 220f, 1.6f, 0xFFD9AC6A.toInt())
        p.rect(4 - cam, G - 18, 16f, 18f, 0xFFE9ECF2.toInt(), 1f); p.rect(9 - cam, G - 8, 6f, 8f, 0xFF59636E.toInt()); p.rect(10.4f - cam, G - 16, 3.2f, 6f, RED); p.rect(9f - cam, G - 14.6f, 6f, 3.2f, RED); p.rect(24 - cam, G, 26f, 1.6f, WHITE); p.text("H", 37 - cam, G + 6, 7f, WHITE)
        for (b in huts) { p.rect(b.x - cam - 7, G - 11, 14f, 11f, 0xFF9A6A42.toInt()); p.poly(0xFF6B4426.toInt(), b.x - cam - 9, G - 11, b.x - cam, G - 18, b.x - cam + 9, G - 11); p.rect(b.x - cam - 2, G - 6, 4f, 6f, 0xFF3B2416.toInt()); if (b.k > 0) { p.circle(b.x - cam, G - 22 + sn(time * 4), 3f, YELLOW); p.text("${b.k}", b.x - cam, G - 22 + sn(time * 4), 4f, INK) } }
        for (q in people) Person.draw(p, q.x - cam, G, 8f, if (q.vx >= 0 && q.k == 0) 1 else -1, Look(top = BRIGHT[(q.a * 0 + q.r).toInt() % 6], legs = NAVY), q.a * 10, abs(q.vx) > 1 || q.k == 1, ax = if (q.k == 0) 0.1f else Float.NaN, ay = -0.3f)
        for (t in tanks) { val s = t.x - cam; p.rect(s - 6, G - 4, 12f, 4f, 0xFF39424F.toInt(), 2f); p.rect(s - 4, G - 7, 8f, 3.4f, 0xFF5B6B3A.toInt(), 1f); val d = hypot(x - t.x, y - G + 6).coerceAtLeast(1f); p.line(s, G - 6, s + (x - t.x) / d * 6, G - 6 + (y - G + 6) / d * 6, INK, 1.4f) }
        for (j in jets) { val s = sign(j.vx); p.poly(0xFF39424F.toInt(), j.x - cam + s * 8, j.y, j.x - cam - s * 6, j.y - 2.4f, j.x - cam - s * 8, j.y - 5, j.x - cam - s * 7, j.y + 2) }
        for (s in shots) p.circle(s.x - cam, s.y, 1.1f, YELLOW); for (b in bad) p.circle(b.x - cam, b.y, 1.4f, 0xFFFF6A3C.toInt())
        val s = x - cam; p.turn(vx * 0.35f, s, y) { p.line(s - face * 4, y - 1, s - face * 13, y - 2.4f, 0xFF2F6B46.toInt(), 1.8f); p.line(s - face * 13, y - 5, s - face * 13, y, INK, 1f); p.rect(s - 6.5f, y - 4.4f, 13f, 7.4f, 0xFF2F8F5B.toInt(), 3.6f); p.circle(s + face * 4, y - 1, 2.6f, 0xFFBFEFFF.toInt()); p.line(s - 5, y + 5, s + 5, y + 5, INK, 0.9f); p.line(s - 3, y + 3, s - 3, y + 5, INK, 0.7f); p.line(s + 3, y + 3, s + 3, y + 5, INK, 0.7f); p.line(s, y - 4.4f, s, y - 6.4f, INK, 1f); val q = abs(cs(spin)) * 13; p.line(s - q, y - 6.6f, s + q, y - 6.6f, INK, 0.9f) }
        Scene.bar(p, 4f, 4f, 28f, hp / 100, if (hp < 35) RED else GREEN); p.text("Aboard $aboard", 4f, 11f, 4.2f, INK, -1); p.text("Saved $saved  Lost $lost", 96f, 6f, 4.4f, INK, 1); val mp = 64f; p.rect(32f, 112f, 36f, 0.6f, 0x55FFFFFF); p.circle(32 + x / W * 36, 112.3f, 0.9f, WHITE); if (mp > 0) for (b in huts) if (b.k > 0) p.circle(32 + b.x / W * 36, 112.3f, 0.7f, YELLOW); if (banner > 0) p.text("MISSION $level", 50f, 40f, 12f, WHITE); c.draw(p)
    }
}

/** Dig for diamonds; rocks fall when you take away what holds them. */
class GemDigger : PadGame(0xFF2A1D14.toInt(), "Dig through the earth and collect the gems. Rocks fall when nothing holds them up", "GRAB") {
    private val C = 14
    private val R = 14
    private val S = 7.5f
    private val OX = -2.5f
    private val OY = 8f
    /** 0 empty, 1 earth, 2 rock, 3 gem, 4 wall, 5 door, 6 beetle. */
    private var g = IntArray(196)
    private val fall = BooleanArray(196)
    private var me = 15
    private var fx = 0f
    private var fy = 0f
    private var need = 0
    private var level = 1
    private var tick = 0f
    private var stepT = 0f
    private var bugT = 0f
    private val dirs = HashMap<Int, Int>()
    private var banner = 2f
    private var face = 1
    private var dead = 0f
    private val D = intArrayOf(1, C, -1, -C)
    init { lives = 4; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 20); build() }
    private fun build() { g = IntArray(196) { i -> val r = i / C; val c = i % C; if (r == 0 || c == 0 || r == R - 1 || c == C - 1) 4 else { val v = rnd.nextFloat(); if (v < 0.17f + level * 0.004f) 2 else if (v < 0.27f) 3 else if (v < 0.35f) 0 else 1 } }; me = 15; g[15] = 0; g[16] = 1; g[29] = 1; g[30] = 1; if (level > 2) { val c = 4 + ri(6); for (r in 2 until R - 1) if (r != 4 && r != 5 && r != 10) g[r * C + c] = 4 }; dirs.clear(); repeat(minOf(6, 1 + level / 2)) { val i = (6 + ri(6)) * C + 3 + ri(8); if (g[i] != 4) { g[i] = 6; dirs[i] = ri(4); for (d in D) if (g[i + d] == 2 || g[i + d] == 1) g[i + d] = 0 } }; need = maxOf(4, (g.count { it == 3 } * 0.6f).toInt()); val door = (R - 2) * C + C - 2; g[door] = 5; fall.fill(false); left = 110f; banner = 2f; fx = me % C + 0f; fy = me / C + 0f; dead = 0f }
    private fun crash(i: Int) { if (dead > 0) return; burst(OX + (i % C + 0.5f) * S, OY + (i / C + 0.5f) * S, RED, 18); shake = 0.8f; dead = 1f }
    private fun blast(i: Int) { for (a in -1..1) for (b in -1..1) { val j = i + a * C + b; if (j in 0..195 && g[j] != 4 && g[j] != 5) { g[j] = 3; dirs.remove(j); if (j == me) crash(me) } }; shake = 0.6f; add(100, OX + (i % C) * S, OY + i / C * S, YELLOW) }
    override fun step(dt: Float) {
        c.step(); banner -= dt; val k = minOf(1f, dt * 16); fx += (me % C - fx) * k; fy += (me / C - fy) * k
        if (dead > 0) { dead -= dt; if (dead <= 0) { hurt(); if (!over) build() }; return }
        stepT -= dt; if (stepT <= 0 && hypot(c.x, c.y) > 0.4f) { val d = if (abs(c.x) > abs(c.y)) (if (c.x > 0) 1 else -1) else if (c.y > 0) C else -C; if (abs(d) == 1) face = d; val t = me + d; stepT = 0.15f
            when (g[t]) { 0, 1, 3 -> { if (g[t] == 3) { need--; add(10, OX + (t % C) * S, OY + t / C * S, YELLOW); bump = true }; g[t] = 0; if (!c.held[0]) me = t }; 2 -> if (abs(d) == 1 && g[t + d] == 0 && !fall[t]) { g[t + d] = 2; g[t] = 0; me = t; stepT = 0.24f }; 5 -> if (need <= 0) { add(200 + left.toInt(), 50f, 50f, YELLOW); level++; reached = level; build(); return } else say("$need more gems", 50f, 50f); 6 -> crash(me) } }
        tick -= dt; if (tick <= 0) { tick = 0.16f; for (r in R - 2 downTo 1) for (cc in 1 until C - 1) { val i = r * C + cc; if (g[i] != 2 && g[i] != 3) { fall[i] = false; continue }; val u = i + C
            if (g[u] == 0 && u != me) { g[u] = g[i]; g[i] = 0; fall[u] = true; fall[i] = false } else if (fall[i]) { if (u == me) { crash(me); fall[i] = false } else if (g[u] == 6) { g[i] = 0; blast(u); fall[i] = false } else if (g[u] == 2 || g[u] == 3) { val s = if (g[i - 1] == 0 && g[u - 1] == 0 && i - 1 != me && u - 1 != me) -1 else if (g[i + 1] == 0 && g[u + 1] == 0 && i + 1 != me && u + 1 != me) 1 else 0; if (s != 0) { g[i + s] = g[i]; g[i] = 0; fall[i + s] = true }; fall[i] = false } else fall[i] = false }
            else if (g[u] == 2 && !fall[u]) { val s = if (g[i - 1] == 0 && g[u - 1] == 0 && i - 1 != me && u - 1 != me) -1 else if (g[i + 1] == 0 && g[u + 1] == 0 && i + 1 != me && u + 1 != me) 1 else 0; if (s != 0) { g[i + s] = g[i]; g[i] = 0; fall[i + s] = true } } } }
        bugT -= dt; if (bugT <= 0) { bugT = maxOf(0.2f, 0.42f - level * 0.012f); for ((i, d) in dirs.toMap()) { if (g[i] != 6) { dirs.remove(i); continue }; var moved = false; for (q in intArrayOf(3, 0, 1, 2)) { val nd = (d + q) % 4; val t = i + D[nd]; if (t == me) { crash(me); moved = true; break }; if (g[t] == 0 && t != me) { g[i] = 0; g[t] = 6; dirs.remove(i); dirs[t] = nd; moved = true; break } }; if (!moved) dirs[i] = (d + 1) % 4 } }
        if (left < 0.1f) { left = 60f; crash(me) }
    }
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, 0xFF1C130D.toInt())
        for (i in 0..195) { val x = OX + i % C * S; val y = OY + i / C * S; when (g[i]) { 1 -> { p.rect(x, y, S + 0.1f, S + 0.1f, 0xFF7A5230.toInt()); p.circle(x + 2 + i % 3, y + 2, 0.6f, 0xFF5F3E22.toInt()); p.circle(x + 5, y + 5 - i % 2, 0.7f, 0xFF8F643C.toInt()) }; 4 -> { p.rect(x, y, S + 0.1f, S + 0.1f, 0xFF5B6472.toInt()); p.rect(x + 0.5f, y + 0.5f, S - 1, S - 2, 0xFF717B8A.toInt(), 0.8f) }; else -> p.rect(x, y, S + 0.1f, S + 0.1f, 0xFF2A1D14.toInt()) }
            when (g[i]) { 2 -> { p.circle(x + S / 2, y + S / 2, S * 0.47f, 0xFF7F8794.toInt()); p.circle(x + S * 0.4f, y + S * 0.38f, S * 0.2f, 0xFFA7AFBA.toInt()) }; 3 -> { val q = abs(sn(time * 3 + i)); p.poly(0xFF45D6E8.toInt(), x + S / 2, y + 0.8f, x + S - 1, y + S * 0.42f, x + S / 2, y + S - 0.8f, x + 1, y + S * 0.42f); p.poly(if (q > 0.8f) WHITE else 0xFFA6F2FA.toInt(), x + S / 2, y + 0.8f, x + S * 0.65f, y + S * 0.42f, x + S * 0.35f, y + S * 0.42f) }; 5 -> { p.rect(x + 0.8f, y + 0.4f, S - 1.6f, S - 0.4f, if (need <= 0 && (time * 4).toInt() % 2 == 0) YELLOW else 0xFF8A5A3B.toInt(), 1.4f); p.circle(x + S * 0.7f, y + S * 0.55f, 0.6f, INK) }; 6 -> { p.circle(x + S / 2, y + S / 2, S * 0.36f, RED); p.line(x + S / 2, y + S * 0.16f, x + S / 2, y + S * 0.84f, INK, 0.5f); for (s in intArrayOf(-1, 1)) for (q in -1..1) p.line(x + S / 2 + s * 2.2f, y + S / 2 + q * 1.8f, x + S / 2 + s * 3.6f, y + S / 2 + q * 2.2f + sn(time * 20), INK, 0.5f) } } }
        if (dead <= 0) Person.draw(p, OX + (fx + 0.5f) * S, OY + (fy + 1) * S, 8f, face, Look(top = ORANGE, legs = NAVY, helmet = true, hair = YELLOW), time * 12, hypot(c.x, c.y) > 0.4f)
        p.text("Gems left ${maxOf(0, need)}", 2f, 3.5f, 4.4f, 0xFF45D6E8.toInt(), -1); p.text("Level $level", 98f, 3.5f, 4.4f, WHITE, 1); if (banner > 0) p.text("LEVEL $level", 50f, 54f, 13f, WHITE); c.draw(p)
    }
}

/** Climb the girders past rolling barrels to the top. */
class BarrelTower : PadGame(0xFF141A33.toInt(), "Climb the ladders to the top. Jump the barrels. Grab a hammer to smash them", "JUMP") {
    private class Beam(val x1: Float, val y1: Float, val x2: Float, val y2: Float) { fun y(x: Float) = y1 + (y2 - y1) * ((x - x1) / (x2 - x1)).coerceIn(0f, 1f) }
    private val beams = ArrayList<Beam>()
    private val ladders = ArrayList<FloatArray>()
    private val barrels = ArrayList<Ob>()
    private val hammers = ArrayList<Ob>()
    private var x = 10f
    private var y = 106f
    private var vy = 0f
    private var floor1 = true
    private var climb = false
    private var dir = 1
    private var walk = 0f
    private var level = 1
    private var spawn = 2f
    private var hammer = 0f
    private var banner = 2f
    private var safe = 1f
    private var throwT = 0f
    init { lives = 3; build() }
    override fun startAt(n: Int) { level = n.coerceIn(1, 15); build() }
    private fun build() {
        beams.clear(); ladders.clear(); barrels.clear(); hammers.clear(); beams.add(Beam(-4f, 108f, 104f, 106f)); val n = 5; for (i in 1..n) { val y = 106f - i * 16; val tilt = if (i % 2 == 1) 3f else -3f; if (i == n) beams.add(Beam(-4f, y, 104f, y)) else if (i % 2 == 1) beams.add(Beam(-4f, y + tilt / 2, 90f, y - tilt / 2 + 3)) else beams.add(Beam(10f, y - tilt / 2, 104f, y + tilt / 2)) }
        for (i in 1..n) { val b = beams[i]; val a = beams[i - 1]; val lo = maxOf(a.x1, b.x1) + 6; val hi = minOf(a.x2, b.x2) - 6; val main = if (i == n) 40f + ri(30) else if (i % 2 == 1) hi - ri(8) else lo + ri(8); ladders.add(floatArrayOf(main, b.y(main), a.y(main))); if (chance(0.6f)) { val q = lo + r(0f, hi - lo); if (abs(q - main) > 16) ladders.add(floatArrayOf(q, b.y(q), a.y(q))) } }
        val hb = beams[1 + ri(3)]; val hx = r(25f, 75f); hammers.add(Ob(hx, hb.y(hx) - 9)); x = 10f; y = beams[0].y(10f); vy = 0f; climb = false; hammer = 0f; spawn = 1.2f; banner = 2f; safe = 1.2f
    }
    private fun under(px: Float, from: Float): Float { var b = 999f; for (q in beams) if (px >= q.x1 && px <= q.x2) { val v = q.y(px); if (v >= from - 1.2f && v < b) b = v }; return b }
    private fun die() { if (safe > 0) return; burst(x, y - 6, RED, 16); hurt(); if (!over) { barrels.clear(); x = 10f; y = beams[0].y(10f); vy = 0f; climb = false; hammer = 0f; safe = 1.6f; spawn = 1.5f } }
    override fun step(dt: Float) {
        c.step(); banner -= dt; safe -= dt; hammer -= dt; throwT -= dt
        val l = ladders.firstOrNull { abs(it[0] - x) < 3.2f && y > it[1] - 1 && y <= it[2] + 1 }
        if (!climb && floor1 && l != null && hammer <= 0 && ((c.y < -0.55f && y > l[1] + 1) || (c.y > 0.55f && y < l[2] - 1))) climb = true
        if (climb) { if (l == null) climb = false else { x += (l[0] - x) * minOf(1f, dt * 12); y = (y + c.y * 20 * dt).coerceIn(l[1], l[2]); walk += abs(c.y) * dt * 10; if ((y <= l[1] + 0.2f && c.y < 0) || (y >= l[2] - 0.2f && c.y > 0)) { climb = false; y = if (c.y < 0) l[1] else l[2]; floor1 = true; vy = 0f } } }
        if (!climb) { if (abs(c.x) > 0.25f) { x = (x + sign(c.x) * 26 * dt).coerceIn(2f, 98f); dir = sign(c.x).toInt(); walk += dt * 11 }; if (c.hit[0] && floor1 && hammer <= 0) { vy = -62f; floor1 = false }; vy += 175 * dt; val f = under(x, y); y += vy * dt; if (vy >= 0 && y >= f) { y = f; vy = 0f; floor1 = true } else if (y < f - 1.4f) floor1 = false else if (floor1) y = f; if (y > 125) { safe = 0f; die() } }
        for (h in hammers) if (hypot(h.x - x, h.y - y + 6) < 7) { h.hp = 0; hammer = 8f; say("HAMMER", x, y - 18, YELLOW) }; hammers.removeAll { it.hp <= 0 }
        spawn -= dt; if (spawn <= 0) { spawn = maxOf(0.9f, 2.5f - level * 0.16f) * r(0.8f, 1.3f); throwT = 0.4f; val t = beams.last(); barrels.add(Ob(16f, t.y(16f) - 2.4f, 1f, 0f, 2.6f)) }
        for (b in barrels.toList()) {
            b.a += dt; if (b.k == 1) { b.y += 22 * dt; val tl = ladders[b.c]; if (b.y >= tl[2] - 2.4f) { b.y = tl[2] - 2.4f; b.k = 0; val bm = beams.firstOrNull { abs(it.y(b.x) - tl[2]) < 1.5f }; b.vx = if (bm == null) 1f else slope(bm, b) } }
            else { val f = under(b.x, b.y) ; if (f > b.y + 3.6f) { b.vy += 160 * dt; b.y += b.vy * dt; b.x += sign(b.vx) * 8 * dt; if (b.y >= f - 2.4f) b.vy = 0f } else { b.vy = 0f; b.y = f - 2.4f; val bm = beams.first { abs(it.y(b.x) - f) < 0.01f }; b.vx = slope(bm, b); val ox = b.x; b.x += b.vx * (26 + level * 1.4f) * dt; for ((i, q) in ladders.withIndex()) if (abs(q[1] - f) < 1.5f && (ox - q[0]) * (b.x - q[0]) <= 0 && ox != b.x && chance(if (y > b.y + 4) 0.4f else 0.1f)) { b.x = q[0]; b.k = 1; b.c = i; break } } }
            val d = hypot(b.x - x, b.y - y + 4); if (hammer > 0 && abs(b.y - y + 3) < 8 && (b.x - x) * dir > -2 && abs(b.x - x) < 10) { b.hp = 0; add(50, b.x, b.y - 6, YELLOW); burst(b.x, b.y, 0xFFB57A42.toInt(), 14); bump = true } else if (d < 5.2f) die() else if (!floor1 && !climb && b.hp == 1 && abs(b.x - x) < 2.4f && b.y > y && b.y < y + 13) { b.hp = 2; add(20, x, y - 16) }
        }
        barrels.removeAll { it.hp <= 0 || it.y > 122 || it.x < -8 || it.x > 108 }
        if (y < beams.last().y1 + 1 && floor1 && x > 78) { add(300 + level * 20, 50f, 40f, YELLOW); say("TOP REACHED", 50f, 50f, YELLOW); level++; reached = level; build() }
    }
    private fun slope(b: Beam, o: Ob) = if (abs(b.y2 - b.y1) < 0.1f) (if (o.vx == 0f) 1f else sign(o.vx)) else if (b.y2 > b.y1) 1f else -1f
    override fun paint(p: Pen) {
        p.rect(-60f, -80f, 220f, 200f, 0xFF141A33.toInt()); for (i in 0..24) p.circle((i * 41f) % 100, (i * 29f) % 104, 0.4f, 0x88FFFFFF.toInt())
        for (l in ladders) { p.line(l[0] - 2.2f, l[1], l[0] - 2.2f, l[2], 0xFF6FD6E8.toInt(), 0.7f); p.line(l[0] + 2.2f, l[1], l[0] + 2.2f, l[2], 0xFF6FD6E8.toInt(), 0.7f); var q = l[1] + 1.4f; while (q < l[2]) { p.line(l[0] - 2.2f, q, l[0] + 2.2f, q, 0xFF6FD6E8.toInt(), 0.6f); q += 2.6f } }
        for (b in beams) { p.poly(0xFF7C8696.toInt(), b.x1, b.y1, b.x2, b.y2, b.x2, b.y2 + 3.6f, b.x1, b.y1 + 3.6f); p.line(b.x1, b.y1 + 0.5f, b.x2, b.y2 + 0.5f, 0xFFF2C14E.toInt(), 1f); var q = b.x1 + 3; while (q < b.x2) { p.circle(q, b.y(q) + 2.4f, 0.5f, 0xFF4B5361.toInt()); q += 7 } }
        val t = beams.last().y1; val m = if (throwT > 0) 3f else sn(time * 3); p.rect(4f, t - 12, 12f, 10f, 0xFF59677A.toInt(), 1.6f); p.rect(5f, t - 3, 3.6f, 3f, INK); p.rect(11.4f, t - 3, 3.6f, 3f, INK); p.rect(6f, t - 20, 8f, 7f, 0xFF8793A6.toInt(), 1.4f); p.rect(7f, t - 18, 6f, 2.6f, INK, 1f); p.circle(8.6f, t - 16.7f, 0.8f, RED); p.circle(11.4f, t - 16.7f, 0.8f, RED); p.line(10f, t - 20, 10f, t - 23, INK, 0.6f); p.circle(10f, t - 23, 0.9f, YELLOW); p.line(16f, t - 9, 20f, t - 5 - m, 0xFF8793A6.toInt(), 2.4f); p.line(4f, t - 9, 1.6f, t - 4 + m, 0xFF8793A6.toInt(), 2.4f)
        p.line(90f, t, 90f, t - 14, WHITE, 0.8f); p.poly(YELLOW, 90f, t - 14, 99f + sn(time * 4), t - 11, 90f, t - 8)
        for (h in hammers) { p.line(h.x, h.y + 3, h.x, h.y - 2, BROWN, 1f); p.rect(h.x - 2.6f, h.y - 4.6f, 5.2f, 3f, GREY, 0.6f) }
        for (b in barrels) { p.circle(b.x, b.y, 2.7f, 0xFFB57A42.toInt()); p.ring(b.x, b.y, 2f, 0xFF7F4F26.toInt(), 0.5f); p.turn(b.a * 300 * b.vx, b.x, b.y) { p.line(b.x - 1.8f, b.y, b.x + 1.8f, b.y, 0xFF7F4F26.toInt(), 0.5f) } }
        if (safe <= 0 || (time * 14).toInt() % 2 == 0) { Person.draw(p, x, y, 11f, dir, Look(top = BLUE, legs = 0xFFB03A2E.toInt(), helmet = true, hair = RED), walk, abs(c.x) > 0.25f && floor1 || climb, !floor1 && !climb, ax = if (hammer > 0) 0.2f else Float.NaN, ay = if (hammer > 0) (if ((time * 8).toInt() % 2 == 0) -0.25f else 0.1f) else 0f); if (hammer > 0) { val up = (time * 8).toInt() % 2 == 0; val hx = x + dir * 5; val hy = if (up) y - 13 else y - 5; p.line(x + dir * 2, y - 7, hx, hy, BROWN, 1f); p.rect(hx - 2.4f, hy - 2, 4.8f, 3f, GREY, 0.6f) } }
        p.text("Level $level", 98f, 3.5f, 4.4f, WHITE, 1); if (hammer > 0) Scene.bar(p, 4f, 3f, 24f, hammer / 8, YELLOW); if (banner > 0) p.text("TOWER $level", 50f, 50f, 12f, WHITE); c.draw(p)
    }
}
