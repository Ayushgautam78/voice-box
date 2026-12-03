package com.voicelab.nanotest

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.voicelab.nanotest.games.Game
import com.voicelab.nanotest.games.Library
import com.voicelab.nanotest.games.Pen
import kotlin.math.min
import kotlin.math.sin

private class CanvasPen(ctx: Context) : Pen {
    lateinit var c: Canvas
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.display(ctx) }
    private val r = RectF()
    private val path = Path()
    private fun fill(color: Int) { p.style = Paint.Style.FILL; p.color = color }
    private fun stroke(color: Int, w: Float, cap: Paint.Cap = Paint.Cap.ROUND) { p.style = Paint.Style.STROKE; p.color = color; p.strokeWidth = w; p.strokeCap = cap }
    override fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, round: Float) { fill(color); r.set(x, y, x + w, y + h); if (round > 0) c.drawRoundRect(r, round, round, p) else c.drawRect(r, p) }
    override fun circle(x: Float, y: Float, r: Float, color: Int) { fill(color); c.drawCircle(x, y, r.coerceAtLeast(0f), p) }
    override fun ring(x: Float, y: Float, r: Float, color: Int, width: Float) { stroke(color, width); c.drawCircle(x, y, r.coerceAtLeast(0f), p) }
    override fun arc(x: Float, y: Float, r: Float, from: Float, sweep: Float, color: Int, width: Float) { stroke(color, width, Paint.Cap.BUTT); this.r.set(x - r, y - r, x + r, y + r); c.drawArc(this.r, from, sweep, false, p) }
    override fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float) { stroke(color, width); c.drawLine(x1, y1, x2, y2, p) }
    override fun poly(color: Int, vararg p: Float) { fill(color); path.reset(); path.moveTo(p[0], p[1]); for (i in 2 until p.size step 2) path.lineTo(p[i], p[i + 1]); path.close(); c.drawPath(path, this.p) }
    override fun text(s: String, x: Float, y: Float, size: Float, color: Int, align: Int) {
        t.color = color; t.textSize = size * 10; t.textAlign = if (align < 0) Paint.Align.LEFT else if (align > 0) Paint.Align.RIGHT else Paint.Align.CENTER
        // very small type sizes are hinted badly, so text is set ten times larger and scaled down
        c.save(); c.translate(x, y); c.scale(0.1f, 0.1f); c.drawText(s, 0f, -(t.ascent() + t.descent()) / 2, t); c.restore()
    }
    override fun turn(degrees: Float, x: Float, y: Float, body: () -> Unit) { c.save(); c.rotate(degrees, x, y); body(); c.restore() }
}

/** Plays one [Library] game: waits for a first touch, keeps score, offers another go. */
@SuppressLint("ViewConstructor")
class GameView(ctx: Context, private val store: Store, private val entry: Library.Entry) : LiveView(ctx) {
    private val pen = CanvasPen(ctx)
    private var g = entry.make()
    private var started = false
    private var ended = 0f
    private var best = store.best(entry.id)
    private val levelKey = "${entry.id}.level"
    private var record = false
    private var s = 1f
    private var ox = 0f
    private var oy = 0f
    private val top get() = Ui.dp(context, 48f)

    init { g.startAt(store.best(levelKey).coerceAtLeast(1)); isClickable = true; isFocusable = true; contentDescription = "${entry.name}. ${g.hint}" }

