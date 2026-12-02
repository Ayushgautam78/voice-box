package com.voicelab.nanotest

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.Switch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Colours taken from the chosen voice. All flat. */
object Tint {
    private val OWN = intArrayOf(0xFF5E60CE.toInt(), 0xFFEF476F.toInt(), 0xFF1FA08F.toInt(), 0xFFF9A03F.toInt(), 0xFF4D96FF.toInt(), 0xFF80B918.toInt())
    fun of(key: String) = OWN[Math.floorMod(key.hashCode(), OWN.size)]
    private fun mix(a: Int, b: Int, t: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())
    fun pale(c: Int, t: Float = 0.82f) = mix(c, Color.WHITE, t)
    /** Darkened just enough to be seen on white (3:1). */
    fun strong(c: Int): Int { var x = c; var i = 0; while (Color.luminance(x) > 0.3f && i++ < 20) x = mix(x, Color.BLACK, 0.06f); return x }
    fun dark(c: Int) = Color.luminance(c) < 0.45f
}

/** Frosted glass over [behind]: real blur from Android 12, a near-solid panel before that. */
@SuppressLint("ViewConstructor")
class Glass(ctx: Context, private val behind: View, private val radius: Float = 26f, private val veil: Int = 0x73FFFFFF) : FrameLayout(ctx), ViewTreeObserver.OnPreDrawListener {
    private val blur = Build.VERSION.SDK_INT >= 31
    private val node: Any? = if (blur) RenderNode("glass").apply { setRenderEffect(effect()) } else null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clip = Path()
    private val r = RectF()
    private val a = IntArray(2)
    private val b = IntArray(2)

    init {
        setWillNotDraw(false)
        isClickable = true
        elevation = Ui.dp(ctx, 10f)
        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, Ui.dp(ctx, radius)); o.alpha = 0.55f } }
        if (Build.VERSION.SDK_INT >= 28) { outlineAmbientShadowColor = 0x66000000; outlineSpotShadowColor = 0x66000000 }
    }

    private fun effect(): RenderEffect? = if (Build.VERSION.SDK_INT < 31) null else {
        val q = Ui.dp(context, 20f)
        RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.6f) }), RenderEffect.createBlurEffect(q, q, Shader.TileMode.CLAMP))
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (blur) viewTreeObserver.addOnPreDrawListener(this) }
    override fun onDetachedFromWindow() { viewTreeObserver.removeOnPreDrawListener(this); super.onDetachedFromWindow() }

    /** Re-records what is behind in the frame that is already being drawn, so nothing is redrawn for its own sake. */
    override fun onPreDraw(): Boolean {
        if (Build.VERSION.SDK_INT < 31 || width == 0 || !isShown) return true
        val n = node as RenderNode
        n.setPosition(0, 0, width, height)
        getLocationInWindow(a); behind.getLocationInWindow(b)
        if (!n.hasDisplayList()) invalidate()
        val c = n.beginRecording()
        try { c.drawColor(Color.WHITE); c.translate((b[0] - a[0]).toFloat(), (b[1] - a[1]).toFloat()); behind.draw(c) } finally { n.endRecording() }
        return true
    }

    override fun onDraw(c: Canvas) {
        val rad = Ui.dp(context, radius)
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        clip.reset(); clip.addRoundRect(r, rad, rad, Path.Direction.CW)
        c.save(); c.clipPath(clip)
        if (Build.VERSION.SDK_INT >= 31 && c.isHardwareAccelerated && (node as RenderNode).hasDisplayList()) { c.drawRenderNode(node); c.drawColor(veil) } else c.drawColor(0xF5FFFFFF.toInt())
        c.restore()
        val w = Ui.dp(context, 1.2f)
        edge.strokeWidth = w; edge.color = 0xCCFFFFFF.toInt()
        r.inset(w / 2, w / 2); c.drawRoundRect(r, rad - w / 2, rad - w / 2, edge)
    }
}

/** A voice's portrait inside a ring of sound bars. The pattern belongs to the voice; the ring can show progress or speech. */
class Ring(ctx: Context) : FrameLayout(ctx) {
    private val n = 64
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val avatar = Avatar(ctx)
    private var bars = FloatArray(n)
    private var color = Ui.BLACK
    private var time = 0f
    private var last = 0L
    private var shown = 0f
    private var loud = 0f
    /** 0..1 fills the ring; below 0 the whole ring is lit. */
    var progress = -1f
        set(v) { field = v; invalidate() }
    /** The bars move as if speaking. */
    var talk = false
        set(v) { if (field != v) { field = v; invalidate() } }
    var faint = 0x1C000000

    init { setWillNotDraw(false); addView(avatar) }

