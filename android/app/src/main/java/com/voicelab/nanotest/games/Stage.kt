package com.voicelab.nanotest.games

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

/** On-screen controls below the action: a stick on the left and round buttons on the right. Every finger counts. */
class Pad(private val names: List<String>) {
    private class Btn(val x: Float, val y: Float, val r: Float)
    private val btns = names.indices.map { i -> when (names.size) { 1 -> Btn(84f, 135f, 11f); 2 -> if (i == 0) Btn(88f, 130f, 9.5f) else Btn(68f, 139f, 9.5f); else -> listOf(Btn(90f, 127f, 8.5f), Btn(73f, 141f, 8.5f), Btn(71f, 123f, 8.5f))[i] } }
    private val fingers = HashMap<Int, FloatArray>()
    private val was = BooleanArray(names.size)
    /** Stick, -1 to 1 each way. */
    var x = 0f
    var y = 0f
    val held = BooleanArray(names.size)
    /** True for the one step in which the button went down. */
    val hit = BooleanArray(names.size)
    private var queued = BooleanArray(names.size)

    fun touch(id: Int, px: Float, py: Float) {
        fingers[id] = floatArrayOf(px, py)
        for ((i, b) in btns.withIndex()) if (hypot(px - b.x, py - b.y) < b.r + 5) queued[i] = true
    }
    fun clear(id: Int) { fingers.remove(id) }

    fun step() {
        x = 0f; y = 0f
        for (f in fingers.values) if (f[0] < 50 && f[1] > 108) { val dx = (f[0] - CX) / 11; val dy = (f[1] - CY) / 11; val m = maxOf(1f, hypot(dx, dy)); x = dx / m; y = dy / m }
        for ((i, b) in btns.withIndex()) {
            held[i] = fingers.values.any { hypot(it[0] - b.x, it[1] - b.y) < b.r + 4 && it[0] >= 50 } || (queued[i] && !was[i])
            hit[i] = held[i] && !was[i]; was[i] = held[i]; queued[i] = false
        }
    }

    fun draw(p: Pen) {
        p.rect(-60f, 114f, 220f, 140f, 0xFF12131A.toInt())
        p.circle(CX, CY, 15f, 0x22FFFFFF); p.ring(CX, CY, 15f, 0x55FFFFFF, 0.8f)
        p.poly(0x66FFFFFF, CX - 13, CY, CX - 10, CY - 2.2f, CX - 10, CY + 2.2f); p.poly(0x66FFFFFF, CX + 13, CY, CX + 10, CY - 2.2f, CX + 10, CY + 2.2f)
        p.circle(CX + x * 8, CY + y * 8, 7f, 0xCCFFFFFF.toInt())
        for ((i, b) in btns.withIndex()) { p.circle(b.x, b.y, b.r * if (held[i]) 0.92f else 1f, COL[i]); p.text(names[i], b.x, b.y, if (names[i].length > 4) 3.6f else 4.2f, WHITE) }
    }
    companion object { const val CX = 22f; const val CY = 133f; private val COL = intArrayOf(0xFFE8402F.toInt(), 0xFF2E6BFF.toInt(), 0xFFE39A00.toInt()) }
}

/** A game with a stick and buttons. The action is drawn in the top 114 of the board. */
abstract class PadGame(bg: Int, hint: String, vararg buttons: String) : Game(bg, hint) {
    init { pad = Pad(buttons.toList()); ground = 0xFF12131A.toInt() }
    protected val c get() = pad!!
}

/** A person in flat colours, drawn from the feet up. */
class Look(val skin: Int = SKIN, val top: Int = RED, val legs: Int = NAVY, val hair: Int = INK, val band: Int = 0, val helmet: Boolean = false, val bare: Boolean = false, val beard: Boolean = false)

object Person {
    private fun limb(p: Pen, x: Float, y: Float, x2: Float, y2: Float, len: Float, bend: Float, c: Int, w: Float, end: Int) {
        val dx = x2 - x; val dy = y2 - y; val d = hypot(dx, dy).coerceIn(0.01f, len * 2 - 0.01f)
        val h = sqrt(len * len - d * d / 4).let { if (it.isNaN()) 0f else it }; val mx = x + dx / 2 - dy / hypot(dx, dy).coerceAtLeast(0.01f) * h * bend; val my = y + dy / 2 + dx / hypot(dx, dy).coerceAtLeast(0.01f) * h * bend
        p.line(x, y, mx, my, c, w); p.line(mx, my, x2, y2, c, w * 0.9f); p.circle(x2, y2, w * 0.55f, end)
    }