    override fun paint(c: Canvas, dt: Float) {
        s = min(width / 100f, (height - top) / 150f); ox = (width - 100 * s) / 2; oy = top + (height - top - 150 * s) / 2
        c.drawColor(g.bg)
        if (started) g.tick(dt)
        if (g.reached > store.best(levelKey)) store.best(levelKey, g.reached)
        if (g.bump) { g.bump = false; if (store.haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
        if (g.over) { if (ended == 0f && g.score > best) { record = true; best = g.score; store.best(entry.id, best) }; ended += dt }
        pen.c = c
        c.save()
        c.translate(ox + if (Ease.on) sin(time * 70) * g.shake * 1.2f * s else 0f, oy); c.scale(s, s)
        if (g.sky != g.bg) pen.rect(-ox / s, -oy / s, width / s, oy / s + 1, g.sky)
        if (g.ground != g.bg) pen.rect(-ox / s, 149f, width / s, (height - oy) / s, g.ground)
        g.draw(pen)
        c.restore()
        hud(c)
    }

    private fun hud(c: Canvas) {
        val u = Ui.dp(context, 1f); val ink = if (Tint.dark(g.sky)) Ui.WHITE else Ui.BLACK; val y = top / 2; val w = width.toFloat()
        pen.text("${g.score}", 18 * u, y, 28 * u, ink, -1)
        pen.text("Best $best", w - 18 * u, y, 15 * u, ink, 1)
        if (g.left >= 0) pen.text("%d s".format(kotlin.math.ceil(g.left).toInt()), w / 2, y, 20 * u, if (g.left < 6) 0xFFF0473E.toInt() else ink)
        else if (g.lives >= 0) for (i in 0 until g.lives) heart(w / 2 + (i - (g.lives - 1) / 2f) * 18 * u, y, 6 * u)
        if (!started) { veil(c, 0x8C000000.toInt()); pen.text(entry.name, w / 2, height * 0.42f, 34 * u, Ui.WHITE); lines(g.hint, w / 2, height * 0.42f + 44 * u, 17 * u, w - 60 * u); pen.text("Tap to start", w / 2, height * 0.42f + 120 * u, 17 * u, 0xFFFFC93C.toInt()) }
        if (g.over && ended > 0.5f) {
            veil(c, 0xB3000000.toInt())
            pen.text("${g.score}", w / 2, height * 0.40f, 76 * u, Ui.WHITE)
            pen.text(if (record) "New best" else if (g.verdict != "") g.verdict else "Best $best", w / 2, height * 0.40f + 60 * u, 20 * u, 0xFFFFC93C.toInt())
            pen.text("Tap to play again", w / 2, height * 0.40f + 112 * u, 18 * u, Ui.WHITE)
        }
    }

    private fun heart(x: Float, y: Float, r: Float) { val k = 0xFFF0473E.toInt(); pen.circle(x - r * 0.48f, y - r * 0.2f, r * 0.55f, k); pen.circle(x + r * 0.48f, y - r * 0.2f, r * 0.55f, k); pen.poly(k, x - r, y + r * 0.02f, x + r, y + r * 0.02f, x, y + r) }
    private fun veil(c: Canvas, color: Int) = c.drawColor(color)

    private fun lines(text: String, x: Float, y: Float, size: Float, room: Float) {
        val fit = (room / (size * 0.52f)).toInt(); val out = ArrayList<String>(); var line = ""
        for (word in text.split(" ")) if (line.isEmpty()) line = word else if (line.length + word.length + 1 <= fit) line += " $word" else { out.add(line); line = word }
        out.add(line)
        for ((i, l) in out.withIndex()) pen.text(l, x, y + i * size * 1.35f, size, Ui.WHITE)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = (e.x - ox) / s; val y = (e.y - oy) / s
        val pad = g.pad
        if (pad != null && started && !g.over) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> e.actionIndex.let { pad.touch(e.getPointerId(it), (e.getX(it) - ox) / s, (e.getY(it) - oy) / s) }
                MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) pad.touch(e.getPointerId(i), (e.getX(i) - ox) / s, (e.getY(i) - oy) / s)
                MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> pad.clear(e.getPointerId(e.actionIndex))
                MotionEvent.ACTION_CANCEL -> for (i in 0 until e.pointerCount) pad.clear(e.getPointerId(i))
            }
            invalidate()
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (g.over) { if (ended > 0.7f) again() } else if (!started) started = true else g.press(x, y)
            MotionEvent.ACTION_POINTER_DOWN -> if (started && !g.over) e.actionIndex.let { i -> g.press((e.getX(i) - ox) / s, (e.getY(i) - oy) / s) }
            MotionEvent.ACTION_MOVE -> if (started) { for (h in 0 until e.historySize) g.drag((e.getHistoricalX(h) - ox) / s, (e.getHistoricalY(h) - oy) / s); g.drag(x, y) }
            MotionEvent.ACTION_UP -> g.release(x, y)
            MotionEvent.ACTION_CANCEL -> g.release(x, y)
        }
        invalidate()
        return true
    }

    private fun again() { g = entry.make(); g.startAt(store.best(levelKey).coerceAtLeast(1)); ended = 0f; record = false }

    override fun performClick(): Boolean { super.performClick(); if (g.over) again() else if (!started) started = true else { g.press(50f, 75f); g.release(50f, 75f) }; invalidate(); return true }
}

/** A still from a game, for the library. */
@SuppressLint("ViewConstructor")
class GameCard(ctx: Context, private val entry: Library.Entry) : View(ctx) {
    private val pen = CanvasPen(ctx)
    private val clip = Path()
    private val g by lazy { var a = entry.make(); for (i in 0 until 130) { a.tick(0.02f); if (a.over) { a = entry.make(); repeat(i / 2) { a.tick(0.02f) }; break } }; a }
    override fun onDraw(c: Canvas) {
        val rad = Ui.dp(context, 18f); clip.reset(); clip.addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), rad, rad, Path.Direction.CW)
        c.save(); c.clipPath(clip); c.drawColor(g.bg); pen.c = c
        val s = maxOf(width / 100f, height / 150f); c.translate((width - 100 * s) / 2, (height - 150 * s) / 2); c.scale(s, s); g.draw(pen); c.restore()
    }
}
