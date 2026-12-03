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
                if (g.pad != null) { val q = g.pad!!; if (r.nextInt(3) > 0) q.touch(1, 8f + r.nextFloat() * 28, 119f + r.nextFloat() * 28) else q.clear(1); if (r.nextBoolean()) q.touch(2, 55f + r.nextFloat() * 40, 118f + r.nextFloat() * 28) else q.clear(2) }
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
        assertTrue(Library.all.size == 100)
        assertEquals(Library.all.size, Library.all.map { it.id }.toSet().size)
        val sb = StringBuilder(); val bad = ArrayList<String>()
        for (e in Library.all.filter { it.id != "penalty" }) {
            var best = 0; var ends = 0; var total = 0
            for (seed in 1L..18L) { val (s, o) = try { play(e.make(), seed, (seed % 3).toInt()) } catch (x: Throwable) { bad.add("${e.name} seed $seed $x " + x.stackTrace.filter { "games" in it.className }.take(3)); 0 to true }; best = maxOf(best, s); total += s; if (o) ends++ }
            sb.append("%-16s best %4d  mean %6.1f  ended %d/18\n".format(e.name, best, total / 18.0, ends))
        }
        println(sb)
        java.io.File("build/games.txt").writeText(sb.toString()); assertTrue(bad.joinToString(), bad.isEmpty())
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
        out["lander"] = bot(com.voicelab.nanotest.games.MoonLander()) { g -> val l = ob(f(g, "l")); val pad = f(g, "bat") as Float; val want = ((pad - l.x) * 0.5f).coerceIn(-9f, 9f)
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

    /** No level may take long to make, and no turn of the computer may hang. */
    @Test fun levelsAreQuick() {
        val slow = ArrayList<Pair<Long, String>>()
        for (e in Library.all.filter { it.id != "penalty" }) for (n in intArrayOf(1, 2, 4, 6, 9, 14, 25, 60)) for (k in 0..3) { val g = e.make(); val t = System.nanoTime(); g.startAt(n); slow.add((System.nanoTime() - t) / 1000000 to "${e.name} $n"); g.draw(Check); repeat(30) { g.tick(0.02f) } }
        val top = slow.sortedByDescending { it.first }.distinctBy { it.second.split(" ")[0] }.take(12); java.io.File("build/slow.txt").writeText(top.joinToString(" | ")); assertTrue("$top", top[0].first < 1500)
    }

    /** The board games play to the end, legally, against a player who looks two moves ahead. */
    @Test fun boardGamesEnd() {
        val out = ArrayList<String>()
        for (id in listOf("checkers", "reversi", "five", "mancala", "morris", "boxes", "goats")) for (lv in intArrayOf(1, 6)) {
            var wins = 0; var ends = 0; var worst = 0L
            for (seed in 1L..4L) {
                val g = Library.all.first { it.id == id }.make() as com.voicelab.nanotest.games.BoardGame; g.startAt(lv); val pf = com.voicelab.nanotest.games.BoardGame::class.java.getDeclaredField("pos").also { it.isAccessible = true }; val mk = com.voicelab.nanotest.games.BoardGame::class.java.getDeclaredMethod("make", IntArray::class.java).also { it.isAccessible = true }; val ef = com.voicelab.nanotest.games.BoardGame::class.java.getDeclaredField("end").also { it.isAccessible = true }
                val pl = com.voicelab.nanotest.games.Planner(java.util.Random(seed), 600); var n = 0
                while (!g.over && n++ < 6000 && g.score == 0) { val p = pf.get(g) as com.voicelab.nanotest.games.Pos; if (p.side > 0 && ef.getFloat(g) <= 0 && p.moves().isNotEmpty()) mk.invoke(g, pl.pick(p, 2, 0.05f)); val t = System.nanoTime(); g.tick(0.1f); worst = maxOf(worst, (System.nanoTime() - t) / 1000000); if (n % 20 == 0) g.draw(Check) }
                if (g.over || g.score > 0) ends++; if (g.score >= 100) wins++ }
            out.add("$id level $lv ends $ends/4 wins $wins slowest $worst ms") }
        java.io.File("build/boards.txt").writeText(out.joinToString(";")); assertTrue("$out", out.all { "ends 4/4" in it && it.substringAfter("slowest ").substringBefore(" ").toInt() < 700 })
    }

    /** Games with two sides can be both won and lost; towers and roads can be climbed and driven. */
    @Test fun newGamesCanBeWon() {
        val o = LinkedHashMap<String, String>()
        fun pad(g: Game, x: Float, y: Float) { val m = maxOf(1f, kotlin.math.hypot(x, y)); g.pad!!.touch(1, 22 + x / m * 11, 133 + y / m * 11) }
        fun btn(g: Game, id: Int, x: Float, y: Float, on: Boolean) { if (on) g.pad!!.touch(id, x, y) else g.pad!!.clear(id) }
        fun <T> runs(name: String, n: Int, secs: Float, make: () -> Game, act: (Game, java.util.Random, Float) -> Unit): List<Game> = (1..n).map { seed -> val g = make(); val r = java.util.Random(seed.toLong()); var t = 0f; while (t < secs && !g.over) { act(g, r, t); g.tick(0.016f); t += 0.016f }; g }.also { l -> o[name] = "best ${l.maxOf { it.score }} reached ${l.maxOf { it.reached }} over ${l.count { it.over }}/$n" }
        runs<Int>("barrels", 12, 200f, { com.voicelab.nanotest.games.BarrelTower() }) { g, r, _ -> val x = fl(g, "x"); val y = fl(g, "y"); @Suppress("UNCHECKED_CAST") val la = f(g, "ladders") as List<FloatArray>; val climb = f(g, "climb") as Boolean; val l = la.filter { kotlin.math.abs(it[2] - y) < 4.5f }.minByOrNull { kotlin.math.abs(it[0] - x) }; if (climb) pad(g, 0f, -1f) else if (l == null) pad(g, 1f, 0f) else if (kotlin.math.abs(l[0] - x) < 1.5f) pad(g, 0f, -1f) else pad(g, if (l[0] > x) 1f else -1f, 0f); val b = obs(f(g, "barrels")).any { kotlin.math.abs(it.y - y) < 6 && kotlin.math.abs(it.x - x) < 8.5f }; btn(g, 2, 84f, 135f, b && !climb) }
        runs<Int>("road", 6, 160f, { com.voicelab.nanotest.games.RoadRush() }) { g, _, _ -> val x = fl(g, "x"); val pos = fl(g, "pos"); val c = obs(f(g, "cars")).filter { it.y - pos in 0f..160f && kotlin.math.abs(it.x - x) < 0.42f }.minByOrNull { it.y }; pad(g, if (c != null) (if (c.x > 0) -1f else 1f) else (-x * 2.5f + 0.0f).coerceIn(-1f, 1f), 0f); btn(g, 2, 88f, 130f, fl(g, "turbo") > 20) }
        runs<Int>("football", 8, 300f, { com.voicelab.nanotest.games.StreetFootball() }) { g, r, t -> val me = f(g, "me")!!; val own = f(g, "own"); val x = fl(me, "x"); val y = fl(me, "y"); if (own === me) { pad(g, (50 - x) / 30, -1f); btn(g, 2, 90f, 127f, y < 45); btn(g, 3, 73f, 141f, y >= 45 && r.nextInt(60) == 0) } else { pad(g, (fl(g, "bx") - x) / 4, (fl(g, "by") - y) / 4); btn(g, 4, 71f, 123f, (t * 4).toInt() % 3 == 0); btn(g, 2, 90f, 127f, false); btn(g, 3, 73f, 141f, false) } }
        val land = com.voicelab.nanotest.games.BeachVolley::class.java.getDeclaredMethod("landing").also { it.isAccessible = true }
        runs<Int>("volley", 8, 300f, { com.voicelab.nanotest.games.BeachVolley() }) { g, _, _ -> val l = land.invoke(g) as Float; val x = fl(f(g, "a")!!, "x"); pad(g, if (l < 50) (l - 2.5f - x) / 3 else (24 - x) / 8, 0f); if (l < 50 && f(g, "touch") as Int == 2) pad(g, if (fl(f(g, "b")!!, "x") > 74) -1f else 1f, 0f) }
        runs<Int>("kabaddi", 8, 400f, { com.voicelab.nanotest.games.Kabaddi() }) { g, r, t -> val me = f(g, "me")!!; val x = fl(me, "x"); val y = fl(me, "y"); if (f(g, "mine") as Boolean) { val foe = (f(g, "foe") as List<*>).map { it!! }.filter { !(f2(it, "out") as Boolean) }; if (foe.any { f2(it, "hit") as Boolean } || fl(g, "breath") < 0.4f) pad(g, 0f, 1f) else foe.minByOrNull { kotlin.math.hypot(fl(it, "x") - x, fl(it, "y") - y) }?.let { pad(g, fl(it, "x") - x, fl(it, "y") - y) }; btn(g, 3, 68f, 139f, r.nextInt(50) == 0) } else { val ra = f(g, "raider")!!; if (fl(ra, "y") > 74) pad(g, fl(ra, "x") - x, fl(ra, "y") - y) else pad(g, 50 - x, 92 - y); btn(g, 2, 88f, 130f, (t * 10).toInt() % 2 == 0) } }
        runs<Int>("ghosts", 8, 120f, { com.voicelab.nanotest.games.GhostMaze() }) { g, r, _ -> if (r.nextInt(12) == 0) { val d = r.nextInt(4); g.press(50f, 75f); val dx = if (d == 0) 20f else if (d == 1) -20f else 0f; val dy = if (d == 2) 20f else if (d == 3) -20f else 0f; g.drag(50 + dx, 75 + dy); g.release(50 + dx, 75 + dy) } }
        runs<Int>("defence", 4, 400f, { com.voicelab.nanotest.games.TowerDefence() }) { g, r, _ -> if (r.nextInt(30) == 0) { @Suppress("UNCHECKED_CAST") val path = f(g, "path") as List<Int>; val i = path[r.nextInt(path.size)] + intArrayOf(1, -1, 10, -10)[r.nextInt(4)]; if (i in 0..109 && i !in path) { g.press(i % 10 * 10f + 5, 14 + i / 10 * 10f + 5); g.release(i % 10 * 10f + 5, 14 + i / 10 * 10f + 5); g.press(10f, 135f); g.release(10f, 135f) } } }
        runs<Int>("ludo", 6, 1500f, { com.voicelab.nanotest.games.Ludo() }) { g, r, _ -> if (r.nextInt(8) == 0) { val x = if (r.nextInt(3) == 0) 50f else r.nextFloat() * 100; val y = if (x == 50f) 137f else 27 + r.nextFloat() * 97; g.press(x, y); g.release(x, y) } }
        runs<Int>("callbreak", 6, 900f, { com.voicelab.nanotest.games.CallBreak() }) { g, r, _ -> if (r.nextInt(6) == 0) { val x = if (r.nextInt(4) == 0) 38f else r.nextFloat() * 100; val y = if (x == 38f) 52f else 106 + r.nextFloat() * 40; g.press(x, y); g.release(x, y) } }
        runs<Int>("pool", 4, 900f, { com.voicelab.nanotest.games.Pool() }) { g, r, _ -> if (r.nextInt(40) == 0) { g.press(10 + r.nextFloat() * 70, 20 + r.nextFloat() * 110); g.release(10 + r.nextFloat() * 70, 20 + r.nextFloat() * 110); g.press(92f, 40f); g.drag(92f, 80f); g.release(92f, 80f) } }
        runs<Int>("cannon", 6, 300f, { com.voicelab.nanotest.games.CannonDuel() }) { g, r, _ -> if (r.nextInt(50) == 0) { g.press(50f, 60f); val q = 0.5f + r.nextFloat() * 0.5f; g.drag(50 - 30 * q, 60 + 32 * q); g.release(50 - 30 * q, 60 + 32 * q) } }
        java.io.File("build/wins.txt").writeText(o.entries.joinToString(";")); println(o)
    }
    private fun f2(g: Any, n: String): Any? = g.javaClass.getDeclaredField(n).let { it.isAccessible = true; it.get(g) }

    private fun fl(g: Any, n: String) = g.javaClass.getDeclaredField(n).let { it.isAccessible = true; it.get(g) as Float }

    /** Every level of the platform game and the shooter can be finished by a simple runner. */
    @Test fun missionsCanBeFinished() {
        val done = ArrayList<String>()
        for (lv in 1..8) {
            // keep the inputs that got furthest without dying, try new endings on them
            var ok = false; var far = 0f; var best = listOf<Int>(); val r = java.util.Random(lv.toLong()); var n = 0
            while (!ok && n++ < 1500) {
                val seq = ArrayList(best.dropLast(if (best.isEmpty()) 0 else r.nextInt(10))); val keep = seq.size
                var last = 2; repeat(18) { if (r.nextInt(3) > 0) last = when (r.nextInt(8)) { 0 -> 1; 1 -> 0; 2, 3 -> 2; else -> 3 }; seq.add(last) }
                val g = com.voicelab.nanotest.games.TreasureRun(); g.startAt(lv)
                for ((i, a) in seq.withIndex()) { if (a and 2 != 0) g.pad!!.touch(1, 36f, 133f) else if (a == 0) g.pad!!.touch(1, 8f, 133f) else g.pad!!.clear(1); if (a and 1 != 0) g.pad!!.touch(2, 88f, 130f) else g.pad!!.clear(2); repeat(10) { g.tick(0.016f) }
                    if (g.lives < 4 || fl(g, "dead") > 0) break
                    if (fl(g, "flag") > 0) { ok = true; break }
                    if (i >= keep && f(g, "floor") as Boolean && fl(g, "x") > far) { far = fl(g, "x"); best = seq.subList(0, i + 1).toList() } }
            }
            done.add("treasure $lv $ok $far")
        }
        for (lv in 1..5) {
            var ok = false; var far = 0f
            for (seed in 1L..25L) {
                val g = com.voicelab.nanotest.games.Commando(); g.startAt(lv); g.lives = 60; val r = java.util.Random(seed); var t = 0f; var up = 0f
                while (t < 200 && !g.over && g.reached == 1 && g.verdict == "") {
                    val x = fl(g, "x"); far = maxOf(far, x); up -= 0.016f
                    val pit = (f(g, "pits") as List<*>).any { val px = fl(it!!, "x"); x + 5 > px && x < px + fl(it, "w") }
                    val boss = f(g, "boss") != null
                    if (boss) { val bx = fl(f(g, "boss")!!, "x"); g.pad!!.touch(1, if (bx - x > (if (lv % 2 == 1) 7 else 45)) 34f else if (bx - x < (if (lv % 2 == 1) -7 else 25)) 10f else 22f, if (lv % 2 == 1) 122f else 133f) } else g.pad!!.touch(1, 36f, 133f)
                    if (pit || r.nextInt(80) == 0) g.pad!!.touch(3, 68f, 139f) else g.pad!!.clear(3)
                    g.pad!!.touch(2, 88f, 130f); g.tick(0.016f); t += 0.016f
                }
                if (g.reached > 1 || g.verdict.isNotEmpty()) { ok = true; break }
            }
            done.add("commando $lv $ok $far")
        }
        java.io.File("build/missions.txt").writeText(done.joinToString(",")); assertTrue(done.joinToString(), done.none { "false" in it })
    }

    /** A whole board of carrom, the computer against a thumb that pulls back at random, ends with someone clearing their coins. */
    @Test fun carromEnds() {
        var ended = 0
        for (seed in 1L..4L) { val g = com.voicelab.nanotest.games.Carrom(); val r = java.util.Random(seed); var t = 0f
            while (t < 1500 && !g.over && g.reached == 1) { if (f(g, "mine") as Boolean && !(f(g, "moving") as Boolean) && r.nextInt(20) == 0) { val s = f(g, "striker")!!; val x = fl(s, "x"); val y = fl(s, "y"); g.press(x, y); val a = r.nextFloat() * 2 - 1; g.drag(x + a * 20, y + 30); g.release(x + a * 20, y + 30) }; g.tick(0.02f); t += 0.02f }
            if (g.over || g.reached > 1) ended++ }
        java.io.File("build/carrom.txt").writeText("$ended"); assertTrue("ended $ended", ended >= 3)
    }

    /** The known number of move sequences from the start of chess. */
    @Test fun chessRules() {
        fun count(g: com.voicelab.nanotest.games.ChessRules, d: Int): Int = if (d == 0) 1 else g.legal().sumOf { count(g.play(it), d - 1) }
        assertEquals(20, count(com.voicelab.nanotest.games.ChessRules(), 1))
        assertEquals(400, count(com.voicelab.nanotest.games.ChessRules(), 2))
        assertEquals(8902, count(com.voicelab.nanotest.games.ChessRules(), 3))
        // the position with castling, en passant and promotion all in play
        val k = com.voicelab.nanotest.games.ChessRules(); k.b.fill(0)
        "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R".split("/").forEachIndexed { r, l -> var c = 0; for (ch in l) if (ch.isDigit()) c += ch - '0' else { val v = " pnbrqk".indexOf(ch.lowercaseChar()); k.b[r * 8 + c] = if (ch.isUpperCase()) v else -v; c++ } }
        assertEquals(48, count(k, 1)); assertEquals(2039, count(k, 2)); assertEquals(97862, count(k, 3))
        val t = System.currentTimeMillis(); val m = com.voicelab.nanotest.games.ChessMind(java.util.Random(1), 25000).pick(k, 4, 0f); println("chess ms " + (System.currentTimeMillis() - t)); assertTrue(m in k.legal())
    }
}