    /** [s] is the height; [dir] 1 or -1; [walk] the phase of the step, [air] knees up; [ax],[ay] where the front hand reaches (units of s), or NaN for swinging arms. */
    fun draw(p: Pen, x: Float, y: Float, s: Float, dir: Int, k: Look, walk: Float, moving: Boolean, air: Boolean = false, crouch: Float = 0f, ax: Float = Float.NaN, ay: Float = 0f, bx: Float = Float.NaN, by: Float = 0f, kick: Float = 0f, lean: Float = 0f) {
        val d = dir.toFloat()
        val hip = y - s * (0.46f - 0.2f * crouch); val hx = x - d * s * 0.02f
        val shY = hip - s * 0.3f; val shX = hx + d * s * (0.03f + lean)
        val sw = if (moving) kotlin.math.sin(walk) else 0f; val sw2 = if (moving) kotlin.math.cos(walk) else 0f
        val w = s * 0.105f
        // back arm, back leg
        if (bx.isNaN()) limb(p, shX - d * s * 0.04f, shY + s * 0.03f, shX - d * s * (0.1f + 0.14f * sw), hip + s * 0.02f, s * 0.17f, d, dark(k.top), w * 0.85f, k.skin)
        else limb(p, shX, shY + s * 0.03f, shX + d * bx * s, shY + by * s, s * 0.2f, -d, dark(k.top), w * 0.85f, k.skin)
        val f1x = if (air) x - d * s * 0.14f else x - d * s * (0.08f + 0.2f * sw) ; val f1y = if (air) y - s * 0.16f else y - s * 0.1f * maxOf(0f, -sw2) * (if (moving) 1f else 0f)
        limb(p, hx, hip, f1x, f1y, s * 0.25f, -d, dark(k.legs), w, dark(0xFF3A2A20.toInt()))
        if (kick > 0) limb(p, hx, hip, hx + d * s * (0.2f + 0.45f * kick), hip - s * 0.12f * kick, s * 0.34f, d, k.legs, w, 0xFF3A2A20.toInt())
        else { val f2x = if (air) x + d * s * 0.16f else x + d * s * (0.08f + 0.2f * sw); val f2y = if (air) y - s * 0.22f else y - s * 0.1f * maxOf(0f, sw2) * (if (moving) 1f else 0f); limb(p, hx, hip, f2x, f2y, s * 0.25f, -d, k.legs, w, 0xFF3A2A20.toInt()) }
        // body
        p.poly(if (k.bare) k.skin else k.top, shX - s * 0.12f, shY - s * 0.01f, shX + s * 0.12f, shY - s * 0.01f, hx + s * 0.09f, hip + s * 0.03f, hx - s * 0.09f, hip + s * 0.03f)
        p.rect(hx - s * 0.1f, hip - s * 0.03f, s * 0.2f, s * 0.06f, dark(k.legs), s * 0.02f)
        // head
        val hdX = shX + d * s * 0.03f; val hdY = shY - s * 0.14f
        p.rect(shX - s * 0.03f, shY - s * 0.06f, s * 0.07f, s * 0.08f, dark(k.skin))
        p.circle(hdX, hdY, s * 0.115f, k.skin)
        if (k.beard) p.arc(hdX, hdY, s * 0.085f, 20f, 140f, if (k.helmet) 0xFF241812.toInt() else k.hair, s * 0.06f)
        if (k.helmet) { p.arc(hdX, hdY, s * 0.085f, 180f, 180f, k.hair, s * 0.09f); p.rect(hdX - s * 0.14f, hdY - s * 0.03f, s * 0.28f, s * 0.04f, k.hair, s * 0.02f) }
        else p.arc(hdX, hdY, s * 0.088f, if (dir > 0) 165f else 195f, if (dir > 0) 150f else 150f, k.hair, s * 0.07f)
        if (k.band != 0) { p.rect(hdX - s * 0.12f, hdY - s * 0.055f, s * 0.24f, s * 0.04f, k.band); p.line(hdX - d * s * 0.11f, hdY - s * 0.03f, hdX - d * s * 0.24f, hdY + s * (0.02f + 0.04f * sw), k.band, s * 0.035f) }
        p.circle(hdX + d * s * 0.055f, hdY - s * 0.005f, s * 0.016f, INK)
        // front arm
        if (ax.isNaN()) limb(p, shX + d * s * 0.02f, shY + s * 0.03f, shX + d * s * (0.1f + 0.14f * sw), hip + s * 0.0f, s * 0.17f, d, k.top, w * 0.85f, k.skin)
        else limb(p, shX + d * s * 0.02f, shY + s * 0.03f, shX + d * ax * s, shY + ay * s, s * 0.2f, d, if (k.bare) k.skin else k.top, w * 0.85f, k.skin)
    }
    fun dark(c: Int, f: Float = 0.72f): Int = (c and 0xFF000000.toInt()) or (((c shr 16 and 255) * f).toInt() shl 16) or (((c shr 8 and 255) * f).toInt() shl 8) or ((c and 255) * f).toInt()
}

