package com.voicelab.nanotest

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Penalty shoot-out: swipe the ball at the goal, three misses end the game. The keeper gets quicker as you score. */
@SuppressLint("ViewConstructor")
class Football(ctx: Context, private val store: Store) : LiveView(ctx) {
    private enum class S { READY, FLY, RESULT, OVER }
    private class Bit(var x: Float, var y: Float, var vx: Float, var vy: Float, val color: Int, var life: Float)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Ui.display(ctx) }
    private val r = RectF()
    private val clip = Path()
    private val path = Path()
    private val rnd = java.util.Random()
    private val bits = ArrayList<Bit>()
    private val party = intArrayOf(0xFFFF5A1F.toInt(), 0xFFFFD34E.toInt(), 0xFFFFFFFF.toInt(), 0xFF4D96FF.toInt())

    private var state = S.READY
    private var score = 0
    private var lives = 3
    private var t = 0f          // seconds in this state
    private var aimX = 0f       // where the shot goes, in goal units: -1..1 across, 0..1 up
    private var aimY = 0f
    private var curve = 0f
    private var keeperX = 0f    // goal units
    private var dive = 0f       // -1 left, 1 right
    private var diveFrom = 0f
    private var diveTo = 0f
    private var goal = false
    private var saved = false
    private var word = ""
    private var shake = 0f      // net bulge
    private var downX = 0f
    private var downY = 0f

    init { isClickable = true; contentDescription = "Football game. Swipe the ball towards the goal. Double tap to shoot." }

    private fun reach() = 0.23f + min(score, 20) * 0.006f
    private fun swing() = 0.9f + min(score, 25) * 0.07f

    private fun next(s: S) { state = s; t = 0f }

    private fun shoot(x: Float, y: Float, bend: Float) {
        if (state != S.READY) return
        aimX = x; aimY = y; curve = bend
        diveFrom = keeperX
        // the keeper reads most shots but not all of them, and can only get so far
        val read = rnd.nextFloat() < 0.5f + min(score, 20) * 0.02f
        val want = if (read) x + (rnd.nextFloat() - 0.5f) * 0.3f else keeperX + (if (rnd.nextBoolean()) 0.6f else -0.6f)
        val far = 0.55f + min(score, 20) * 0.012f
        diveTo = (keeperX + (want - keeperX).coerceIn(-far, far)).coerceIn(-0.95f, 0.95f)
        dive = ((diveTo - diveFrom) / 0.5f).coerceIn(-1f, 1f)
        if (store.haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        next(S.FLY)
        invalidate()
    }

    private fun land() {
        val inside = abs(aimX) < 0.96f && aimY < 0.95f
        saved = inside && abs(aimX - diveTo) < reach() + abs(dive) * 0.1f && aimY < 0.86f
        goal = inside && !saved
        if (goal) {
            val corner = abs(aimX) > 0.7f && aimY > 0.55f
            score += if (corner) 2 else 1
            word = if (corner) "TOP CORNER! +2" else arrayOf("GOAL!", "WHAT A SHOT!", "GOLAZO!")[rnd.nextInt(3)]
            shake = 1f
            if (Ease.on) repeat(36) {
                val a = -PI.toFloat() * rnd.nextFloat(); val v = height * (0.3f + 0.6f * rnd.nextFloat())
                bits.add(Bit(gx(aimX), gy(aimY), cos(a) * v, sin(a) * v, party[it % party.size], 1f))
            }
            if (store.haptics) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        } else {
            lives--
            word = if (saved) "SAVED!" else "MISSED!"
        }
        next(S.RESULT)
    }

    // goal geometry
    private val gw get() = min(width * 0.40f, height * 0.66f)
    private val gTop get() = height * 0.15f
    private val gBase get() = height * 0.52f
    private fun gx(x: Float) = width / 2f + x * gw
    private fun gy(y: Float) = gBase - y * (gBase - gTop)

    override fun paint(c: Canvas, dt: Float) {
        val w = width.toFloat(); val h = height.toFloat()
        t += dt
        shake = max(0f, shake - dt * 1.6f)
        when (state) {
            S.READY -> keeperX = sin(time * swing()) * 0.42f
            S.FLY -> { keeperX = diveFrom + (diveTo - diveFrom) * Ease.out.getInterpolation((t / 0.5f).coerceIn(0f, 1f)); if (t > 0.52f) land() }
            S.RESULT -> if (t > 1.15f) { if (lives <= 0) { store.bestGoals = max(store.bestGoals, score); next(S.OVER) } else { next(S.READY) } }
            S.OVER -> {}
        }
        clip.reset(); r.set(0f, 0f, w, h); val rad = Ui.dp(context, 22f); clip.addRoundRect(r, rad, rad, Path.Direction.CW)
        c.save(); c.clipPath(clip)
        field(c, w, h)
        net(c)
        if (state == S.RESULT && goal) { ball(c, min(1f, 1f + t)); keeper(c) } else { keeper(c); ball(c, 1f) }
        val it = bits.iterator()
        while (it.hasNext()) {
            val b = it.next(); b.vy += h * 1.1f * dt; b.x += b.vx * dt; b.y += b.vy * dt; b.life -= dt * 0.9f
            if (b.life <= 0) it.remove() else { p.style = Paint.Style.FILL; p.color = b.color; c.save(); c.rotate(b.life * 500, b.x, b.y); c.drawRect(b.x - h * 0.012f, b.y - h * 0.007f, b.x + h * 0.012f, b.y + h * 0.007f, p); c.restore() }
        }
        hud(c, w, h)
        c.restore()
    }

    private fun field(c: Canvas, w: Float, h: Float) {
        p.style = Paint.Style.FILL
        p.color = 0xFF7CC6F5.toInt(); c.drawRect(0f, 0f, w, h * 0.45f, p)
        // crowd
        val d = h * 0.036f
        for (row in 0..5) for (i in 0..(w / (d * 1.5f)).toInt() + 1) {
            val k = (i * 7 + row * 13) % 6
            p.color = intArrayOf(0xFF2F5D8C.toInt(), 0xFFE4572E.toInt(), 0xFFFFD34E.toInt(), 0xFF2F5D8C.toInt(), 0xFFF7F7F7.toInt(), 0xFF24476B.toInt())[k]
            val hop = if (state == S.RESULT && goal && Ease.on) abs(sin(time * 11 + i * 1.7f + row)) * d * 0.7f else 0f
            c.drawCircle(i * d * 1.5f + (row % 2) * d * 0.7f, h * 0.10f + row * d * 1.25f - hop, d * 0.5f, p)
        }
        p.color = 0xFF1E3A5F.toInt(); c.drawRect(0f, h * 0.345f, w, h * 0.415f, p)
        // pitch in flat stripes
        val top = h * 0.415f
        for (i in 0..6) {
            p.color = if (i % 2 == 0) 0xFF3FA34D.toInt() else 0xFF48B357.toInt()
            c.drawRect(0f, top + (h - top) * (i / 7f) * (0.6f + 0.4f * i / 7f), w, h, p)
        }
        p.style = Paint.Style.STROKE; p.color = 0xCCFFFFFF.toInt(); p.strokeWidth = h * 0.009f
        c.drawLine(0f, gBase, w, gBase, p)
        path.reset(); path.moveTo(w / 2 - gw * 1.25f, gBase); path.lineTo(w / 2 - gw * 1.55f, h * 0.70f); path.lineTo(w / 2 + gw * 1.55f, h * 0.70f); path.lineTo(w / 2 + gw * 1.25f, gBase); c.drawPath(path, p)
    }

    private fun net(c: Canvas) {
        p.style = Paint.Style.FILL; p.color = 0x55FFFFFF; c.drawRect(gx(-1f), gTop, gx(1f), gBase, p)
        p.style = Paint.Style.STROKE; p.color = 0xAAFFFFFF.toInt(); p.strokeWidth = height * 0.004f
        fun bulge(x: Float, y: Float): Float { val q = hypot(x - gx(aimX), y - gy(aimY)) / gw; return shake * height * 0.05f * max(0f, 1 - q * 1.6f) * (0.6f + 0.4f * sin(time * 18)) }
        for (i in 0..12) {
            val x = gx(-1f + i / 6f); path.reset()
            for (k in 0..8) { val y = gTop + (gBase - gTop) * k / 8; val px = x + (if (x < gx(aimX)) -1 else 1) * bulge(x, y); if (k == 0) path.moveTo(px, y) else path.lineTo(px, y) }
            c.drawPath(path, p)
        }
        for (k in 0..6) {
            val y = gTop + (gBase - gTop) * k / 6; path.reset()
            for (i in 0..16) { val x = gx(-1f + i / 8f); val py = y + bulge(x, y); if (i == 0) path.moveTo(x, py) else path.lineTo(x, py) }
            c.drawPath(path, p)
        }
        p.color = Ui.WHITE; p.strokeWidth = height * 0.024f
        path.reset(); path.moveTo(gx(-1f), gBase); path.lineTo(gx(-1f), gTop); path.lineTo(gx(1f), gTop); path.lineTo(gx(1f), gBase); c.drawPath(path, p)
    }

    private fun keeper(c: Canvas) {
        val u = (gBase - gTop) / 10f
        val f = when (state) { S.FLY -> (t / 0.5f).coerceIn(0f, 1f); S.RESULT -> 1f; else -> 0f }
        val bob = if (state == S.READY && Ease.on) abs(sin(time * 6)) * u * 0.35f else 0f
        val lift = if (f > 0) sin(f * PI.toFloat() * (if (state == S.RESULT) 0.75f else 0.6f)) * u * 2.2f * min(1f, abs(dive) + 0.3f) else 0f
        c.save()
        c.translate(gx(keeperX), gBase - bob - lift)
        c.rotate(dive * f * 62f)
        p.style = Paint.Style.STROKE
        // legs
        p.strokeWidth = u * 1.15f; p.color = 0xFF1B1B2F.toInt()
        c.drawLine(-u * 0.8f, -u * 2.8f, -u * 1.3f, -u * 0.4f, p); c.drawLine(u * 0.8f, -u * 2.8f, u * 1.3f, -u * 0.4f, p)
        p.strokeWidth = u * 0.95f; p.color = 0xFFFFFFFF.toInt()
        c.drawLine(-u * 1.3f, -u * 0.5f, -u * 1.6f, -u * 0.3f, p); c.drawLine(u * 1.3f, -u * 0.5f, u * 1.6f, -u * 0.3f, p)
        // arms
        val up = 1.2f + 2.6f * f
        p.strokeWidth = u * 1.0f; p.color = 0xFFFF5A1F.toInt()
        c.drawLine(-u * 1.1f, -u * 5.4f, -u * 2.7f, -u * (4.6f + up), p); c.drawLine(u * 1.1f, -u * 5.4f, u * 2.7f, -u * (4.6f + up), p)
        p.style = Paint.Style.FILL; p.color = 0xFFFFD34E.toInt()
        c.drawCircle(-u * 2.8f, -u * (4.9f + up), u * 0.85f, p); c.drawCircle(u * 2.8f, -u * (4.9f + up), u * 0.85f, p)
        // body, head
        p.color = 0xFFFF5A1F.toInt(); r.set(-u * 1.5f, -u * 6.2f, u * 1.5f, -u * 2.5f); c.drawRoundRect(r, u * 0.9f, u * 0.9f, p)
        p.color = Ui.WHITE; text.color = Ui.WHITE; text.textSize = u * 1.9f; c.drawText("1", 0f, -u * 3.6f, text)
        p.color = 0xFFC4854F.toInt(); c.drawCircle(0f, -u * 7.3f, u * 1.15f, p)
        p.color = 0xFF221A16.toInt(); r.set(-u * 1.2f, -u * 8.6f, u * 1.2f, -u * 6.2f); c.drawArc(r, 180f, 180f, true, p)
        c.drawCircle(-u * 0.4f, -u * 7.1f, u * 0.14f, p); c.drawCircle(u * 0.4f, -u * 7.1f, u * 0.14f, p)
        c.restore()
    }

    private fun ball(c: Canvas, @Suppress("UNUSED_PARAMETER") k: Float) {
        val sx = width / 2f; val sy = height * 0.86f; val big = height * 0.072f
        var x = sx; var y = sy; var s = big; var spin = 0f
        if (state == S.FLY || state == S.RESULT) {
            val f = if (state == S.FLY) (t / 0.52f).coerceIn(0f, 1f) else 1f
            val e = 1 - (1 - f) * (1 - f) * 0.35f - 0.35f * (1 - f)
            x = sx + (gx(aimX) - sx) * e + sin(f * PI.toFloat()) * curve * width * 0.12f
            y = sy + (gy(aimY) - sy) * e - sin(f * PI.toFloat()) * height * 0.05f
            s = big * (1 - 0.48f * f); spin = f * 520
            if (state == S.RESULT) {
                if (goal) y += (gBase - s - gy(aimY)) * Ease.out.getInterpolation(min(1f, t * 1.6f))
                else if (saved) { x += (if (aimX >= 0) 1 else -1) * t * width * 0.28f; y += height * 0.30f * t }
                else { s *= max(0.2f, 1 - t * 0.7f); y -= t * height * 0.12f }
            }
        }
        p.style = Paint.Style.FILL
        if (state == S.READY || state == S.OVER) { p.color = 0x33000000; r.set(x - s, y + s * 0.75f, x + s, y + s * 1.2f); c.drawOval(r, p) }
        c.save(); c.translate(x, y); c.rotate(spin)
        p.color = Ui.WHITE; c.drawCircle(0f, 0f, s, p)
        p.color = 0xFF1A1A1A.toInt(); poly(c, 0f, 0f, s * 0.36f, -90f)
        for (i in 0..4) { val a = Math.toRadians(-90.0 + 72 * i); poly(c, cos(a).toFloat() * s * 0.86f, sin(a).toFloat() * s * 0.86f, s * 0.25f, 90f + 72f * i) }
        p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.07f
        for (i in 0..4) { val a = Math.toRadians(-90.0 + 72 * i); c.drawLine(cos(a).toFloat() * s * 0.36f, sin(a).toFloat() * s * 0.36f, cos(a).toFloat() * s * 0.66f, sin(a).toFloat() * s * 0.66f, p) }
        c.drawCircle(0f, 0f, s * 0.97f, p)
        c.restore()
        if (state == S.READY && score == 0 && lives == 3 && Ease.on) { // shows what to do, without words
            val f = (time * 0.8f) % 1f
            p.color = Ui.WHITE; p.alpha = (200 * (1 - f)).toInt(); p.strokeWidth = height * 0.012f; p.style = Paint.Style.STROKE
            val ay = sy - big * 1.5f - f * height * 0.1f
            path.reset(); path.moveTo(sx - big * 0.6f, ay + big * 0.5f); path.lineTo(sx, ay); path.lineTo(sx + big * 0.6f, ay + big * 0.5f); c.drawPath(path, p); p.alpha = 255
        }
    }

    private fun poly(c: Canvas, x: Float, y: Float, s: Float, turn: Float) {
        path.reset()
        for (i in 0..4) { val a = Math.toRadians((turn + 72 * i).toDouble()); val px = x + cos(a).toFloat() * s; val py = y + sin(a).toFloat() * s; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
        path.close(); c.drawPath(path, p)
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, fill: Int) {
        text.textSize = size
        text.style = Paint.Style.STROKE; text.strokeWidth = size * 0.18f; text.strokeJoin = Paint.Join.ROUND; text.color = Ui.BLACK; c.drawText(s, x, y, text)
        text.style = Paint.Style.FILL; text.color = fill; c.drawText(s, x, y, text)
    }

    private fun hud(c: Canvas, w: Float, h: Float) {
        val m = h * 0.07f
        text.textAlign = Paint.Align.LEFT; label(c, "$score", m, h * 0.115f, h * 0.095f, Ui.WHITE)
        text.textAlign = Paint.Align.RIGHT; label(c, "Best ${store.bestGoals}", w - m, h * 0.10f, h * 0.06f, Ui.WHITE)
        text.textAlign = Paint.Align.CENTER
        p.style = Paint.Style.FILL
        for (i in 0..2) { p.color = if (i < lives) Ui.WHITE else 0x55000000; c.drawCircle(w / 2 + (i - 1) * h * 0.055f, h * 0.075f, h * 0.019f, p) }
        if (state == S.RESULT) {
            val k = if (Ease.on) Ease.out.getInterpolation(min(1f, t * 4)) else 1f
            label(c, word, w / 2, h * 0.66f, min(h * 0.13f, w * 0.085f) * (0.6f + 0.4f * k), if (goal) 0xFFFFD34E.toInt() else Ui.WHITE)
        }
        if (state == S.OVER) {
            p.color = 0xB3000000.toInt(); c.drawRect(0f, 0f, w, h, p)
            text.style = Paint.Style.FILL; text.color = Ui.WHITE; text.textSize = h * 0.2f; c.drawText("$score", w / 2, h * 0.47f, text)
            text.textSize = h * 0.07f; text.color = 0xFFFFD34E.toInt(); c.drawText(if (score > 0 && score >= store.bestGoals) "New best" else "Best ${store.bestGoals}", w / 2, h * 0.58f, text)
            text.color = Ui.WHITE; c.drawText("Tap to play again", w / 2, h * 0.75f, text)
        }
    }

    private fun again() { score = 0; lives = 3; bits.clear(); next(S.READY); invalidate() }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (state == S.OVER && t > 0.4f) { again(); return true }
                downX = e.x; downY = e.y
                // only a touch on the pitch is a shot; higher up the page can still be scrolled
                if (state == S.READY && e.y > height * 0.5f) parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                val dx = e.x - downX; val dy = e.y - downY
                if (state == S.READY && dy < -height * 0.06f) {
                    val x = (dx / -dy * 0.62f * height / gw * 0.55f).coerceIn(-1.35f, 1.35f)
                    val y = (-dy / (height * 0.78f)).coerceIn(0.12f, 1.15f)
                    shoot(x, y, (e.x - width / 2f) / width * 0.5f)
                } else if (state == S.READY && hypot(dx, dy) < Ui.dp(context, 10f) && e.y < gBase + height * 0.05f) shoot(((e.x - width / 2f) / gw).coerceIn(-1.35f, 1.35f), ((gBase - e.y) / (gBase - gTop)).coerceIn(0.1f, 1.15f), 0f)
            }
            MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    /** Screen readers and switches: a shot at a random spot. */
    override fun performClick(): Boolean {
        super.performClick()
        if (state == S.OVER) again() else shoot(rnd.nextFloat() * 1.8f - 0.9f, 0.2f + rnd.nextFloat() * 0.7f, 0f)
        return true
    }
}
