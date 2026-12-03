package com.voicelab.nanotest

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var keys: Keys
    private lateinit var root: FrameLayout
    private lateinit var page: FrameLayout
    private lateinit var tabs: FrameLayout
    private lateinit var marker: View
    private val tabViews = ArrayList<Icon>()
    private var sysTop = 0 // system bars
    private var sysBottom = 0
    private var atPlayer = false
    private var sheet: View? = null
    private val tabNames = listOf("Studio", "Voices", "Library", "API", "Settings")
    private var tab = 0
    private var sub = false // a page without the tab bar is open
    private var draft = ""
    private var expression: String? = null // null = the voice's own default
    private var job: Job? = null
    private var take: Store.Take? = null
    private var takeNote = ""
    private var player: MediaPlayer? = null
    private var playing: String? = null
    private var onTick: (() -> Unit)? = null
    private var loader: Loader? = null
    private var stageText: TextView? = null
    private val ui = Handler(Looper.getMainLooper())
    private val prefs get() = getSharedPreferences("ui", MODE_PRIVATE)

    private fun dp(v: Float) = Ui.dp(this, v).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun buzz(v: View) { if (store.haptics) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        keys = Keys(this)
        draft = savedInstanceState?.getString("draft") ?: ""
        take = store.history().firstOrNull()
        root = FrameLayout(this)
        page = FrameLayout(this).apply { setBackgroundColor(Ui.WHITE) }
        root.addView(page, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        tabs = tabBar()
        root.addView(tabs, FrameLayout.LayoutParams(MATCH_PARENT, dp(66f), Gravity.BOTTOM).apply { setMargins(dp(18f), 0, dp(18f), dp(14f)) })
        // drawn edge to edge, so a page's colour reaches under the status bar; pages keep their content clear of the bars
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.statusBarColor = 0; window.navigationBarColor = 0
            root.setOnApplyWindowInsetsListener { _, ins ->
                val b = ins.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
                val ime = ins.getInsets(android.view.WindowInsets.Type.ime()).bottom
                page.setPadding(b.left, 0, b.right, ime)
                (tabs.layoutParams as FrameLayout.LayoutParams).bottomMargin = b.bottom + dp(10f)
                tabs.requestLayout()
                tabs.visibility = if (ime > 0 || sub || games != null) View.GONE else View.VISIBLE
                if (b.top != sysTop || b.bottom != sysBottom) { sysTop = b.top; sysBottom = b.bottom; if (!sub && page.childCount > 0) ui.post { go(tab, false) } }
                ins
            }
        }
        setContentView(root)
        if (Packs.has(this, "core") || prefs.getBoolean("skipped", false)) go(0, false) else setup()
        if (savedInstanceState == null) intro()
        debugHooks(intent)
        tick()
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("draft", draft) }

    /** Drives everything that shows live state. */
    private fun tick() {
        onTick?.invoke()
        ui.postDelayed({ tick() }, 120)
    }

    // ---------------------------------------------------------------- intro

    private fun intro() {
        val mark = Mark(this).apply { grow = 0f }
        val name = Ui.title(this, "Voice Box", 42f)
        val by = Ui.text(this, "Made by Ayush", 16f, Ui.GREY, true)
        val mask = FrameLayout(this).apply { clipChildren = true; addView(name) }
        val mask2 = FrameLayout(this).apply { clipChildren = true; addView(by) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(mark, LinearLayout.LayoutParams(dp(128f), dp(128f)).apply { bottomMargin = dp(26f) })
            addView(mask, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)); addView(mask2, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(6f) })
        }
        val over = FrameLayout(this).apply { setBackgroundColor(Ui.WHITE); elevation = dp(24f).toFloat(); isClickable = true; contentDescription = "Voice Box, made by Ayush"; addView(box, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        root.addView(over)
        fun leave() { if (over.parent != null) over.animate().alpha(0f).setDuration(320).withEndAction { root.removeView(over) }.start() }
        over.setOnClickListener { leave() }
        if (!Ease.on) { mark.grow = 1f; ui.postDelayed({ leave() }, 1400); return }
        name.translationY = dp(64f).toFloat(); by.translationY = dp(30f).toFloat()
        ValueAnimator.ofFloat(0f, 1f).apply { duration = 1150; interpolator = Ease.out; addUpdateListener { mark.grow = it.animatedValue as Float } }.start()
        ValueAnimator.ofFloat(0f, 1f, 1f, 0.15f).apply { startDelay = 800; duration = 2000; addUpdateListener { mark.talk = it.animatedValue as Float } }.start()
        name.animate().translationY(0f).setStartDelay(520).setDuration(800).setInterpolator(Ease.out).start()
        by.animate().translationY(0f).setStartDelay(1050).setDuration(800).setInterpolator(Ease.out).start()
        ui.postDelayed({ leave() }, 2900)
    }

    // ---------------------------------------------------------------- navigation

    private fun tabBar() = Glass(this, page, 26f).apply {
        marker = View(context).apply { background = Ui.box(context, 0xB8FFFFFF.toInt(), 0xB8FFFFFF.toInt(), 18f) }
        addView(marker, FrameLayout.LayoutParams(dp(56f), dp(50f), Gravity.CENTER_VERTICAL))
        val row = LinearLayout(context)
        listOf("studio", "voices", "library", "api", "settings").forEachIndexed { i, k ->
            val ic = Icon(context, k).apply { val q = dp(21f); setPadding(0, q, 0, q) }
            tabViews.add(ic)
            row.addView(ic.apply { contentDescription = tabNames[i]; isFocusable = true; background = Ui.box(context, 0, 0, 18f); setOnClickListener { buzz(it); atPlayer = false; go(i) } }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        addView(row, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) moveMarker(false) }
    }

    private fun moveMarker(animate: Boolean) {
        val w = tabs.width / tabNames.size.toFloat()
        val x = w * tab + w / 2 - dp(28f)
        if (animate && Ease.on) {
            marker.animate().translationX(x).setDuration(380).setInterpolator(Ease.out).start()
            ValueAnimator.ofFloat(1f, 1.25f, 1f).apply { duration = 380; addUpdateListener { marker.scaleX = it.animatedValue as Float } }.start()
        } else marker.translationX = x
    }

    /** Colour of the page and of the status bar icons on it. */
    private fun paper(c: Int) {
        page.setBackgroundColor(c)
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.setSystemBarsAppearance(if (Tint.dark(c)) 0 else android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS, android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)
    }

    private fun go(i: Int, animate: Boolean = true) {
        val from = tab
        closeSheet()
        tab = i; sub = false; onTick = null; loader = null; stageText = null
        Ui.ACCENT = Tint.strong(store.active().color)
        paper(if (i >= 2) Ui.PAPER else Ui.WHITE)
        tabViews.forEachIndexed { k, ic -> ic.on = k == i }
        tabs.visibility = View.VISIBLE
        moveMarker(animate && from != i)
        val v = when (i) { 0 -> studio(); 1 -> voicesPage(); 2 -> libraryPage(); 3 -> apiPage(); else -> settingsPage() }
        show(v, if (!animate || from == i) 0 else if (i > from) 1 else -1)
    }

    /** Pages slide in from the side they live on; staying on the same page just swaps. */
    private fun show(v: View, dir: Int) {
        val old = page.getChildAt(page.childCount - 1)
        if (dir == 0 || old == null || !Ease.on) { page.removeAllViews(); page.addView(v); return }
        while (page.childCount > 1) page.removeViewAt(0)
        page.addView(v)
        v.translationX = dp(48f).toFloat() * dir; v.alpha = 0f
        v.animate().translationX(0f).alpha(1f).setDuration(300).setInterpolator(Ease.out).start()
        old.animate().translationX(-dp(30f).toFloat() * dir).alpha(0f).setDuration(180).withEndAction { page.removeView(old) }.start()
    }

    private fun open(v: View) { closeSheet(); paper(Ui.WHITE); sub = true; onTick = null; tabs.visibility = View.GONE; show(v, 1) }

    @Deprecated("Simple back handling")
    override fun onBackPressed() {
        if (games != null) return gamesBack()
        if (sheet != null) return closeSheet()
        stopRecording(false)
        if (tab == 0 && !sub && atPlayer) { atPlayer = false; stopPlayer(); return go(0, false) }
        if (sub) { if (Packs.has(this, "core") || prefs.getBoolean("skipped", false)) go(tab) else setup() }
        else if (tab != 0) go(0) else @Suppress("DEPRECATION") super.onBackPressed()
    }

    private class Page(val view: ScrollView, val col: LinearLayout)

    private fun page(title: String, note: String = "", back: Boolean = false): Page {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(16f), dp(20f), sysBottom + dp(if (back) 32f else 104f)) }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        if (back) head.addView(icon("back", "Back") { @Suppress("DEPRECATION") onBackPressed() }, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { leftMargin = -dp(14f) })
        head.addView(Ui.title(this, title, 32f))
        col.addView(head)
        if (note.isNotEmpty()) col.addView(Ui.text(this, note, 15f), lp(4f))
        return Page(ScrollView(this).apply { isFillViewport = true; setPadding(0, sysTop, 0, 0); isVerticalScrollBarEnabled = false; addView(col) }, col)
    }

    private fun lp(top: Float = 0f, w: Int = MATCH_PARENT, h: Int = WRAP_CONTENT) = LinearLayout.LayoutParams(w, h).apply { topMargin = dp(top) }
    private fun head(s: String) = Ui.text(this, s, 17f, Ui.BLACK, true)

    private fun icon(kind: String, say: String, size: Float = 48f, pad: Float = 12f, ink: Int = Ui.BLACK, tap: (Icon) -> Unit) = Icon(this, kind, ink).apply {
        contentDescription = say; val p = dp(pad); setPadding(p, p, p, p); minimumWidth = dp(size); minimumHeight = dp(size)
        background = Ui.box(context, 0, 0, 30f); isFocusable = true
        setOnClickListener { buzz(it); tap(this) }
    }

    /** Text tabs with an underline in the voice's colour. */
    private fun tabsRow(items: List<Pair<String, String>>, selected: String?, pick: (String) -> Unit): HorizontalScrollView = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false; clipToPadding = false
        val row = LinearLayout(context)
        var chosen: View? = null
        for ((id, label) in items) row.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; isFocusable = true; contentDescription = label; isSelected = id == selected
            addView(Ui.text(context, label, 16f, if (id == selected) Ui.BLACK else 0xFF6F6F6F.toInt(), true).apply { gravity = Gravity.CENTER; minHeight = dp(44f) })
            addView(View(context).apply { background = Ui.box(context, if (id == selected) Ui.ACCENT else 0, if (id == selected) Ui.ACCENT else 0, 2f) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(3f)))
            setOnClickListener { buzz(it); pick(id) }
            if (id == selected) chosen = this
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(22f) })
        addView(row)
        post { chosen?.let { scrollTo((it.left - dp(40f)).coerceAtLeast(0), 0) } }
    }

    /** Two or three choices side by side. */
    private fun segment(items: List<Pair<String, String>>, selected: String, pick: (String) -> Unit) = LinearLayout(this).apply {
        background = Ui.box(context, 0x12000000, 0, 15f); val q = dp(4f); setPadding(q, q, q, q)
        for ((id, label) in items) addView(Ui.text(context, label, 15f, if (id == selected) Ui.BLACK else Ui.GREY, true).apply {
            gravity = Gravity.CENTER; minHeight = dp(46f); isFocusable = true; isSelected = id == selected
            background = if (id == selected) Ui.box(context, Ui.WHITE, Ui.WHITE, 12f) else Ui.box(context, 0, 0, 12f)
            if (id == selected) elevation = dp(1.5f).toFloat()
            setOnClickListener { buzz(it); if (id != selected) pick(id) }
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    }

    private class Tile(val id: String, val label: String, val icon: String, val color: Int)
    private val tileColors = intArrayOf(0xFF1FA08F.toInt(), 0xFFF3722C.toInt(), 0xFF4D96FF.toInt(), 0xFFD6409F.toInt(), 0xFF5E60CE.toInt(), 0xFFE99A00.toInt(), 0xFFEF476F.toInt(), 0xFF43AA8B.toInt())
    private val groupIcons = mapOf("Emotions" to "face", "Delivery" to "bolt", "Reactions" to "gasp", "Sound effects" to "wave", "Pauses" to "flat")
    private fun groupTiles(group: String) = Expressions.groups[group].orEmpty().mapIndexed { i, t -> Tile(t.name, Expressions.label(t.name), groupIcons[group] ?: "wave", tileColors[i % tileColors.size]) }
    private val none = Tile("", "None", "flat", 0xFF8A8A8A.toInt())

    /** A voice's or a text's expression: tabs of tiles, with None first. */
    private fun expressionPicker(selected: () -> String, pick: (String) -> Unit): View {
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun draw() {
            holder.removeAllViews()
            holder.addView(tabsRow(listOf("Emotions", "Delivery").map { it to it }, styleGroup) { styleGroup = it; draw() })
            holder.addView(tiles(listOf(none) + groupTiles(styleGroup), selected().trim('[', ']')) { pick(it); draw() }, lp(10f))
        }
        draw()
        return holder
    }
    private var styleGroup = "Emotions"
    private var tagGroup = "Emotions"
    private var wholeText = false

    private fun tiles(items: List<Tile>, selected: String?, pick: (String) -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        for ((k, three) in items.chunked(3).withIndex()) addView(LinearLayout(context).apply {
            for (j in 0..2) {
                val t = three.getOrNull(j)
                addView(if (t == null) View(context) else LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(13f), dp(13f), dp(6f), dp(12f)); isFocusable = true; contentDescription = t.label; isSelected = t.id == selected
                    background = Ui.box(context, if (t.id == selected) Ui.WHITE else 0x99FFFFFF.toInt(), if (t.id == selected) Ui.BLACK else 0x14000000, 20f)
                    addView(Icon(context, t.icon, t.color), LinearLayout.LayoutParams(dp(25f), dp(25f)))
                    addView(Ui.text(context, t.label, 14.5f, Ui.BLACK, true).apply { maxLines = 2 }, lp(12f))
                    Ui.press(this); setOnClickListener { buzz(it); pick(t.id) }
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (j > 0) leftMargin = dp(9f) })
            }
        }, lp(if (k > 0) 9f else 0f))
    }

    /** A glass sheet over the current page. */
    private fun sheet(title: String, fill: (LinearLayout) -> Unit) {
        closeSheet()
        val over = FrameLayout(this).apply { setBackgroundColor(0x1F000000); isClickable = true; setOnClickListener { closeSheet() } }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(18f), dp(20f), dp(24f)) }
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.title(context, title, 26f), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(icon("close", "Close") { closeSheet() }, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { rightMargin = -dp(12f) })
        })
        fill(col)
        val scroll = object : ScrollView(this) { override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, View.MeasureSpec.makeMeasureSpec((root.height * 0.72f).toInt(), View.MeasureSpec.AT_MOST)) }
        scroll.isVerticalScrollBarEnabled = false; scroll.addView(col)
        val glass = Glass(this, page, 34f, 0xB0FFFFFF.toInt()).apply { addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
        over.addView(glass, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply { setMargins(dp(10f), 0, dp(10f), sysBottom + dp(10f)) })
        root.addView(over, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        sheet = over; tabs.visibility = View.GONE
        if (Ease.on) { glass.translationY = dp(420f).toFloat(); glass.animate().translationY(0f).setDuration(420).setInterpolator(Ease.out).start() }
    }

    private fun closeSheet() {
        val s = sheet ?: return
        sheet = null
        if (!sub) tabs.visibility = View.VISIBLE
        if (Ease.on) (s as ViewGroup).getChildAt(0).animate().translationY(dp(520f).toFloat()).setDuration(220).withEndAction { root.removeView(s) }.start() else root.removeView(s)
    }

    /** White cards of rows, for settings. */
    private fun group(col: LinearLayout, vararg rows: View) = col.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = Ui.box(context, Ui.WHITE, Ui.WHITE, 22f)
        rows.forEachIndexed { i, v -> if (i > 0) addView(View(context).apply { setBackgroundColor(0xFFEFEEEC.toInt()) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(1f)).apply { leftMargin = dp(62f) }); addView(v) }
    }, lp(16f))

    private fun item(kind: String, color: Long, title: String, end: View?, tap: ((View) -> Unit)? = null) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16f), dp(8f), dp(14f), dp(8f)); minimumHeight = dp(62f)
        addView(Icon(context, kind, Ui.WHITE).apply { val q = dp(7f); setPadding(q, q, q, q); background = Ui.box(context, color.toInt(), color.toInt(), 11f) }, LinearLayout.LayoutParams(dp(35f), dp(35f)).apply { rightMargin = dp(13f) })
        addView(Ui.text(context, title, 16f, Ui.BLACK, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        end?.let { addView(it) }
        if (tap != null) { background = Ui.box(context, 0, 0, 22f); setOnClickListener { buzz(it); tap(it) } }
    }

    private fun switchItem(kind: String, color: Long, title: String, on: Boolean, set: (Boolean) -> Unit): View {
        val s = Toggle(this).apply { isChecked = on; contentDescription = title; setOnCheckedChangeListener { b, v -> buzz(b); set(v) } }
        return item(kind, color, title, s) { s.toggle() }
    }

    private fun row(vararg v: View) = LinearLayout(this).apply { v.forEachIndexed { i, x -> addView(x, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (i > 0) leftMargin = dp(10f) }) } }

    /** A list arriving as a list: each row a beat after the one before, capped so long lists do not wait. */
    private fun stagger(v: View, i: Int) {
        if (!Ease.on || i > 9) return
        v.translationY = dp(18f).toFloat(); v.alpha = 0.2f
        v.animate().translationY(0f).alpha(1f).setStartDelay(28L * i).setDuration(340).setInterpolator(Ease.out).start()
    }

    /** Every [tag] lights up in the colour of its tile; a tag that means nothing here is grey and struck through. */
    private fun glow(e: EditText) {
        val s = e.text
        val old = s.getSpans(0, s.length, TagGlow::class.java)
        val now = Expressions.TAG.findAll(s).map { m ->
            val t = Expressions.find(m.groupValues[1])?.first()
            val at = t?.let { Expressions.groups[it.group]?.indexOfFirst { x -> x.name == it.name } } ?: -1
            Triple(m.range.first, m.range.last + 1, when { t == null -> Ui.GREY; at < 0 -> none.color; else -> tileColors[at % tileColors.size] } to (t != null))
        }.toList()
        for (o in old) if (now.none { it.first == s.getSpanStart(o) && it.second == s.getSpanEnd(o) && it.third.first == o.color }) s.removeSpan(o)
        for ((a, b, c) in now) {
            if (s.getSpans(a, b, TagGlow::class.java).any { s.getSpanStart(it) == a && s.getSpanEnd(it) == b }) continue
            val g = TagGlow(c.first, c.second, dp(9f).toFloat())
            s.setSpan(g, a, b, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (c.second && Ease.on && old.isNotEmpty() || c.second && Ease.on && e.isFocused) android.animation.ValueAnimator.ofFloat(0.2f, 2.4f, 1f).apply {
                duration = 520; interpolator = Ease.out
                addUpdateListener { g.strength = it.animatedValue as Float; e.invalidate() }
                start()
            }
        }
    }

    private fun watch(e: EditText, f: (String) -> Unit) = e.addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(s: Editable?) = f(s.toString())
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    })

    private fun slider(name: String, lo: Int, hi: Int, step: Int, value: Int, show: (Int) -> String, done: () -> Unit = {}, set: (Int) -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val t = Ui.text(context, show(value), 14f, Ui.BLACK, true)
        addView(LinearLayout(context).apply { addView(Ui.text(context, name, 15f, Ui.BLACK), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)); addView(t) })
        addView(Track(context, Ui.ACCENT).apply {
            max = (hi - lo) / step; progress = (value - lo) / step; contentDescription = name
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, u: Boolean) { val x = lo + v * step; t.text = show(x); if (u) { set(x); if (v % 4 == 0) buzz(s) } }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) = done()
            })
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(2f) })
    }

    private fun ask(title: String, msg: String, yes: String, run: () -> Unit) =
        AlertDialog.Builder(this).setTitle(title).setMessage(msg).setPositiveButton(yes) { _, _ -> run() }.setNegativeButton("Cancel", null).show()

    private fun fail(t: String, e: Throwable) = ui.post {
        if (e is InterruptedException) return@post toast("Cancelled")
        val msg = if (e is OutOfMemoryError) "The phone ran out of memory. Close other apps and try again." else e.message ?: e.toString()
        if (!isFinishing) AlertDialog.Builder(this).setTitle(t).setMessage(msg).setPositiveButton("OK", null).show()
    }

    // ---------------------------------------------------------------- packages

    private fun mb(n: Long) = if (n >= 1_000_000_000) "%.1f GB".format(n / 1e9) else "${n / 1_000_000} MB"

    private fun setup() {
        val p = page("Set up your voices")
        packList(p.col)
        p.col.addView(Ui.text(this, "Skip", 16f, Ui.BLACK, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(18f), 0, dp(18f)); setOnClickListener { prefs.edit().putBoolean("skipped", true).apply(); go(0) }
        }, lp(8f))
        tab = 0; sub = false
        tabs.visibility = View.GONE
        show(p.view, 0)
    }

    private val want = hashSetOf("core", "check", "clone")

    private fun packList(col: LinearLayout) {
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(holder, lp(18f))
        var seen = -1
        fun draw() {
            seen = Packs.version
            holder.removeAllViews()
            val running = PackService.running
            for ((i, k) in Packs.all(this).withIndex()) {
                val have = Packs.installed(this, k)
                holder.addView(LinearLayout(this).apply {
                    gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12f), 0, dp(12f))
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(Ui.text(context, k.name + "  ·  " + mb(k.size), 17f, Ui.BLACK, true)); addView(Ui.text(context, k.about, 14f))
                    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { rightMargin = dp(10f) })
                    if (have) {
                        addView(Icon(context, "check").apply { contentDescription = "Installed" }, LinearLayout.LayoutParams(dp(24f), dp(24f)))
                        if (!running) addView(icon("trash", "Remove ${k.name}") { ask("Remove ${k.name}?", "Frees ${mb(k.size)}. You can download it again later.", "Remove") { thread { Engine.free(); Packs.remove(this@MainActivity, k) } } }, LinearLayout.LayoutParams(dp(48f), dp(48f)))
                    } else if (!running) addView(CheckBox(context).apply {
                        isChecked = k.id in want; contentDescription = k.name; minimumHeight = dp(48f); buttonTintList = ColorStateList.valueOf(Ui.ACCENT)
                        setOnCheckedChangeListener { _, on -> if (on) want.add(k.id) else want.remove(k.id); draw() }
                    })
                }.also { stagger(it, i) })
                holder.addView(View(this).apply { setBackgroundColor(Ui.LINE) }, LinearLayout.LayoutParams(MATCH_PARENT, 1))
            }
            if (running) {
                val ld = Loader(this).apply { style = prefs.getInt("loader", 0).coerceAtLeast(0) }
                val note = Ui.text(this, "Starting", 15f, Ui.WHITE, true).apply { gravity = Gravity.CENTER }
                holder.addView(Ui.card(this, Ui.BLACK, Ui.BLACK).apply {
                    addView(ld, LinearLayout.LayoutParams(MATCH_PARENT, dp(170f))); addView(note, lp(10f))
                    addView(Ui.text(context, "Pause", 16f, Ui.WHITE, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(14f), 0, dp(6f)); setOnClickListener { Packs.stop = true } })
                    setOnClickListener { ld.style = (ld.style + 1) % Loader.STYLES.size; prefs.edit().putInt("loader", ld.style).apply() }
                }, lp(18f))
                holder.addView(game(), lp(14f, h = WRAP_CONTENT))
                loader = ld; stageText = note
            } else {
                val todo = Packs.all(this).filter { it.id in want && !Packs.installed(this, it) }
                Packs.error?.let { holder.addView(Ui.text(this, it, 15f, Ui.BLACK, true), lp(14f)) }
                if (todo.isNotEmpty()) holder.addView(Ui.primary(this, todo.sumOf { Packs.left(this, it) }.let { n -> (if (n < todo.sumOf { it.size }) "Continue, ${mb(n)} left" else "Download ${mb(n)}") }).apply { setOnClickListener { buzz(it); startDownload(todo) } }, lp(18f))
                else if (Packs.has(this, "core")) holder.addView(Ui.primary(this, "Start speaking").apply { setOnClickListener { go(0) } }, lp(18f))
                holder.addView(Ui.secondary(this, "Install from a file").apply { setOnClickListener { pick("*/*", 3) } }, lp(10f))
            }
        }
        draw()
        var was = PackService.running
        onTick = {
            if (was != PackService.running || seen != Packs.version) { was = PackService.running; draw() }
            Packs.progress?.let { g ->
                loader?.percent = g.percent
                val name = Packs.all(this).firstOrNull { it.id == g.pack }?.name ?: ""
                stageText?.text = "${g.note} $name\n${mb(g.done)} of ${mb(g.total)}" + if (g.speed > 0) "  ·  ${"%.1f".format(g.speed / 1e6)} MB/s, ${((g.total - g.done) / g.speed).let { if (it > 90) "${it / 60 + 1} min" else "$it s" }} left" else ""
            }
        }
    }

    private fun startDownload(list: List<Pack>) {
        val run = { if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 8); PackService.start(this, list.map { it.id }) }
        if (Packs.onMobileData(this)) ask("Use mobile data?", "This downloads ${mb(list.sumOf { it.size })}. Wi-Fi may be cheaper.", "Use mobile data") { run() } else run()
    }

    private fun packagesPage() = page("Packages", back = true).also { p ->
        ui.post { }
        open(p.view); packList(p.col)
    }

    // ---------------------------------------------------------------- studio

    private var big: Ring? = null

    private fun studio(): View {
        big = null
        val j = job
        val t = take
        val v = if (j != null) working(j) else if (atPlayer && t != null) playerPage(t) else composer()
        val mode = if (j != null) 1 else 0
        onTick = {
            if ((job != null) != (mode == 1)) go(0, false)
            else job?.let { x -> loader?.percent = x.percent; big?.progress = x.percent / 100f; percentText?.text = "${x.percent}%"; if (!x.cancelled) stageText?.text = x.stage }
            if (mode == 0 && !atPlayer) big?.talk = playing != null
        }
        return v
    }

    private var percentText: TextView? = null

    private fun composer(): View {
        val v = store.active()
        val missing = Engine.needs(v, store.natural && store.canTalk(v)).firstOrNull { !Packs.has(this, it) }
        paper(Ui.WHITE)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(carousel(v), LinearLayout.LayoutParams(MATCH_PARENT, sysTop + dp(290f)))
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22f), dp(14f), dp(22f), sysBottom + dp(96f)) }
        val input = Ui.field(this, if (v.hindi) "यहाँ हिन्दी में लिखें…" else "Write what ${v.name} should say…", draft, 5).apply { textSize = 20f; background = null; setPadding(dp(12f), dp(8f), dp(12f), dp(8f)); onFocusChangeListener = null
            if (Build.VERSION.SDK_INT >= 29) textCursorDrawable = android.graphics.drawable.GradientDrawable().apply { setColor(Ui.ACCENT); setSize(dp(2.5f), dp(24f)) } }
        val count = Ui.text(this, "", 13.5f)
        fun tell() { val n = draft.replace(Expressions.TAG, " ").trim().split(Regex("\\s+")).count { it.isNotEmpty() }; count.text = "$n ${if (n == 1) "word" else "words"} · ${(n / 2.4).toInt()} s" }
        Expressions.load(this)
        glow(input)
        watch(input) { draft = it; tell(); glow(input) }
        tell()
        body.addView(input, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { leftMargin = -dp(12f); rightMargin = -dp(12f); topMargin = -dp(8f) }) // room for the glow
        body.addView(View(this).apply { setBackgroundColor(Ui.LINE) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(1f)))
        body.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            fun add(k: String, say: String, run: () -> Unit) = addView(icon(k, say) { run() }, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { if (childCount == 0) leftMargin = -dp(12f) })
            add("paste", "Paste") {
                val c = getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
                if (c.isNullOrEmpty()) toast("Nothing to paste") else input.text.insert(input.selectionStart.coerceAtLeast(0), c)
            }
            add("close", "Clear the text") { input.setText("") }
            add("face", "Delivery, expression and sounds") { deliverySheet(v) { tag -> input.text.insert(input.selectionStart.coerceAtLeast(0), " $tag ") } }
            take?.let { add("wave", "Last recording") { atPlayer = true; go(0, false) } }
            addView(count, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)); count.gravity = Gravity.END
        }, lp(4f))
        if (!v.hindi) body.addView(delivery(v) { go(0, false) }, lp(10f))
        body.addView(if (missing != null) {
            val k = Packs.all(this).first { it.id == missing }
            Ui.primary(this, "Get ${k.name}, ${mb(k.size)}").apply { setOnClickListener { want.add(missing); packagesPage() } }
        } else Ui.primary(this, "").apply { text = android.text.SpannableString("▶︎   Speak").apply { setSpan(android.text.style.ForegroundColorSpan(v.color), 0, 1, 0) }; contentDescription = "Speak"; setOnClickListener { buzz(it); speak() } }, lp(16f))
        col.addView(body)
        return ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(col) }
    }

    private fun delivery(v: Voice, done: () -> Unit) = segment(listOf("0" to "Reading", "1" to "Natural"), if (store.natural && store.canTalk(v)) "1" else "0") {
        if (it == "1" && !store.canTalk(v)) toast("${v.name} was cloned in an older version. Clone it again to talk naturally.")
        else { store.natural = it == "1"; done() }
    }

    private fun deliverySheet(v: Voice, insert: (String) -> Unit): Unit = sheet("Delivery") { col ->
        Expressions.load(this)
        val talk = !v.hindi && store.natural && store.canTalk(v)
        if (!v.hindi) col.addView(delivery(v) { go(0, false); deliverySheet(v, insert) }, lp(10f))
        if (talk) col.addView(slider("Calmness", 0, 100, 10, store.calm, { if (it < 30) "Lively" else if (it < 70) "Relaxed" else "Very calm" }) { store.calm = it }, lp(18f))
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun draw() {
            holder.removeAllViews()
            holder.addView(segment(listOf("0" to "At the cursor", "1" to "Whole text"), if (wholeText) "1" else "0") { wholeText = it == "1"; draw() })
            if (wholeText) holder.addView(expressionPicker({ expression ?: v.expression }) { expression = it }, lp(12f))
            else {
                holder.addView(tabsRow(Expressions.groups.keys.map { it to it }, tagGroup) { tagGroup = it; draw() }, lp(12f))
                holder.addView(tiles((if (tagGroup == "Emotions" || tagGroup == "Delivery") listOf(Tile("normal", "Normal", "flat", none.color)) else emptyList()) + groupTiles(tagGroup), null) { insert("[$it]"); closeSheet() }, lp(10f))
            }
        }
        draw()
        col.addView(holder, lp(18f))
    }

    /** The chosen voice in the middle, its neighbours at the edges: swipe to change, tap to see everyone. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun carousel(v: Voice) = FrameLayout(this).apply {
        setBackgroundColor(Tint.pale(v.color))
        val all = store.voices()
        val at = all.indexOfFirst { it.id == v.id }
        fun near(k: Int) = all[Math.floorMod(at + k, all.size)]
        val strip = FrameLayout(context)
        val y = sysTop + dp(6f)
        fun put(k: Int, size: Float, dx: Float, a: Float) = Ring(context).show(near(k), Tint.strong(near(k).color).let { if (k == 0) near(k).color else it }).also {
            it.alpha = a
            strip.addView(it, FrameLayout.LayoutParams(dp(size), dp(size), Gravity.CENTER_HORIZONTAL).apply { topMargin = y + dp((204f - size) / 2); leftMargin = dp(dx) })
        }
        put(-1, 126f, -186f, 0.55f); put(1, 126f, 186f, 0.55f)
        big = put(0, 204f, 0f, 1f)
        if (Ease.on) big!!.apply { scaleX = 0.9f; scaleY = 0.9f; animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(Ease.out).start() }
        addView(strip, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(Ui.title(context, v.name, 27f).apply { gravity = Gravity.CENTER }); addView(Ui.text(context, v.about, 14f, 0xFF474747.toInt()).apply { gravity = Gravity.CENTER; maxLines = 1 })
        }, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = y + dp(208f) })
        contentDescription = "Voice: ${v.name}, ${v.about}. Tap to choose another, or swipe."
        setOnClickListener { buzz(it); go(1) }
        var x0 = 0f; var y0 = 0f; var drag = false
        setOnTouchListener { s, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; drag = false; true }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - x0
                    if (!drag && Math.abs(dx) > dp(10f) && Math.abs(dx) > Math.abs(e.rawY - y0)) { drag = true; s.parent.requestDisallowInterceptTouchEvent(true) }
                    if (drag) strip.translationX = dx
                    true
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    val dx = e.rawX - x0
                    if (!drag) { if (e.actionMasked == android.view.MotionEvent.ACTION_UP) s.performClick() }
                    else if (Math.abs(dx) > dp(56f) && e.actionMasked == android.view.MotionEvent.ACTION_UP) {
                        buzz(s); stopPlayer(); expression = null; store.activeId = near(if (dx < 0) 1 else -1).id
                        if (Ease.on) strip.animate().translationX((if (dx < 0) -1 else 1) * dp(186f).toFloat()).setDuration(150).withEndAction { if (tab == 0 && !sub) go(0, false) }.start() else go(0, false)
                    } else strip.animate().translationX(0f).setDuration(260).setInterpolator(Ease.out).start()
                    true
                }
                else -> false
            }
        }
    }

    /** A small play button; nothing of the games shows before it is tapped. */
    private fun game(): View = FrameLayout(this).apply {
        addView(icon("play", "Play a game", 48f, 15f) { openGames() }.apply { background = Ui.box(context, 0xA6FFFFFF.toInt(), 0x14000000, 24f) }, FrameLayout.LayoutParams(dp(48f), dp(48f), Gravity.CENTER_HORIZONTAL))
    }

    private var games: FrameLayout? = null
    private var playingGame = false
    private var gameGroup = "All"

    private fun closeGames() { games?.let { root.removeView(it) }; games = null; playingGame = false; if (!sub && sheet == null) tabs.visibility = View.VISIBLE }

    /** The game library over the waiting page, with the progress still in sight. */
    private fun openGames() {
        closeGames()
        val over = FrameLayout(this).apply { setBackgroundColor(Ui.WHITE); isClickable = true; elevation = dp(20f).toFloat() }
        games = over; tabs.visibility = View.GONE
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, sysTop, 0, sysBottom) }
        val title = Ui.title(this, "Games", 24f)
        val state = Ui.text(this, "", 16f, Ui.BLACK, true).apply { gravity = Gravity.CENTER; minHeight = dp(48f); setPadding(dp(16f), 0, dp(18f), 0); fontFeatureSettings = "tnum" }
        val body = FrameLayout(this)
        fun list() {
            playingGame = false; title.text = "Games"; col.setBackgroundColor(Ui.WHITE); body.removeAllViews()
            val v = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16f), dp(2f), dp(16f), dp(24f)) }
            v.addView(tabsRow(com.voicelab.nanotest.games.Library.groups.map { it to it }, gameGroup) { gameGroup = it; list() })
            val shown = com.voicelab.nanotest.games.Library.all.filter { gameGroup == "All" || it.group == gameGroup }
            for ((k, three) in shown.chunked(3).withIndex()) v.addView(LinearLayout(this).apply {
                isBaselineAligned = false
                for (j in 0..2) {
                    val e = three.getOrNull(j)
                    addView(if (e == null) View(context) else LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL; isFocusable = true; contentDescription = e.name
                        addView(GameCard(context, e), LinearLayout.LayoutParams(MATCH_PARENT, dp(138f)))
                        addView(Ui.text(context, e.name, 14f, Ui.BLACK, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.CENTER }, lp(6f))
                        Ui.press(this)
                        setOnClickListener { buzz(it); playGame(e) }
                    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (j > 0) leftMargin = dp(10f) })
                }
            }, lp(if (k == 0) 14f else 16f))
            body.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(v) }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        gamesBack = { if (playingGame) list() else closeGames() }
        playGame = { e ->
            playingGame = true; title.text = e.name; body.removeAllViews()
            if (e.id == "penalty") body.addView(Football(this, store), FrameLayout.LayoutParams(MATCH_PARENT, dp(340f), Gravity.CENTER).apply { setMargins(dp(12f), 0, dp(12f), dp(40f)) })
            else body.addView(GameView(this, store, e), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(icon("back", "Back") { gamesBack() }, LinearLayout.LayoutParams(dp(52f), dp(52f)))
            addView(title, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)); addView(state, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(12f) })
        })
        col.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        over.addView(col, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(over, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        state.setOnClickListener { if (job == null && !PackService.running) closeGames() }
        over.postDelayed(object : Runnable { override fun run() {
            if (games !== over) return
            state.text = job?.let { "${it.percent}%" } ?: if (PackService.running) "${loader?.percent ?: 0}%" else "Ready"
            state.background = if (state.text == "Ready") Ui.box(this@MainActivity, Ui.ACCENT, Ui.ACCENT, 16f) else null
            state.setTextColor(if (state.text == "Ready") Ui.WHITE else Ui.BLACK)
            over.postDelayed(this, 300)
        } }, 0)
        list()
    }

    private var gamesBack: () -> Unit = {}
    private var playGame: (com.voicelab.nanotest.games.Library.Entry) -> Unit = {}

    /** Making speech: the ring fills with the voice's colour, and there is a game to play. */
    private fun working(j: Job): View {
        val v = store.active()
        val bg = Tint.pale(v.color, 0.86f)
        paper(bg)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(18f), sysTop + dp(14f), dp(18f), sysBottom + dp(96f)) }
        val style = prefs.getInt("loader", -1)
        percentText = null
        if (style < 0) {
            big = Ring(this).show(v, Tint.strong(v.color)).apply { faint = (v.color and 0xFFFFFF) or 0x33000000; talk = true; progress = j.percent / 100f }
            col.addView(big, LinearLayout.LayoutParams(dp(252f), dp(252f)))
            percentText = Ui.title(this, "${j.percent}%", 58f).apply { fontFeatureSettings = "tnum"; includeFontPadding = false }
            col.addView(percentText, lp(10f, WRAP_CONTENT))
        } else {
            val ld = Loader(this).apply { this.style = style; percent = j.percent }
            loader = ld
            col.addView(Ui.card(this, Ui.BLACK, Ui.BLACK).apply { addView(ld, LinearLayout.LayoutParams(MATCH_PARENT, dp(190f))) }, lp(14f))
        }
        val tx = Ui.text(this, j.stage, 16f, 0xFF474747.toInt(), true).apply { gravity = Gravity.CENTER }
        stageText = tx
        col.addView(tx, lp(6f))
        col.addView(row(Ui.text(this, "Change style", 15f, Ui.BLACK, true).apply { gravity = Gravity.CENTER; minHeight = dp(48f); background = Ui.box(context, 0xA6FFFFFF.toInt(), Ui.WHITE, 16f); setOnClickListener { buzz(it); prefs.edit().putInt("loader", if (style + 1 >= Loader.STYLES.size) -1 else style + 1).apply(); go(0, false) } },
            Ui.text(this, "Cancel", 15f, Ui.BLACK, true).apply { gravity = Gravity.CENTER; minHeight = dp(48f); background = Ui.box(context, 0xA6FFFFFF.toInt(), Ui.WHITE, 16f); setOnClickListener { j.cancelled = true; tx.text = "Stopping" } }), lp(12f))
        col.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        col.addView(game(), lp(8f, h = WRAP_CONTENT))
        return ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(col) }
    }

    /** The finished recording on a glass panel over the voice's colour. */
    private fun playerPage(t: Store.Take): View {
        val v = store.voices().firstOrNull { it.name == t.voice } ?: store.active()
        paper(v.color)
        val frame = FrameLayout(this)
        val back = FrameLayout(this).apply { setBackgroundColor(v.color) }
        val on = if (Tint.dark(v.color)) Ui.WHITE else Ui.BLACK
        back.addView(Ring(this).show(v, (on and 0xFFFFFF) or 0x30000000, null, " ").apply { getChildAt(0).alpha = 0f }, FrameLayout.LayoutParams(dp(620f), dp(620f), Gravity.CENTER_HORIZONTAL).apply { topMargin = sysTop + dp(300f); leftMargin = -dp(120f); rightMargin = -dp(120f) })
        val ring = Ring(this).show(v, (on and 0xFFFFFF) or 0xD8000000.toInt())
        back.addView(ring, FrameLayout.LayoutParams(dp(226f), dp(226f), Gravity.CENTER_HORIZONTAL).apply { topMargin = sysTop + dp(30f) })
        frame.addView(back, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22f), dp(20f), dp(22f), dp(20f)) }
        box.addView(Ui.title(this, t.voice, 26f))
        box.addView(Ui.text(this, t.text, 14.5f, 0xFF3A3A3A.toInt()).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(2f))
        val bytes = t.file.readBytes()
        val ink = Tint.strong(v.color)
        val wave = WavePlayer(this).apply { color = ink; load(bytes) }
        box.addView(wave, lp(16f, h = dp(84f)))
        val now = Ui.text(this, "", 13f, 0xFF3A3A3A.toInt()); val end = Ui.text(this, "", 13f, 0xFF3A3A3A.toInt()).apply { gravity = Gravity.END }
        box.addView(row(now, end), lp(6f))
        val btn = icon("play", "Play", 80f, 24f, Ui.WHITE) { playToggle(t) }.apply { background = Ui.box(context, Ui.BLACK, Ui.BLACK, 40f) }
        fun side(k: String, say: String, run: () -> Unit) = icon(k, say, 56f, 16f) { run() }.apply { background = Ui.box(context, 0xA6FFFFFF.toInt(), 0x00FFFFFF, 20f) }
        box.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            fun gap(x: View, s: Float) = addView(x, LinearLayout.LayoutParams(dp(s), dp(s)).apply { leftMargin = dp(7f); rightMargin = dp(7f) })
            gap(side("share", "Share") { share(t) }, 54f); gap(side("settings", "Sound") { soundPage(t) }, 54f); gap(btn, 80f); gap(side("download", "Download") { download(t) }, 54f); gap(side("edit", "Write something else") { atPlayer = false; stopPlayer(); go(0, false) }, 54f)
        }, lp(16f))
        if (takeNote.isNotEmpty()) box.addView(Ui.text(this, takeNote, 13.5f, Ui.BLACK), lp(12f))
        val glass = Glass(this, back, 34f, 0x8CFFFFFF.toInt()).apply { addView(box) }
        frame.addView(glass, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(14f), sysTop + dp(278f), dp(14f), 0) })
        wave.onSeek = { f -> if (playing != t.file.path) playToggle(t); player?.let { it.seekTo((it.duration * f).toInt()) } }
        fun clock(ms: Int) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
        box.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            val r = object : Runnable { override fun run() {
                val p = player
                if (p != null && playing == t.file.path) { try { wave.position = p.currentPosition / p.duration.coerceAtLeast(1).toFloat(); btn.set(if (p.isPlaying) "pause" else "play"); ring.talk = p.isPlaying; now.text = clock(p.currentPosition); end.text = clock(p.duration) } catch (_: IllegalStateException) { } }
                else { btn.set("play"); ring.talk = false; now.text = clock(0); end.text = clock((t.seconds * 1000).toInt()) }
                box.postDelayed(this, 60)
            } }
            override fun onViewAttachedToWindow(v: View) { r.run() }
            override fun onViewDetachedFromWindow(v: View) { box.removeCallbacks(r) }
        })
        return ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(frame, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
    }

    private fun speak() {
        val v = store.active()
        Engine.problem(v, draft)?.let { return toast(it) }
        if (job != null) return
        val text = draft
        val expr = expression ?: v.expression
        val j = Job()
        job = j
        stopPlayer()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        thread {
            try {
                val raw = Engine.speak(applicationContext, store, v, text, expr, store.natural, store.calm, j)
                val wav = Engine.wav(Engine.finish(applicationContext, raw, store.tone, j))
                val t = store.addTake(wav, raw, v.name, text)
                ui.post {
                    take = t; atPlayer = true
                    takeNote = listOfNotNull("${j.unsure} part(s) may have a wrong word.".takeIf { j.unsure > 0 }, "Not known here, left out: ${j.ignored.joinToString(" ")}".takeIf { j.ignored.isNotEmpty() }).joinToString(" ")
                    if (store.autoplay && !isFinishing) playToggle(t)
                }
            } catch (e: Throwable) { fail("Could not make the speech", e) }
            ui.post { job = null; window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
    }

    // ---------------------------------------------------------------- playing, saving

    private fun stopPlayer() { player?.release(); player = null; playing = null }

    private fun playToggle(t: Store.Take) {
        val p = player
        if (p != null && playing == t.file.path) { if (p.isPlaying) p.pause() else p.start(); return }
        stopPlayer()
        try { player = MediaPlayer().apply { setDataSource(t.file.path); prepare(); start() }; playing = t.file.path } catch (e: Exception) { fail("Could not play", e) }
    }

    private fun preview(v: Voice) {
        stopPlayer()
        try {
            val fd = assets.openFd("previews/${v.id}${if (store.natural && v.builtIn && !v.hindi) "_n" else ""}.ogg")
            player = MediaPlayer().apply { setDataSource(fd.fileDescriptor, fd.startOffset, fd.length); prepare(); start(); setOnCompletionListener { stopPlayer() } }
            fd.close()
            playing = "preview:${v.id}"
        } catch (e: Exception) { toast("No preview for this voice") }
    }

    private fun fileName(t: Store.Take) = "VoiceBox ${t.voice} ${java.text.SimpleDateFormat("yyyy-MM-dd HH-mm-ss", java.util.Locale.US).format(java.util.Date(t.file.nameWithoutExtension.toLongOrNull() ?: 0))}.wav".replace(Regex("[\\\\/:*?\"<>|]"), "_")

    private var saving: Store.Take? = null

    private var browserSave: BrowserSave? = null

    /** Opens Chrome, or the phone's own browser, which saves the file where every download goes. */
    private fun download(t: Store.Take) {
        try {
            browserSave?.close()
            val b = BrowserSave(t.file, fileName(t), t.voice).also { browserSave = it }
            val go = Intent(Intent.ACTION_VIEW, Uri.parse(b.url)).addCategory(Intent.CATEGORY_BROWSABLE)
            try { startActivity(Intent(go).setPackage("com.android.chrome")) } catch (e: android.content.ActivityNotFoundException) { startActivity(go) }
        } catch (e: Exception) { saveToMusic(t) }
    }

    /** For a phone without a browser. */
    private fun saveToMusic(t: Store.Take) {
        if (Build.VERSION.SDK_INT < 29) {
            saving = t
            return startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "audio/x-wav"; putExtra(Intent.EXTRA_TITLE, fileName(t)) }, 4)
        }
        try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName(t)); put(MediaStore.MediaColumns.MIME_TYPE, "audio/x-wav")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Voice Box"); put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException("The phone refused to create the file")
            contentResolver.openOutputStream(uri)!!.use { o -> t.file.inputStream().use { it.copyTo(o) } }
            contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            toast("Saved to Music, Voice Box")
        } catch (e: Exception) { fail("Could not save", e) }
    }

    private fun share(t: Store.Take) {
        val f = File(cacheDir, fileName(t)).also { t.file.copyTo(it, true) }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"; putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(context(), "$packageName.files", f)); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Share audio"))
    }

    private fun context() = this

    // ---------------------------------------------------------------- sound

    private fun soundPage(t: Store.Take?) {
        val p = page("Sound", back = true)
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p.col.addView(holder, lp(12f))
        fun draw() {
            holder.removeAllViews()
            val tn = store.tone
            holder.addView(tabsRow(Tone.PRESETS.map { it.first to it.first }, Tone.PRESETS.firstOrNull { it.second == tn }?.first) { n -> store.tone = Tone.PRESETS.first { it.first == n }.second; draw() }, lp(6f))
            fun add(v: View) = holder.addView(v, lp(16f))
            add(slider("Noise removal", 0, 100, 5, tn.noise, { if (it == 0) "Off" else "$it%" }) { store.tone = store.tone.copy(noise = it) })
            add(slider("Clarity", 0, 100, 5, tn.clarity, { "$it%" }) { store.tone = store.tone.copy(clarity = it) })
            add(slider("Bass", -100, 100, 10, tn.bass, { if (it > 0) "+$it" else "$it" }) { store.tone = store.tone.copy(bass = it) })
            add(slider("Brightness", -100, 100, 10, tn.bright, { if (it > 0) "+$it" else "$it" }) { store.tone = store.tone.copy(bright = it) })
            add(slider("Speed", 60, 160, 5, tn.speed, { "%.2f×".format(it / 100.0) }) { store.tone = store.tone.copy(speed = it) })
            add(slider("Loudness", -28, -10, 1, tn.loudness, { "$it LUFS" }) { store.tone = store.tone.copy(loudness = it) })
            val raw = t?.let { store.raw(it) }
            if (t != null) holder.addView(Ui.primary(this, if (raw == null) "Too old to change" else "Apply and listen").apply {
                isEnabled = raw != null
                setOnClickListener {
                    if (job != null) return@setOnClickListener toast("Wait for the current job to finish")
                    isEnabled = false; text = "Working 0%"
                    val j = Job { x -> ui.post { text = "Working ${((x.percent - 90).coerceAtLeast(0) * 11).coerceAtMost(99)}%" } }
                    job = j
                    thread {
                        try {
                            val w = Engine.wav(Engine.finish(applicationContext, raw!!, store.tone, j))
                            t.file.writeBytes(w)
                            ui.post { stopPlayer(); take = t; atPlayer = true; playToggle(t) }
                        } catch (e: Throwable) { fail("Could not change the sound", e) }
                        ui.post { job = null; isEnabled = true; text = "Apply and listen" }
                    }
                }
            }, lp(18f))
        }
        draw()
        open(p.view)
    }

    // ---------------------------------------------------------------- voices

    private var filter = "All"
    private var query = ""

    private fun voicesPage(): View {
        val p = page("Voices")
        (p.col.getChildAt(0) as LinearLayout).apply {
            (getChildAt(0).layoutParams as LinearLayout.LayoutParams).apply { width = 0; weight = 1f }
            addView(icon("find", "Search") { searching = !searching; if (!searching) query = ""; go(1, false) }, LinearLayout.LayoutParams(dp(48f), dp(48f)))
            addView(icon("plus", "Add your own voice") { open(addVoicePage()) }, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { rightMargin = -dp(12f) })
        }
        val tabBox = FrameLayout(this)
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun draw(animate: Boolean) {
            val vs = store.voices()
            val groups = listOf("All", "Favourites") + vs.map { it.group }.distinct()
            if (filter !in groups) filter = "All"
            tabBox.removeAllViews()
            tabBox.addView(tabsRow(groups.map { it to it }, filter) { filter = it; draw(true) })
            grid.removeAllViews()
            val active = store.active().id
            val shown = vs.filter { (filter == "All" || (filter == "Favourites" && it.fav) || it.group == filter) && (query.isBlank() || "${it.name} ${it.about} ${it.group}".contains(query.trim(), true)) }
            if (shown.isEmpty()) grid.addView(Ui.text(this, if (filter == "Favourites") "No favourites yet." else "No voice matches.", 15f), lp(20f))
            for ((k, three) in shown.chunked(3).withIndex()) grid.addView(LinearLayout(this).apply {
                isBaselineAligned = false
                for (j in 0..2) {
                    val v = three.getOrNull(j)
                    addView(if (v == null) View(context) else FrameLayout(context).apply {
                        isFocusable = true; contentDescription = "${v.name}, ${v.about}" + if (v.id == active) ", chosen" else ""
                        background = Ui.box(context, if (v.id == active) Tint.pale(v.color) else 0, 0, 24f); setPadding(dp(4f), dp(8f), dp(4f), dp(10f))
                        addView(LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                            addView(Ring(context).show(v), LinearLayout.LayoutParams(dp(100f), dp(100f)))
                            addView(Ui.text(context, v.name, 15f, Ui.BLACK, true).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, lp(4f))
                            addView(Ui.text(context, v.about.substringBefore(" · ").substringAfterLast(", "), 12.5f).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
                        }, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                        if (v.fav) addView(Icon(context, "star"), FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.TOP or Gravity.END))
                        Ui.press(this); setOnClickListener { buzz(it); voiceSheet(v) }
                    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                }
            }.also { if (animate) stagger(it, k) }, lp(6f))
        }
        if (searching) {
            val search = Ui.field(this, "Name or accent", query)
            p.col.addView(search, lp(10f))
            watch(search) { query = it; draw(false) }
            search.post { search.requestFocus() }
        }
        p.col.addView(tabBox, lp(6f))
        p.col.addView(grid, lp(10f))
        draw(true)
        return p.view
    }

    private var searching = false

    private fun voiceSheet(v: Voice) = sheet(v.name) { col ->
        val ring = Ring(this).show(v)
        (col.getChildAt(0) as LinearLayout).apply {
            addView(icon("star", "Favourite ${v.name}") { store.toggleFav(v.id); it.on = !it.on; if (tab == 1 && !sub) { val y = (page.getChildAt(0) as? ScrollView)?.scrollY ?: 0; val s = sheet; sheet = null; go(1, false); sheet = s; tabs.visibility = View.GONE; (page.getChildAt(0) as? ScrollView)?.let { q -> q.post { q.scrollTo(0, y) } } } }.apply { on = v.fav }, 1, LinearLayout.LayoutParams(dp(48f), dp(48f)))
            addView(icon("edit", "Edit ${v.name}") { open(editPage(v)) }, 2, LinearLayout.LayoutParams(dp(48f), dp(48f)))
        }
        col.addView(Ui.text(this, v.about, 15f, 0xFF3A3A3A.toInt()))
        col.addView(ring, LinearLayout.LayoutParams(dp(190f), dp(190f)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(8f) })
        val key = "preview:${v.id}"
        ring.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            val r = object : Runnable { override fun run() { ring.talk = playing == key; ring.postDelayed(this, 120) } }
            override fun onViewAttachedToWindow(x: View) { r.run() }
            override fun onViewDetachedFromWindow(x: View) { ring.removeCallbacks(r); if (playing == key) stopPlayer() }
        })
        if (v.builtIn) { ring.isFocusable = true; ring.contentDescription = "Hear ${v.name}"; ring.setOnClickListener { if (playing == key) stopPlayer() else preview(v) }; preview(v) }
        col.addView(Ui.primary(this, "Use ${v.name}").apply { setOnClickListener { buzz(it); stopPlayer(); store.activeId = v.id; expression = null; atPlayer = false; go(0) } }, lp(14f))
    }

    private var photoFor: String? = null
    private var photoDone: (() -> Unit)? = null

    private fun editPage(v: Voice): View {
        val p = page("Edit voice", back = true)
        var glyph = v.glyph
        var expr = v.expression
        val name = Ui.field(this, "Voice name", v.name)
        val about = Ui.field(this, "Short description", v.about)
        val av = Ring(this).show(v)
        fun redraw() { av.show(v, v.color, store.photoFile(v.id).takeIf { it.exists() } ?: "avatars/${v.id}.webp".takeIf { v.builtIn }, glyph, name.text.toString()); if (Ease.on) { av.scaleX = 0.86f; av.scaleY = 0.86f; av.animate().scaleX(1f).scaleY(1f).setDuration(360).setInterpolator(Ease.out).start() } }
        p.col.addView(av, LinearLayout.LayoutParams(dp(150f), dp(150f)).apply { topMargin = dp(10f); gravity = Gravity.CENTER_HORIZONTAL })
        p.col.addView(row(Ui.secondary(this, "Choose photo").apply { setOnClickListener { photoFor = v.id; photoDone = { redraw() }; pick("image/*", 2) } },
            Ui.secondary(this, "Remove photo").apply { setOnClickListener { store.photoFile(v.id).delete(); redraw() } }), lp(16f))
        p.col.addView(head("Or pick a symbol"), lp(20f))
        val symbols = FrameLayout(this)
        fun symbolRow() { symbols.removeAllViews(); symbols.addView(tabsRow(listOf("" to if (v.builtIn) "Icon" else "Initial") + listOf("★", "♪", "☾", "✦", "●", "▲", "◆", "♛", "✿", "∞").map { it to it }, glyph) { glyph = it; redraw(); symbolRow() }) }
        symbolRow()
        p.col.addView(symbols, lp(8f))
        p.col.addView(head("Name"), lp(20f)); p.col.addView(name, lp(8f))
        p.col.addView(head("Description"), lp(18f)); p.col.addView(about, lp(8f))
        Expressions.load(this)
        p.col.addView(head("Default expression"), lp(18f))
        p.col.addView(expressionPicker({ expr }) { expr = it }, lp(8f))
        p.col.addView(Ui.primary(this, "Save").apply { setOnClickListener {
            val n = name.text.toString().trim().take(40)
            if (n.isEmpty()) return@setOnClickListener toast("Give the voice a name")
            store.edit(v.id, n, about.text.toString().trim().take(60), expr, glyph); go(1)
        } }, lp(26f))
        p.col.addView(Ui.secondary(this, if (v.builtIn) "Reset to original" else "Delete voice").apply { setOnClickListener {
            ask(if (v.builtIn) "Reset ${v.name}?" else "Delete ${v.name}?", if (v.builtIn) "Its original name, picture and expression come back." else "The voice is removed from this phone. This cannot be undone.", if (v.builtIn) "Reset" else "Delete") { store.delete(v); thread { Engine.forget(v.id) }; go(1) }
        } }, lp(10f))
        return p.view
    }

    // ---------------------------------------------------------------- adding a voice

    private var source: Uri? = null
    private var sourceLabel = ""
    private var recorder: MediaRecorder? = null
    private var recFile: File? = null
    private var recStart = 0L
    private var newName = ""
    private var consent = false

    private fun addVoicePage(): View {
        val p = page("Add your voice", "10 to 20 seconds, one person speaking.", true)
        if (!Packs.has(this, "clone") || !Packs.has(this, "core")) {
            p.col.addView(Ui.text(this, "Cloning needs two packages that are not installed yet.", 16f, Ui.BLACK), lp(20f))
            p.col.addView(Ui.primary(this, "Open packages").apply { setOnClickListener { want.add("core"); want.add("clone"); packagesPage() } }, lp(16f))
            return p.view
        }
        val recording = recorder != null
        val name = Ui.field(this, "For example Amma, Podcast voice, Me", newName)
        watch(name) { newName = it }
        p.col.addView(head("Name this voice"), lp(20f)); p.col.addView(name, lp(8f))
        p.col.addView(head("Voice sample"), lp(20f))
        p.col.addView(row(Ui.secondary(this, "Choose file").apply { isEnabled = !recording; setOnClickListener { pick("audio/*", 1) } },
            Ui.secondary(this, if (recording) "Stop" else "Record now").apply { setOnClickListener { buzz(it); if (recording) { stopRecording(true); open(addVoicePage()) } else startRecording() } }), lp(8f))
        val info = Ui.text(this, if (source == null) "No sample chosen yet." else "Sample: $sourceLabel", 15f, Ui.BLACK)
        p.col.addView(info, lp(10f))
        if (recording) {
            val mark = Mark(this).apply { talk = 1f }
            p.col.addView(mark, LinearLayout.LayoutParams(dp(84f), dp(84f)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(12f) })
            p.col.addView(Ui.card(this, Ui.SOFT, Ui.SOFT).apply {
                addView(Ui.text(context, "Read this aloud in your normal voice", 14f))
                addView(Ui.text(context, "Hello, this is my own voice. I like to wake up early, drink a cup of tea, and plan what I will do during the day. Sometimes I read the news, and sometimes I simply sit and listen to the sounds outside my window.", 18f, Ui.BLACK), lp(8f))
            }, lp(14f))
            val tick = object : Runnable { override fun run() {
                if (recorder == null) return
                val s = (System.currentTimeMillis() - recStart) / 1000
                info.text = "Recording: $s s" + if (s < 10) " (10 or more is best)" else ""
                if (s >= 30) { stopRecording(true); open(addVoicePage()) } else ui.postDelayed(this, 250)
            } }
            tick.run()
        }
        p.col.addView(CheckBox(this).apply {
            text = "This is my own voice, or I have this person's clear permission to clone it."; textSize = 15f; minimumHeight = dp(48f)
            setTextColor(Ui.BLACK); buttonTintList = ColorStateList.valueOf(Ui.ACCENT); isChecked = consent
            setOnCheckedChangeListener { _, on -> consent = on }
        }, lp(16f))
        p.col.addView(Ui.primary(this, "Create voice").apply { setOnClickListener {
            val src = source
            when {
                recorder != null -> toast("Stop the recording first")
                newName.isBlank() -> toast("Give the voice a name")
                src == null -> toast("Choose a file or record a sample")
                !consent -> toast("Please confirm you have permission")
                job != null -> toast("Wait for the current job to finish")
                else -> createVoice(src, newName.trim().take(40))
            }
        } }, lp(18f))
        return p.view
    }

    private fun startRecording() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 7)
        stopPlayer()
        val f = File(cacheDir, "sample.m4a")
        try {
            recorder = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()).apply {
                setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION) // no noise gate or auto gain
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(48000); setAudioEncodingBitRate(192000); setOutputFile(f.path); prepare(); start()
            }
            recFile = f; recStart = System.currentTimeMillis()
            open(addVoicePage())
        } catch (e: Exception) { recorder?.release(); recorder = null; fail("Could not record", e) }
    }

    private fun stopRecording(keep: Boolean) {
        val r = recorder ?: return
        recorder = null
        val ok = try { r.stop(); true } catch (e: RuntimeException) { false } finally { r.release() }
        if (keep && ok) { source = Uri.fromFile(recFile); sourceLabel = "recording, ${(System.currentTimeMillis() - recStart) / 1000} s" } else recFile?.delete()
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        if (code == 7) if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) startRecording() else toast("Recording needs the microphone permission")
    }

    private fun createVoice(src: Uri, name: String) {
        val j = Job()
        job = j
        val ld = Loader(this).apply { style = prefs.getInt("loader", 0).coerceAtLeast(0) }
        val tx = Ui.text(this, j.stage, 16f, Ui.WHITE, true).apply { gravity = Gravity.CENTER }
        val p = page("Learning $name", "Keep the app open.")
        p.col.addView(Ui.card(this, Ui.BLACK, Ui.BLACK).apply { addView(ld, LinearLayout.LayoutParams(MATCH_PARENT, dp(190f))); addView(tx, lp(10f)) }, lp(18f))
        p.col.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        p.col.addView(game(), lp(20f, h = WRAP_CONTENT))
        open(p.view)
        onTick = { ld.percent = j.percent; tx.text = j.stage }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        thread {
            val id = store.newId()
            try {
                Engine.clone(applicationContext, store, src, id, j)
                store.edit(id, name, "Cloned voice", "", "")
                recFile?.delete()
                ui.post { job = null; source = null; newName = ""; consent = false; store.activeId = id; expression = null; go(0); toast("$name is ready") }
            } catch (e: Throwable) { ui.post { job = null; open(addVoicePage()) }; fail("Could not use that sample", e) }
            ui.post { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
    }

    private fun pick(type: String, code: Int) = try {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); this.type = type }, code)
    } catch (e: Exception) { toast("No file picker on this phone") }

    @Deprecated("Activity result API kept simple")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            1 -> {
                source = uri
                sourceLabel = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "audio file"
                open(addVoicePage())
            }
            2 -> photoFor?.let { id -> try { savePhoto(uri, store.photoFile(id)); photoDone?.invoke() } catch (e: Exception) { fail("Could not use that picture", e) } }
            3 -> PackService.import(this, uri)
            4 -> saving?.let { t -> try { contentResolver.openOutputStream(uri)!!.use { o -> t.file.inputStream().use { it.copyTo(o) } }; toast("Saved") } catch (e: Exception) { fail("Could not save", e) } }
        }
    }

    /** Re-encoded small: keeps no location or other data from the original photo. */
    private fun savePhoto(uri: Uri, out: File) {
        val bmp = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, i, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val s = 320.0 / minOf(i.size.width, i.size.height)
            if (s < 1) d.setTargetSize((i.size.width * s).toInt().coerceAtLeast(1), (i.size.height * s).toInt().coerceAtLeast(1))
        } else contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 8 })!! }
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    // ---------------------------------------------------------------- library

    private fun libraryPage(): View {
        val p = page("Library")
        val list = store.history()
        if (list.isEmpty()) {
            p.col.addView(Ui.text(this, "Nothing here yet.", 16f), lp(20f))
            p.col.addView(Ui.primary(this, "Go to Studio").apply { setOnClickListener { go(0) } }, lp(18f))
        }
        for ((i, t) in list.withIndex()) p.col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16f), dp(14f), dp(8f), dp(4f)); background = Ui.box(context, Ui.WHITE, Ui.WHITE, 22f)
            setOnClickListener { take = t; takeNote = ""; atPlayer = true; go(0) }
            addView(Ui.text(context, t.text, 16f, Ui.BLACK).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                store.voices().firstOrNull { it.name == t.voice }?.let { v -> addView(Avatar(context).apply { tint = v.color }.show(v.name, v.glyph, v.photo), LinearLayout.LayoutParams(dp(30f), dp(30f)).apply { rightMargin = dp(10f) }) }
                addView(Ui.text(context, "${t.voice} · ${"%.0f".format(t.seconds)} s", 14f), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(icon("play", "Play", 46f, 12f) { ic -> playToggle(t); ic.set(if (player?.isPlaying == true && playing == t.file.path) "pause" else "play"); player?.setOnCompletionListener { ic.set("play") } }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
                addView(icon("download", "Download", 46f, 12f) { download(t) }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
                addView(icon("share", "Share", 46f, 12f) { share(t) }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
                addView(icon("trash", "Delete", 46f, 12f) { ask("Delete this recording?", "It is removed from the app. Copies you downloaded stay.", "Delete") { stopPlayer(); store.deleteTake(t); if (take?.file == t.file) take = null; go(2) } }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
            })
        }.also { stagger(it, i) }, lp(if (i == 0) 14f else 10f))
        return p.view
    }

    // ---------------------------------------------------------------- API

    private fun apiPage(): View {
        val p = page("API")
        val on = ApiService.running
        val ink = if (on) Ui.WHITE else Ui.BLACK
        val ips = ApiService.addresses()
        val live = Ui.text(this, "", 14f, if (on) 0xFFC8C8C8.toInt() else Ui.GREY)
        p.col.addView(Ui.card(this, if (on) Ui.BLACK else Ui.WHITE, if (on) Ui.BLACK else Ui.WHITE).apply {
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(Ui.text(context, if (on) "API is on" else "API is off", 20f, ink, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(Toggle(context, if (on) Ui.ACCENT else Ui.BLACK).apply {
                    isChecked = on; contentDescription = "Turn the API on or off"
                    setOnCheckedChangeListener { _, v ->
                        val i = Intent(context, ApiService::class.java)
                        if (v) { if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 8); startForegroundService(i) } else stopService(i)
                        ui.postDelayed({ if (tab == 3 && !sub) go(3) }, 500)
                    }
                })
            })
            if (on) for (ip in ips.ifEmpty { listOf("") }) addView(Ui.text(context, if (ip.isEmpty()) "Connect to Wi-Fi or turn on the hotspot to get an address." else "http://$ip:${ApiService.PORT}", 17f, ink, true).apply { setTextIsSelectable(true) }, lp(6f))
            else ApiService.error?.let { addView(Ui.text(context, it, 15f, ink), lp(4f)) }
            if (on) addView(live, lp(6f))
        }, lp(16f))
        onTick = { live.text = if (on) "${ApiService.served} made · ${ApiService.waiting.get()} in line" else "" }
        p.col.addView(head("Keys"), lp(26f))
        val list = keys.list()
        if (list.isEmpty()) p.col.addView(Ui.text(this, "No keys yet.", 15f), lp(4f))
        for (k in list) p.col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(Ui.text(context, k.name, 16f, Ui.BLACK, true)); addView(Ui.text(context, k.hint, 14f)) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(Ui.text(context, "Revoke", 15f, Ui.BLACK, true).apply { setPadding(dp(14f), dp(14f), 0, dp(14f)); setOnClickListener { ask("Revoke ${k.name}?", "Anything using this key stops working.", "Revoke") { keys.revoke(k.id); go(3) } } })
        }, lp(8f))
        p.col.addView(Ui.primary(this, "Create a key").apply { setOnClickListener { newKey() } }, lp(14f))
        p.col.addView(head("On another device"), lp(28f))
        val base = "http://${ips.firstOrNull() ?: "PHONE-IP"}:${ApiService.PORT}"
        val sample = "curl $base/v1/speech \\\n  -H \"Authorization: Bearer YOUR_KEY\" \\\n  -d '{\"text\":\"Hello\",\"voice\":\"${store.active().id}\"}' \\\n  -o hello.wav"
        p.col.addView(Ui.card(this, Ui.WHITE, Ui.WHITE).apply { addView(TextView(context).apply { text = sample; typeface = android.graphics.Typeface.MONOSPACE; textSize = 12.5f; setTextColor(Ui.BLACK); setTextIsSelectable(true) }) }, lp(10f))
        p.col.addView(row(Ui.secondary(this, "Copy example").apply { setOnClickListener { copy(sample, false) } }, Ui.secondary(this, "Copy address").apply { setOnClickListener { copy(base, false) } }), lp(10f))
        p.col.addView(Ui.text(this, "Not encrypted. Use a network you trust.", 13f), lp(10f))
        return p.view
    }

    private fun newKey() {
        val name = Ui.field(this, "For example My PC", "")
        val wrap = FrameLayout(this).apply { setPadding(dp(22f), dp(10f), dp(22f), 0); addView(name) }
        AlertDialog.Builder(this).setTitle("Name this key").setView(wrap).setPositiveButton("Create") { _, _ ->
            val key = keys.create(name.text.toString().trim().ifEmpty { "Key" }.take(40))
            AlertDialog.Builder(this).setTitle("Copy it now").setMessage("$key\n\nThis is the only time the full key is shown.")
                .setPositiveButton("Copy key") { _, _ -> copy(key, true); go(3) }.setOnCancelListener { go(3) }.show()
        }.setNegativeButton("Cancel", null).show()
    }

    private fun copy(s: String, secret: Boolean) {
        val clip = ClipData.newPlainText("Voice Box", s)
        if (secret && Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        toast("Copied")
    }

    // ---------------------------------------------------------------- settings

    /** Redraw without losing the place on the page. */
    private fun keep(run: () -> Unit) {
        val y = (page.getChildAt(0) as? ScrollView)?.scrollY ?: 0
        run()
        (page.getChildAt(0) as? ScrollView)?.let { it.post { it.scrollTo(0, y) } }
    }

    private fun settingsPage(): View {
        val p = page("Settings")
        fun end(s: String) = Ui.text(this, s, 14.5f)
        group(p.col,
            item("wave", 0xFFFF6B6B, "Sound", end("")) { soundPage(null) },
            item("box", 0xFF5E60CE, "Packages", end("${Packs.all(this).count { Packs.installed(this, it) }} of ${Packs.all(this).size}")) { packagesPage() })
        group(p.col,
            switchItem("check", 0xFF1FA08F, "Check every word", store.check) { store.check = it },
            switchItem("play", 0xFFE99A00, "Play when ready", store.autoplay) { store.autoplay = it },
            switchItem("buzz", 0xFFD6409F, "Vibration", store.haptics) { store.haptics = it })
        fun block(title: String, v: View) = p.col.addView(Ui.card(this, Ui.WHITE, Ui.WHITE).apply { if (title.isNotEmpty()) addView(head(title)); addView(v, lp(if (title.isEmpty()) 0f else 8f)) }, lp(16f))
        block("Reading style", segment(listOf("0" to "Steady", "1" to "Expressive"), store.mode.toString()) { store.mode = it.toInt(); keep { go(4, false) } })
        block("", slider("Pause between sentences", 0, 800, 50, store.pauseMs, { "$it ms" }) { store.pauseMs = it })
        block("Loading style", tabsRow(listOf("-1" to "Voice ring") + Loader.STYLES.mapIndexed { i, s -> "$i" to s }, "${prefs.getInt("loader", -1)}") { prefs.edit().putInt("loader", it.toInt()).apply(); keep { go(4, false) } })
        val st = prefs.getInt("loader", -1)
        var t = 0
        if (st >= 0) {
            val demo = Loader(this).apply { style = st }
            p.col.addView(Ui.card(this, Ui.BLACK, Ui.BLACK).apply { addView(demo, LinearLayout.LayoutParams(MATCH_PARENT, dp(150f))) }, lp(10f))
            onTick = { t = (t + 1) % 130; demo.percent = minOf(t, 100) }
        }
        group(p.col,
            item("close", 0xFF43AA8B, "Free memory", null) { thread { Engine.free(); ui.post { toast("Unloaded") } } },
            item("link", 0xFF5B8DEF, "Download address", null) {
            val f = Ui.field(this, "https://…", Packs.baseUrl(this))
            val wrap = FrameLayout(this).apply { setPadding(dp(22f), dp(10f), dp(22f), 0); addView(f) }
            AlertDialog.Builder(this).setTitle("Where packages come from").setMessage("Files are only accepted when their checksum matches this app.").setView(wrap)
                .setPositiveButton("Save") { _, _ -> f.text.toString().trim().let { if (it.isEmpty() || it.startsWith("https://") || it.startsWith("http://")) Packs.setBaseUrl(this, it.ifEmpty { null }) else toast("Start with https://") }; go(4) }.setNegativeButton("Cancel", null).show()
            },
            item("info", 0xFF8A8A8A, "Credits and licences", null) { AlertDialog.Builder(this).setTitle("Credits").setMessage(Assets.lines(this, "credits.txt").joinToString("\n")).setPositiveButton("OK", null).show() },
            item("trash", 0xFFD62839, "Delete all my voices", null) { ask("Delete all your voices?", "Every cloned voice is removed. This cannot be undone.", "Delete all") { store.voices().filter { !it.builtIn }.forEach { store.delete(it) }; toast("Deleted") } })
        p.col.addView(Ui.text(this, "Made by Ayush", 14f).apply { gravity = Gravity.CENTER }, lp(22f))
        return p.view
    }

    // ---------------------------------------------------------------- debug-build test hook (adb)

    private fun debugHooks(i: Intent) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        i.getStringExtra("voice")?.let { store.activeId = it }
        i.getStringExtra("text")?.let { draft = it; if (Packs.has(this, "core")) go(0, false) }
        if (i.getBooleanExtra("speak", false)) speak()
        i.getStringExtra("game")?.let { id -> ui.postDelayed({ openGames(); com.voicelab.nanotest.games.Library.all.firstOrNull { it.id == id }?.let { playGame(it) } }, 1200) }
    }

    override fun onStop() { stopRecording(false); super.onStop() }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        stopPlayer()
        super.onDestroy()
    }
}
