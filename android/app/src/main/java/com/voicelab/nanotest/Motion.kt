package com.voicelab.nanotest

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object Ease {
    val out = PathInterpolator(0.16f, 1f, 0.3f, 1f)
    /** False when the person turned animations off in Android settings. */
    val on get() = ValueAnimator.areAnimatorsEnabled()
    /** Length of each bar of the mark, left to right: together they draw a V. */
}

/** A view that redraws every frame only while it is on screen and [live]. */
abstract class LiveView(ctx: Context) : View(ctx) {
    private var last = 0L
    protected var time = 0f // seconds
    open val live: Boolean get() = true

    protected abstract fun paint(c: Canvas, dt: Float)

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
        last = now
        time += dt
        paint(c, dt)
        if (live && isShown && hasWindowFocus()) postInvalidateOnAnimation() else last = 0
    }

    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) invalidate() }
    override fun onVisibilityAggregated(v: Boolean) { super.onVisibilityAggregated(v); if (v) invalidate() }
}

/** The mark: a box with a face whose mouth is sound bars. [grow] 0..1 draws it in; [talk] 0..1 makes the mouth speak. */
class Mark(ctx: Context) : LiveView(ctx) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    var grow = 1f
        set(v) { field = v; invalidate() }
    var talk = 0f
        set(v) { field = v; invalidate() }
    override val live get() = talk > 0f && Ease.on

    override fun paint(c: Canvas, dt: Float) {
        val s = min(width, height).toFloat()
        val ox = (width - s) / 2; val oy = (height - s) / 2
        val box = (grow * 1.6f).coerceIn(0f, 1f)
        ink.color = Ui.BLACK
        val half = s / 2 * (0.6f + 0.4f * box)
        ink.alpha = (255 * box).toInt()
        r.set(ox + s / 2 - half, oy + s / 2 - half, ox + s / 2 + half, oy + s / 2 + half)
        c.drawRoundRect(r, half * 0.46f, half * 0.46f, ink)
        ink.color = Ui.WHITE
        val u = s / 100f
        val eye = ((grow - 0.2f) / 0.35f).coerceIn(0f, 1f)
        for (x in floatArrayOf(35f, 65f)) c.drawCircle(ox + x * u, oy + 37 * u, 7 * u * eye, ink)
        val w = 7.5f * u
        for (i in 0 until 5) {
            val p = ((grow - 0.25f - i * 0.08f) / 0.42f).coerceIn(0f, 1f)
            val e = 1 - (1 - p) * (1 - p) * (1 - p)
            val move = 1 + talk * 0.3f * sin(time * 7f - i * 0.9f)
            val len = (MOUTH[i] * u * e * move).coerceIn(if (p > 0) w else 0f, 30 * u)
            val x = ox + (26 + 12 * i) * u; val top = oy + 55.8f * u
            r.set(x - w / 2, top, x + w / 2, top + len)
            if (len > 0) c.drawRoundRect(r, w / 2, w / 2, ink)
        }
    }

    private companion object { val MOUTH = floatArrayOf(9f, 18f, 24f, 18f, 9f) }
}

/** Shows real progress in one of several styles. The number eases toward the true percent and never passes it. */
class Loader(ctx: Context) : LiveView(ctx) {
    companion object { val STYLES = listOf("Bars", "Orbit", "Tape", "Ripple", "Dots") }

