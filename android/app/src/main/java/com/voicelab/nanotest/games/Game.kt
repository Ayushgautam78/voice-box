package com.voicelab.nanotest.games

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** What a game draws with. No Android here, so every game is played by a test on the JVM. Text is centred on y. */
interface Pen {
    fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, round: Float = 0f)
    fun circle(x: Float, y: Float, r: Float, color: Int)
    fun ring(x: Float, y: Float, r: Float, color: Int, width: Float)
    /** Part of a ring, degrees clockwise from the right. */
    fun arc(x: Float, y: Float, r: Float, from: Float, sweep: Float, color: Int, width: Float)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float)
    fun poly(color: Int, vararg p: Float)
    /** [align]: -1 starts at x, 0 is centred on x, 1 ends at x. */
    fun text(s: String, x: Float, y: Float, size: Float, color: Int, align: Int = 0)
    fun turn(degrees: Float, x: Float, y: Float, body: () -> Unit)
}

const val INK = 0xFF14141A.toInt()
const val WHITE = -1
const val RED = 0xFFF0473E.toInt()
const val ORANGE = 0xFFFF7A2F.toInt()
const val YELLOW = 0xFFFFC93C.toInt()
const val GREEN = 0xFF2FB573.toInt()
const val TEAL = 0xFF1FA7A0.toInt()
const val SKY = 0xFF7CC6F5.toInt()
const val BLUE = 0xFF3D6BFF.toInt()
const val NAVY = 0xFF18233F.toInt()
const val PURPLE = 0xFF7A4FE0.toInt()
const val PINK = 0xFFF25C9A.toInt()
const val BROWN = 0xFF8A5A3B.toInt()
const val SKIN = 0xFFD39A6A.toInt()
const val GREY = 0xFF8C93A3.toInt()
const val CREAM = 0xFFF7F0E1.toInt()
val BRIGHT = intArrayOf(RED, YELLOW, GREEN, BLUE, PURPLE, ORANGE)

/** Anything that moves. */
class Ob(@JvmField var x: Float, @JvmField var y: Float, @JvmField var vx: Float = 0f, @JvmField var vy: Float = 0f, @JvmField var r: Float = 4f, @JvmField var k: Int = 0, @JvmField var c: Int = WHITE, @JvmField var hp: Int = 1, @JvmField var a: Float = 0f) {
    fun go(dt: Float) { x += vx * dt; y += vy * dt }
    fun hits(o: Ob, slack: Float = 0f) = hypot(x - o.x, y - o.y) < r + o.r - slack
}

/** A small game on a board 100 wide and 150 high. */
abstract class Game(@JvmField val bg: Int, val hint: String) {
    /** Colours that carry on above and below the board on a tall screen. */
    var sky = bg
    var ground = bg
    val w = 100f
    val h = 150f
    var score = 0
    /** Hearts left; below 0 the game does not use them. */
    var lives = -1
    /** Seconds left; below 0 the game is not timed. */
    var left = -1f
    var over = false
    /** On-screen stick and buttons, for games that need them. */
    var pad: Pad? = null
        protected set
    /** The furthest level this player has got to; kept between plays. */
    var reached = 1
    open fun startAt(n: Int) {}
    /** A short line for the end of the game, when there is something to say. */
    var verdict = ""
    var time = 0f
    var shake = 0f
    /** Set when something worth a vibration happened; the view clears it. */
    var bump = false
    private class Pop(val s: String, val x: Float, var y: Float, val c: Int, var life: Float)
    private val pops = ArrayList<Pop>()
    private val bits = ArrayList<Ob>()
    protected val rnd = java.util.Random()
    protected var px = 50f
    protected var py = 100f
    protected var held = false
    private var dx0 = 0f
    private var dy0 = 0f
    private var swiped = false

    protected fun r(a: Float, b: Float) = a + rnd.nextFloat() * (b - a)
    protected fun ri(n: Int) = rnd.nextInt(n)
    protected fun chance(p: Float) = rnd.nextFloat() < p
    protected fun sn(a: Float) = sin(a)
    protected fun cs(a: Float) = cos(a)
    protected val pi = PI.toFloat()

    protected fun add(n: Int, x: Float, y: Float, c: Int = WHITE) { score += n; pops.add(Pop("+$n", x, y, c, 0.9f)) }
    protected fun say(s: String, x: Float, y: Float, c: Int = WHITE) { pops.add(Pop(s, x, y, c, 1f)) }
    protected fun burst(x: Float, y: Float, c: Int, n: Int = 12, v: Float = 45f) = repeat(n) { val a = r(0f, 2 * pi); val q = r(0.3f, 1f) * v; bits.add(Ob(x, y, cs(a) * q, sn(a) * q, r(0.7f, 1.7f), c = c, a = r(0.4f, 0.8f))) }
    protected fun hurt() { lives--; shake = 1f; bump = true; if (lives <= 0) { lives = 0; over = true } }

    protected abstract fun step(dt: Float)
    protected abstract fun paint(p: Pen)
    protected open fun tap(x: Float, y: Float) {}
    /** One of the four directions, as soon as the finger has moved far enough. */
    protected open fun swipe(sx: Int, sy: Int) {}
    protected open fun down(x: Float, y: Float) {}
    protected open fun move(x: Float, y: Float) {}
    /** [dx],[dy] from where the finger went down. */
    protected open fun up(x: Float, y: Float, dx: Float, dy: Float) {}

    fun tick(dt: Float) {
        for (q in pops) { q.y -= 12 * dt; q.life -= dt }
        pops.removeAll { it.life <= 0 }
        for (b in bits) { b.go(dt); b.vy += 40 * dt; b.a -= dt }
        bits.removeAll { it.a <= 0 }
        shake = (shake - dt * 3).coerceAtLeast(0f)
        if (over) return
        time += dt
        if (left >= 0) { left -= dt; if (left <= 0) { left = 0f; over = true; return } }
        step(dt)
    }

    fun draw(p: Pen) {
        paint(p)
        for (b in bits) p.circle(b.x, b.y, b.r, b.c)
        for (q in pops) p.text(q.s, q.x, q.y, 6.5f, q.c)
    }

    fun press(x: Float, y: Float) { if (over) return; pad?.let { it.touch(0, x, y); return }; held = true; px = x; py = y; dx0 = x; dy0 = y; swiped = false; down(x, y) }

    fun drag(x: Float, y: Float) {
        pad?.let { it.touch(0, x, y); return }
        if (over || !held) return
        px = x; py = y; move(x, y)
        val dx = x - dx0; val dy = y - dy0
        if (!swiped && hypot(dx, dy) > 8) { swiped = true; if (abs(dx) > abs(dy)) swipe(if (dx > 0) 1 else -1, 0) else swipe(0, if (dy > 0) 1 else -1) }
    }

    fun release(x: Float, y: Float) {
        pad?.let { it.clear(0); return }
        if (!held) return
        held = false
        if (over) return
        px = x; py = y
        up(x, y, x - dx0, y - dy0)
        if (!swiped && !over) tap(x, y)
    }
}

/** A grid in the middle of the board. */
class Grid(val cols: Int, val rows: Int, val x: Float, val y: Float, val s: Float) {
    fun cx(c: Int) = x + c * s + s / 2
    fun cy(r: Int) = y + r * s + s / 2
    /** Cell index, or -1 outside. */
    fun at(px: Float, py: Float): Int { val c = kotlin.math.floor((px - x) / s).toInt(); val r = kotlin.math.floor((py - y) / s).toInt(); return if (c in 0 until cols && r in 0 until rows) r * cols + c else -1 }
}