    fun show(v: Voice, barColor: Int = v.color, photo: Any? = v.photo, glyph: String = v.glyph, name: String = v.name): Ring {
        avatar.tint = v.color
        avatar.show(name, glyph, photo)
        color = barColor
        val s = Math.floorMod(v.id.hashCode(), 1000)
        bars = FloatArray(n) { i -> 0.28f + 0.72f * abs(sin(i * 0.49f + s % 9) * cos(i * 0.19f + s % 5)) }
        invalidate()
        return this
    }

    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val s = min(r - l, b - t); val i = (s * 0.135f).toInt(); val x = (r - l - s) / 2 + i; val y = (b - t - s) / 2 + i; val d = s - 2 * i
        avatar.measure(MeasureSpec.makeMeasureSpec(d, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(d, MeasureSpec.EXACTLY))
        avatar.layout(x, y, x + d, y + d)
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime(); val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f); last = now; time += dt
        val want = progress.coerceAtLeast(0f)
        shown = if (!Ease.on) want else shown + (want - shown) * min(1f, dt * 4)
        loud += ((if (talk) 1f else 0f) - loud) * min(1f, dt * 6)
        val R = min(width, height) / 2f; val cx = width / 2f; val cy = height / 2f
        ink.strokeWidth = R * 0.04f
        for (i in 0 until n) {
            val a = i / n.toFloat() * 2 * PI.toFloat() - PI.toFloat() / 2
            val move = if (loud > 0.02f && Ease.on) 1 - loud * (0.28f + 0.28f * sin(time * 9 + i * 0.8f) * cos(time * 5.3f + i * 0.31f)) else 1f
            val r0 = R * 0.79f; val r1 = r0 + R * 0.19f * bars[i] * move
            ink.color = if (progress < 0 || i / n.toFloat() < shown) color else faint
            c.drawLine(cx + cos(a) * r0, cy + sin(a) * r0, cx + cos(a) * r1, cy + sin(a) * r1, ink)
        }
        val live = Ease.on && (talk || loud > 0.03f || abs(want - shown) > 0.002f)
        if (live && isShown && hasWindowFocus()) postInvalidateOnAnimation() else last = 0
    }

    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) invalidate() }
}

/** A thick filled track. Keyboard and screen-reader control come from SeekBar. */
@SuppressLint("AppCompatCustomView")
class Track(ctx: Context, private val fill: Int) : SeekBar(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val clip = Path()

    init { background = null; splitTrack = false; thumb = GradientDrawable().apply { setSize(1, 1) }; thumbOffset = 0; setPadding(0, 0, 0, 0) }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(context, 48f).toInt())

    override fun onDraw(c: Canvas) {
        val th = Ui.dp(context, 34f); val y = (height - th) / 2; val rad = Ui.dp(context, 12f)
        r.set(0f, y, width.toFloat(), y + th)
        clip.reset(); clip.addRoundRect(r, rad, rad, Path.Direction.CW)
        c.save(); c.clipPath(clip)
        c.drawColor(0x12000000)
        val grip = Ui.dp(context, 18f)
        val x = grip + (width - grip) * progress / max.coerceAtLeast(1).toFloat()
        p.color = fill; r.set(0f, y, x, y + th); c.drawRoundRect(r, rad, rad, p)
        p.color = Color.WHITE; val g = Ui.dp(context, 2f); r.set(x - Ui.dp(context, 8f) - g, y + th * 0.25f, x - Ui.dp(context, 8f) + g, y + th * 0.75f); c.drawRoundRect(r, g, g, p)
        c.restore()
        if (isFocused) { p.style = Paint.Style.STROKE; p.strokeWidth = Ui.dp(context, 2f); p.color = Ui.BLACK; r.set(1f, y, width - 1f, y + th); c.drawRoundRect(r, rad, rad, p); p.style = Paint.Style.FILL }
    }
}

@SuppressLint("AppCompatCustomView", "UseSwitchCompatOrMaterialCode")
class Toggle(ctx: Context, private val track: Int = Ui.BLACK) : Switch(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var at = -1f

    init { background = null; minimumHeight = Ui.dp(ctx, 48f).toInt() }

    override fun onMeasure(w: Int, h: Int) { super.onMeasure(w, h); setMeasuredDimension(Ui.dp(context, 48f).toInt(), Ui.dp(context, 48f).toInt()) }

    override fun onDraw(c: Canvas) {
        val want = if (isChecked) 1f else 0f
        at = if (at < 0 || !Ease.on) want else at + (want - at) * 0.3f
        val h = Ui.dp(context, 28f); val y = (height - h) / 2; val r = h / 2
        p.color = if (isChecked) track else 0xFFB9B9B9.toInt()
        c.drawRoundRect(0f, y, width.toFloat(), y + h, r, r, p)
        p.color = Color.WHITE
        c.drawCircle(r + (width - h) * at, height / 2f, r - Ui.dp(context, 3.5f), p)
        if (isFocused) { p.style = Paint.Style.STROKE; p.strokeWidth = Ui.dp(context, 2f); p.color = Ui.ACCENT; c.drawRoundRect(1f, y - 2, width - 1f, y + h + 2, r, r, p); p.style = Paint.Style.FILL }
        if (abs(want - at) > 0.01f) postInvalidateOnAnimation()
    }
}
