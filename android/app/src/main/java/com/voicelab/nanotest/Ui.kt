package com.voicelab.nanotest

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

/** Voice Box look: white surfaces, black as the one accent, grey for secondary text. */
object Ui {
    const val WHITE = Color.WHITE
    const val BLACK = 0xFF0A0A0A.toInt()
    const val GREY = 0xFF5F5F5F.toInt()
    const val LINE = 0xFFE2E2E2.toInt()
    const val SOFT = 0xFFF4F4F4.toInt()

    fun dp(ctx: Context, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    private val faces = HashMap<Int, Typeface>()
    private fun face(ctx: Context, weight: Int): Typeface = faces.getOrPut(weight) {
        try { Typeface.Builder(ctx.assets, "fonts/bricolage.ttf").setFontVariationSettings("'wght' $weight, 'opsz' 24").build() } catch (e: Exception) { null } ?: Typeface.DEFAULT_BOLD
    }
    fun display(ctx: Context) = face(ctx, 800)
    fun medium(ctx: Context) = face(ctx, 600)

    private fun shape(ctx: Context, fill: Int, stroke: Int, radius: Float) = GradientDrawable().apply {
        cornerRadius = dp(ctx, radius); setColor(fill); setStroke(dp(ctx, 1.2f).toInt(), stroke)
    }

    fun box(ctx: Context, fill: Int, stroke: Int = fill, radius: Float = 22f) = RippleDrawable(ColorStateList.valueOf(0x22888888), shape(ctx, fill, stroke, radius), null)

    /** Sinks slightly under the finger and returns on release. */
    @SuppressLint("ClickableViewAccessibility")
    fun press(v: View): View {
        v.setOnTouchListener { t, e ->
            if (Ease.on) when (e.action) {
                MotionEvent.ACTION_DOWN -> t.animate().scaleX(0.965f).scaleY(0.965f).setDuration(110).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> t.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(Ease.out).start()
            }
            false
        }
        return v
    }

    private fun button(ctx: Context, s: String, size: Float, fill: Int, stroke: Int, text: Int, h: Float) = Button(ctx).apply {
        this.text = s; isAllCaps = false; textSize = size; setTextColor(text); typeface = medium(ctx)
        background = box(ctx, fill, stroke, 27f); stateListAnimator = null
        minHeight = dp(ctx, h).toInt(); minimumHeight = minHeight; minWidth = 0; minimumWidth = 0
        setPadding(dp(ctx, 16f).toInt(), 0, dp(ctx, 16f).toInt(), 0)
        press(this)
    }

    fun primary(ctx: Context, s: String) = button(ctx, s, 17f, BLACK, BLACK, WHITE, 56f)
    fun secondary(ctx: Context, s: String) = button(ctx, s, 15f, WHITE, BLACK, BLACK, 50f)
    fun chip(ctx: Context, s: String, on: Boolean) = button(ctx, s, 14f, if (on) BLACK else WHITE, if (on) BLACK else LINE, if (on) WHITE else BLACK, 48f)

    fun text(ctx: Context, s: String, size: Float = 14f, color: Int = GREY, bold: Boolean = false) = TextView(ctx).apply {
        text = s; textSize = size; setTextColor(color); setLineSpacing(0f, 1.15f)
        if (bold) typeface = medium(ctx)
    }

    fun title(ctx: Context, s: String, size: Float) = TextView(ctx).apply { text = s; textSize = size; setTextColor(BLACK); typeface = display(ctx); letterSpacing = -0.02f }

    fun field(ctx: Context, hint: String, value: String, lines: Int = 1) = EditText(ctx).apply {
        this.hint = hint; setText(value); textSize = 16f; setTextColor(BLACK); setHintTextColor(0xFF707070.toInt())
        highlightColor = 0x33000000
        background = shape(ctx, WHITE, LINE, 18f); gravity = if (lines > 1) Gravity.TOP else Gravity.CENTER_VERTICAL
        val p = dp(ctx, 16f).toInt()
        setPadding(p, p - dp(ctx, 2f).toInt(), p, p - dp(ctx, 2f).toInt())
        if (lines > 1) minLines = lines else setSingleLine()
        setOnFocusChangeListener { v, f -> v.background = shape(ctx, WHITE, if (f) BLACK else LINE, 18f); v.setPadding(p, p - dp(ctx, 2f).toInt(), p, p - dp(ctx, 2f).toInt()) }
    }

    fun card(ctx: Context, fill: Int = WHITE, stroke: Int = LINE) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL; background = box(ctx, fill, stroke)
        val p = dp(ctx, 16f).toInt(); setPadding(p, p, p, p)
    }
}

/** Expression tags in the model's vocabulary that the app offers. */
object Expressions {
    val SOUNDS = listOf("[laugh]", "[chuckle]", "[sigh]", "[gasp]", "[cough]", "[clear throat]", "[sniff]", "[groan]", "[shush]")
    /** Other mood tags exist in the vocabulary, but measured no different from plain speech (tags_test.py). */
    val MOODS = listOf("[surprised]", "[sarcastic]", "[dramatic]")
    /** What a voice can always do: a mood for every sentence, or a sound to open with. */
    val DEFAULTS = MOODS + listOf("[chuckle]", "[laugh]", "[sigh]", "[gasp]")
    val ALL = SOUNDS + MOODS
    fun label(t: String) = t.trim('[', ']').replaceFirstChar { it.uppercase() }
}