    var style = 0
        set(v) { field = v; invalidate() }
    var percent = 0
        set(v) { field = v; contentDescription = "$v percent"; invalidate() }
    private var shown = 0f
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Ui.display(ctx); fontFeatureSettings = "tnum" }
    private val r = RectF()
    private val faint = 0xFF3A3A3A.toInt()

    override fun paint(c: Canvas, dt: Float) {
        shown = if (!Ease.on || dt == 0f && shown == 0f) percent.toFloat() else shown + (percent - shown) * min(1f, dt * 4)
        val w = width.toFloat(); val h = height.toFloat(); val p = shown / 100f
        ink.style = Paint.Style.FILL
        val numberY: Float
        when (style) {
            0 -> { // bars fill left to right, the filled ones speak
                val n = 41; val gap = w / n
                for (i in 0 until n) {
                    val on = i < p * n
                    val shape = 0.25f + 0.75f * abs(sin(i * 0.61f) * cos(i * 0.23f))
                    val move = if (on && Ease.on) 0.75f + 0.25f * sin(time * 8 - i * 0.55f) else 0.45f
                    val bh = h * 0.42f * shape * move
                    ink.color = if (on) Ui.ACCENT else faint
                    r.set(i * gap + gap * 0.22f, h * 0.70f - bh / 2, (i + 1) * gap - gap * 0.22f, h * 0.70f + bh / 2)
                    c.drawRoundRect(r, gap, gap, ink)
                }
                numberY = h * 0.36f
            }
            1 -> { // a point travels round as the ring completes
                val R = min(w, h) * 0.42f
                ink.style = Paint.Style.STROKE; ink.strokeWidth = R * 0.13f; ink.color = faint
                c.drawCircle(w / 2, h / 2, R, ink)
                ink.color = Ui.ACCENT; r.set(w / 2 - R, h / 2 - R, w / 2 + R, h / 2 + R)
                c.drawArc(r, -90f, 360 * p, false, ink)
                ink.style = Paint.Style.FILL
                val a = time * 2.2f
                if (Ease.on) c.drawCircle(w / 2 + cos(a) * R * 0.74f, h / 2 + sin(a) * R * 0.74f, R * 0.06f, ink)
                numberY = h / 2 + text.textSize * 0.34f
            }
            2 -> { // two reels: one empties as the other fills
                val R = min(w * 0.17f, h * 0.30f)
                for (k in 0..1) {
                    val cx = w * (if (k == 0) 0.22f else 0.78f); val cy = h * 0.5f
                    ink.color = faint; c.drawCircle(cx, cy, R, ink)
                    ink.color = Ui.ACCENT; c.drawCircle(cx, cy, R * (0.30f + 0.66f * (if (k == 0) 1 - p else p)), ink)
                    ink.color = Ui.BLACK; c.drawCircle(cx, cy, R * 0.22f, ink)
                    ink.color = Ui.ACCENT; ink.strokeWidth = R * 0.07f
                    for (q in 0..2) { val a = time * -3f * (if (Ease.on) 1 else 0) + q * 2.094f; c.drawLine(cx, cy, cx + cos(a) * R * 0.2f, cy + sin(a) * R * 0.2f, ink) }
                }
                ink.strokeWidth = R * 0.07f; c.drawLine(w * 0.22f, h * 0.5f + R * 1.16f, w * 0.78f, h * 0.5f + R * 1.16f, ink)
                numberY = h * 0.5f + text.textSize * 0.34f
            }
            3 -> { // sound rings spread from the number
                ink.style = Paint.Style.STROKE; ink.strokeWidth = h * 0.016f; ink.color = Ui.ACCENT
                for (q in 0..3) {
                    val f = ((if (Ease.on) time * 0.45f else 0f) + q / 4f) % 1f
                    ink.alpha = (230 * (1 - f)).toInt(); c.drawCircle(w / 2, h / 2, h * (0.22f + 0.30f * f), ink)
                }
                ink.alpha = 255; ink.style = Paint.Style.FILL
                r.set(w * 0.1f, h * 0.955f, w * 0.9f, h * 0.985f); ink.color = faint; c.drawRoundRect(r, h, h, ink)
                r.right = w * (0.1f + 0.8f * p); ink.color = Ui.ACCENT; c.drawRoundRect(r, h, h, ink)
                numberY = h / 2 + text.textSize * 0.34f
            }
            else -> { // a hundred dots, one for each percent
                val cols = 20; val g = min(w / cols, h * 0.60f / 5)
                val x0 = (w - g * cols) / 2 + g / 2
                for (i in 0 until 100) {
                    val on = i < shown
                    val pop = if (on && Ease.on) 1 + 0.18f * sin(time * 5 - i * 0.2f) else 1f
                    ink.color = if (on) Ui.ACCENT else faint
                    c.drawCircle(x0 + (i % cols) * g, h * 0.46f + (i / cols) * g, g * 0.30f * pop, ink)
                }
                numberY = h * 0.32f
            }
        }
        text.color = Ui.WHITE
        text.textSize = min(h * (if (style == 1 || style == 3) 0.20f else 0.28f), w * 0.2f)
        c.drawText("${shown.toInt()}%", w / 2, numberY, text)
    }
}

/** The recording as bars: tap or drag to move through it. */
class WavePlayer(ctx: Context) : View(ctx) {
    private var bars = FloatArray(0)
    var position = 0f
        set(v) { field = v; invalidate() }
    var onSeek: (Float) -> Unit = {}
    var color = Ui.ACCENT
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private var reveal = 1f

    init { contentDescription = "Recording. Drag to move." }

    fun load(wav: ByteArray) {
        val n = 56; val samples = (wav.size - 44) / 2
        bars = FloatArray(n) { b ->
            var m = 0
            val a = samples.toLong() * b / n; val e = samples.toLong() * (b + 1) / n
            var i = a
            while (i < e) { val k = (44 + i * 2).toInt(); m = max(m, abs((wav[k].toInt() and 255) or (wav[k + 1].toInt() shl 8))); i += 24 }
            m / 32768f
        }
        val top = max(0.05f, bars.maxOrNull() ?: 1f)
        for (i in bars.indices) bars[i] = bars[i] / top
        reveal = 0f
        ValueAnimator.ofFloat(0f, 1f).apply { duration = 700; interpolator = Ease.out; addUpdateListener { reveal = it.animatedValue as Float; invalidate() } }.start()
    }

    override fun onDraw(c: Canvas) {
        if (bars.isEmpty()) return
        val g = width / bars.size.toFloat()
        for (i in bars.indices) {
            val p = ((reveal * 1.6f) - i / bars.size * 0.6f - i * 0.6f / bars.size).coerceIn(0f, 1f)
            val h = max(g * 0.5f, height * bars[i] * p)
            ink.color = if (i / bars.size.toFloat() <= position) color else (color and 0xFFFFFF) or 0x40000000
            r.set(i * g + g * 0.22f, (height - h) / 2, (i + 1) * g - g * 0.22f, (height + h) / 2)
            c.drawRoundRect(r, g, g, ink)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        position = (e.x / width).coerceIn(0f, 1f)
        if (e.action == MotionEvent.ACTION_UP) { performClick(); onSeek(position) }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