/** Scenery behind the action, at three depths. */
object Scene {
    fun hills(p: Pen, cam: Float, depth: Float, base: Float, amp: Float, step: Float, c: Int) {
        val o = cam * depth; var i = kotlin.math.floor((o - 10) / step).toInt()
        while (i * step - o < 112) { val x = i * step - o; val t = base - amp * (0.5f + 0.5f * kotlin.math.abs(kotlin.math.sin(i * 12.9898f))); p.poly(c, x - step * 0.8f, 116f, x, t, x + step * 0.8f, 116f); i++ }
    }
    fun towers(p: Pen, cam: Float, depth: Float, base: Float, amp: Float, step: Float, c: Int, lit: Int) {
        val o = cam * depth; var i = kotlin.math.floor((o - 10) / step).toInt()
        while (i * step - o < 112) { val x = i * step - o; val q = kotlin.math.abs(kotlin.math.sin(i * 78.233f)); val t = base - amp * q; p.rect(x, t, step * 0.86f, 116 - t, c); var y = t + 3; var n = 0; while (y < base + 6) { for (k in 0..2) if (kotlin.math.sin(i * 3.1f + n * 7.7f + k * 2.3f) > 0.2f) p.rect(x + step * (0.12f + 0.24f * k), y, step * 0.13f, 2f, lit); y += 5; n++ }; i++ }
    }
    fun palms(p: Pen, cam: Float, depth: Float, base: Float, step: Float, trunk: Int, leaf: Int) {
        val o = cam * depth; var i = kotlin.math.floor((o - 20) / step).toInt()
        while (i * step - o < 125) { val x = i * step - o; val q = 22f + 12f * kotlin.math.abs(kotlin.math.sin(i * 5.3f)); p.line(x, base, x + 2, base - q, trunk, 2f); for (a in 0 until 6) { val g = a * 1.05f + 0.3f; p.line(x + 2, base - q, x + 2 + kotlin.math.cos(g) * 9, base - q + kotlin.math.sin(g) * 4 + 2, leaf, 2.2f) }; i++ }
    }
    fun clouds(p: Pen, cam: Float, t: Float, c: Int) { for (i in 0..4) { val x = ((i * 37f - cam * 0.1f - t * 1.5f) % 150 + 150) % 150 - 25; val y = 10f + (i * 17 % 26); p.circle(x, y, 4f, c); p.circle(x + 5, y - 1.5f, 5f, c); p.circle(x + 10, y, 4f, c); p.rect(x, y, 10f, 4f, c, 2f) } }
    fun bar(p: Pen, x: Float, y: Float, w: Float, f: Float, c: Int, back: Int = 0x66000000) { p.rect(x - 0.6f, y - 0.6f, w + 1.2f, 4.2f, back, 1.5f); if (f > 0) p.rect(x, y, w * min(1f, f), 3f, c, 1f) }
    fun near(a: Float, b: Float, d: Float) = abs(a - b) < d
}
