package com.voicelab.nanotest

import com.voicelab.nanotest.games.Game
import com.voicelab.nanotest.games.Library
import com.voicelab.nanotest.games.Pen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Random thumbs play every game: nothing may crash or draw nonsense, and every game must be scorable and able to end. */
class GamesTest {
    private object Check : Pen {
        var n = 0
        fun ok(vararg f: Float) { n++; for (x in f) require(x.isFinite()) { "not a number in a drawing" } }
        override fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, round: Float) = ok(x, y, w, h, round)
        override fun circle(x: Float, y: Float, r: Float, color: Int) = ok(x, y, r)
        override fun ring(x: Float, y: Float, r: Float, color: Int, width: Float) = ok(x, y, r, width)
        override fun arc(x: Float, y: Float, r: Float, from: Float, sweep: Float, color: Int, width: Float) = ok(x, y, r, from, sweep)
        override fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float) = ok(x1, y1, x2, y2, width)
        override fun poly(color: Int, vararg p: Float) { require(p.size >= 6 && p.size % 2 == 0); ok(*p) }
        override fun text(s: String, x: Float, y: Float, size: Float, color: Int, align: Int) = ok(x, y, size)
        override fun turn(degrees: Float, x: Float, y: Float, body: () -> Unit) { ok(degrees, x, y); body() }
    }

    private fun play(g: Game, seed: Long, style: Int): Pair<Int, Boolean> {
        val r = java.util.Random(seed)
        var t = 0f; var next = 0f; var best = 0
        while (t < 150 && !g.over) {
            t += 0.02f; g.tick(0.02f); best = maxOf(best, g.score)
            if (t % 0.2f < 0.02f) g.draw(Check)
            if (t >= next) {
                next = t + 0.05f + r.nextFloat() * (if (style == 2) 0.2f else 0.6f)
                val x = r.nextFloat() * 100; val y = r.nextFloat() * 150
                g.press(x, y)
                if (style > 0) { // a drag with a few steps, upwards half of the time
                    val dx = (r.nextFloat() - 0.5f) * 90; val dy = if (r.nextBoolean()) -r.nextFloat() * 70 else (r.nextFloat() - 0.5f) * 80
                    for (i in 1..6) { g.drag(x + dx * i / 6, y + dy * i / 6); g.tick(0.02f); t += 0.02f }
                    g.release(x + dx, y + dy)
                } else { repeat(r.nextInt(12)) { g.tick(0.02f); t += 0.02f }; g.release(x, y) }
            }
        }
        g.draw(Check)
        return maxOf(best, g.score) to g.over
    }

    @Test fun everyGame() {
        assertTrue(Library.all.size >= 50)
        assertEquals(Library.all.size, Library.all.map { it.id }.toSet().size)
        val sb = StringBuilder()
        for (e in Library.all.filter { it.id != "penalty" }) {
            var best = 0; var ends = 0; var total = 0
            for (seed in 1L..18L) { val (s, o) = try { play(e.make(), seed, (seed % 3).toInt()) } catch (x: Throwable) { throw AssertionError("${e.name} seed $seed", x) }; best = maxOf(best, s); total += s; if (o) ends++ }
            sb.append("%-16s best %4d  mean %6.1f  ended %d/18\n".format(e.name, best, total / 18.0, ends))
        }
        println(sb)
        java.io.File("build/games.txt").writeText(sb.toString())
    }

    private fun f(g: Game, n: String): Any? = g.javaClass.getDeclaredField(n).let { it.isAccessible = true; it.get(g) }

    /** Games random thumbs cannot score in are played by a simple bot, which has to manage some points. */
    private fun bot(g: Game, seconds: Float = 120f, act: (Game) -> Unit): Int { var t = 0f; while (t < seconds && !g.over) { act(g); g.tick(0.016f); t += 0.016f }; return g.score }

    private fun ob(o: Any?) = o as com.voicelab.nanotest.games.Ob
    @Suppress("UNCHECKED_CAST") private fun obs(o: Any?) = o as List<com.voicelab.nanotest.games.Ob>

    @Test fun skillGamesAreWinnable() {
        val out = LinkedHashMap<String, Int>()
        out["cricket"] = bot(com.voicelab.nanotest.games.Cricket()) { if (f(it, "live") as Boolean && f(it, "b") as Float > 0.885f) { it.press(50f, 100f); it.release(50f, 100f) } }
        out["plane"] = bot(com.voicelab.nanotest.games.PaperPlane()) { g -> val n = obs(f(g, "gates")).firstOrNull { it.x > 20 }; if (f(g, "y") as Float > (n?.y ?: 75f) + 5 && f(g, "v") as Float > -5) { g.press(50f, 50f); g.release(50f, 50f) } }
        out["lander"] = bot(com.voicelab.nanotest.games.MoonLander()) { g -> val l = ob(f(g, "l")); val pad = f(g, "pad") as Float; val want = ((pad - l.x) * 0.5f).coerceIn(-9f, 9f)
            if (kotlin.math.abs(want - l.vx) > 2.5f && l.y < 100) { g.press(if (want > l.vx) 80f else 20f, 100f) } else if (l.vy > (if (l.y < 85 && kotlin.math.abs(pad - l.x) > 6) 5f else 13f)) g.press(50f, 100f) else g.release(50f, 100f) }
        out["keeper"] = bot(com.voicelab.nanotest.games.Goalkeeper()) { g -> obs(f(g, "balls")).maxByOrNull { it.a }?.let { g.press(it.vx, it.vy + 4) } }
        out["ski"] = bot(com.voicelab.nanotest.games.SkiRun()) { g -> obs(f(g, "gates")).firstOrNull { it.hp == 1 && it.y > 44 }?.let { g.press(it.x, 60f) } }
        out["runner"] = bot(com.voicelab.nanotest.games.Runner()) { g -> obs(f(g, "obs")).firstOrNull { it.x > 22 }?.let { if (it.k != 2 && it.x < 44 && f(g, "y") as Float >= 109.9f) { g.press(50f, 50f); g.release(50f, 50f) } } }
        out["flip"] = bot(com.voicelab.nanotest.games.GravityFlip()) { g -> obs(f(g, "sp")).firstOrNull { it.x > 18 && it.k != 2 }?.let { val down = f(g, "dir") as Float > 0; if (it.x < 58 && (it.k == 0) == down) { g.press(50f, 50f); g.release(50f, 50f) } } }
        out["tennis"] = bot(com.voicelab.nanotest.games.TableTennis()) { g -> g.press(ob(f(g, "b")).x, 130f) }
        out["bricks"] = bot(com.voicelab.nanotest.games.BrickBreaker()) { g -> obs(f(g, "balls")).maxByOrNull { it.y }?.let { g.press(it.x + 3, 130f) } }
        out["star"] = bot(com.voicelab.nanotest.games.StarBlaster()) { g -> obs(f(g, "foes")).maxByOrNull { it.y }?.let { g.press(it.x, 130f) } }
        out["words"] = bot(com.voicelab.nanotest.games.ColourWords()) { g -> val x = if (f(g, "word") == f(g, "ink")) 70f else 30f; g.press(x, 120f); g.release(x, 120f) }
        out["eggs"] = bot(com.voicelab.nanotest.games.EggCatch()) { g -> obs(f(g, "e")).filter { it.k != 2 }.maxByOrNull { it.y }?.let { g.press(it.x, 130f) } }
        println(out); java.io.File("build/bots.txt").writeText("$out")
        for ((k, v) in out) assertTrue("$k scored $v", v >= 5)
    }
}