/** Round avatar: the voice's photo, else its symbol, else its initial. */
class Avatar(ctx: Context) : View(ctx) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Ui.display(ctx) }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Ui.BLACK; strokeWidth = Ui.dp(ctx, 2f) }
    private var label = ""
    private var tint = 0
    private var bmp: android.graphics.Bitmap? = null
    var selectedRing = false

    fun show(name: String, glyph: String, photo: File?): Avatar {
        label = glyph.ifEmpty { name.trim().take(1).uppercase() }
        tint = Math.floorMod(name.hashCode(), 3)
        bmp = photo?.let { BitmapFactory.decodeFile(it.path) }
        invalidate()
        return this
    }

    override fun onDraw(c: Canvas) {
        val r = minOf(width, height) / 2f
        val inner = if (selectedRing) r - Ui.dp(context, 4f) else r
        val b = bmp
        val cx = width / 2f; val cy = height / 2f
        if (b != null) {
            val s = 2 * inner / minOf(b.width, b.height)
            fill.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate(cx - b.width * s / 2, cy - b.height * s / 2) }) }
        } else { fill.shader = null; fill.color = intArrayOf(Ui.BLACK, 0xFFE6E6E6.toInt(), 0xFF6A6A6A.toInt())[tint] }
        c.drawCircle(cx, cy, inner, fill)
        if (b == null) {
            ink.color = if (tint == 1) Ui.BLACK else Ui.WHITE; ink.textSize = inner * 0.95f
            c.drawText(label, cx, cy - (ink.ascent() + ink.descent()) / 2, ink)
        }
        if (selectedRing) c.drawCircle(cx, cy, r - ring.strokeWidth / 2, ring)
    }
}

/** One icon set, drawn on a 24-unit grid with one stroke. */
class Icon(ctx: Context, var kind: String, private val ink: Int = Ui.BLACK) : View(ctx) {
    var on = true
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun set(k: String) { kind = k; invalidate() }

    override fun onDraw(c: Canvas) {
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        p.color = if (on) ink else 0xFF7A7A7A.toInt()
        val s = minOf(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom).toFloat()
        val u = s / 24f
        c.save(); c.translate((width - s) / 2, (height - s) / 2)
        p.strokeWidth = 2f * u
        fun l(a: Float, b: Float, d: Float, e: Float) = c.drawLine(a * u, b * u, d * u, e * u, p)
        fun poly(fill: Boolean, vararg q: Float) {
            path.reset(); path.moveTo(q[0] * u, q[1] * u)
            for (i in 2 until q.size step 2) path.lineTo(q[i] * u, q[i + 1] * u)
            if (fill) { path.close(); p.style = Paint.Style.FILL_AND_STROKE }
            c.drawPath(path, p); p.style = Paint.Style.STROKE
        }
        when (kind) {
            "studio" -> { l(4f, 10f, 4f, 14f); l(8f, 7f, 8f, 17f); l(12f, 4f, 12f, 20f); l(16f, 8f, 16f, 16f); l(20f, 10f, 20f, 14f) }
            "voices" -> { c.drawCircle(12 * u, 8 * u, 4 * u, p); c.drawArc(RectF(4 * u, 14 * u, 20 * u, 28 * u), 200f, 140f, false, p) }
            "library" -> { l(4f, 7f, 20f, 7f); l(4f, 12f, 20f, 12f); l(4f, 17f, 13f, 17f) }
            "api" -> { poly(false, 8f, 6f, 3f, 12f, 8f, 18f); poly(false, 16f, 6f, 21f, 12f, 16f, 18f); l(13.5f, 5f, 10.5f, 19f) }
            "settings" -> for ((i, k) in listOf(8f, 15f, 11f).withIndex()) { val y = 6f + 6 * i; l(4f, y, k - 2.5f, y); l(k + 2.5f, y, 20f, y); c.drawCircle(k * u, y * u, 2.2f * u, p) }
            "play" -> poly(true, 8f, 5.5f, 18f, 12f, 8f, 18.5f)
            "pause" -> { p.strokeWidth = 3.4f * u; l(8.5f, 6.5f, 8.5f, 17.5f); l(15.5f, 6.5f, 15.5f, 17.5f) }
            "download" -> { l(12f, 4f, 12f, 15f); poly(false, 7f, 10.5f, 12f, 15.5f, 17f, 10.5f); l(5f, 20f, 19f, 20f) }
            "share" -> { l(12f, 15f, 12f, 4f); poly(false, 8f, 7.5f, 12f, 3.5f, 16f, 7.5f); poly(false, 6f, 11f, 5f, 11f, 5f, 20f, 19f, 20f, 19f, 11f, 18f, 11f) }
            "star" -> { val q = FloatArray(20) { i -> val a = -Math.PI / 2 + (i / 2) * Math.PI / 5; val r = if ((i / 2) % 2 == 0) 9.0 else 4.0; (12.3 + r * (if (i % 2 == 0) Math.cos(a) else Math.sin(a))).toFloat() }; poly(on, *q, q[0], q[1]) }
            "trash" -> { l(5f, 7f, 19f, 7f); poly(false, 7f, 7f, 8f, 20f, 16f, 20f, 17f, 7f); l(10f, 4f, 14f, 4f) }
            "edit" -> { poly(false, 5f, 19f, 6f, 15f, 16f, 5f, 19f, 8f, 9f, 18f, 5f, 19f) }
            "back" -> poly(false, 15f, 5f, 8f, 12f, 15f, 19f)
            "mic" -> { c.drawRoundRect(RectF(9 * u, 3 * u, 15 * u, 14 * u), 3 * u, 3 * u, p); c.drawArc(RectF(5 * u, 6 * u, 19 * u, 18 * u), 0f, 180f, false, p); l(12f, 18f, 12f, 21f) }
            "check" -> poly(false, 5f, 12.5f, 10f, 17.5f, 19f, 7f)
            "close" -> { l(6f, 6f, 18f, 18f); l(18f, 6f, 6f, 18f) }
        }
        c.restore()
    }
}
