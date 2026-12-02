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
import android.widget.Switch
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
    private val tabViews = ArrayList<Pair<Icon, TextView>>()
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
        val shell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page = FrameLayout(this)
        tabs = tabBar()
        shell.addView(page, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        shell.addView(tabs, LinearLayout.LayoutParams(MATCH_PARENT, dp(70f)))
        // Android 15+ draws apps edge to edge: keep content clear of the system bars and keyboard.
        if (Build.VERSION.SDK_INT >= 35) shell.setOnApplyWindowInsetsListener { v, ins ->
            val b = ins.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            val bottom = ins.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.ime()).bottom
            v.setPadding(b.left, b.top, b.right, bottom)
            ins
        }
        root.addView(shell)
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
        val over = FrameLayout(this).apply { setBackgroundColor(Ui.WHITE); isClickable = true; contentDescription = "Voice Box, made by Ayush"; addView(box, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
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

    private fun tabBar() = FrameLayout(this).apply {
        setBackgroundColor(Ui.WHITE)
        addView(View(context).apply { setBackgroundColor(Ui.LINE) }, FrameLayout.LayoutParams(MATCH_PARENT, dp(1f)))
        marker = View(context).apply { background = Ui.box(context, Ui.BLACK, Ui.BLACK, 2f) }
        addView(marker, FrameLayout.LayoutParams(dp(28f), dp(3f)))
        val row = LinearLayout(context)
        listOf("studio", "voices", "library", "api", "settings").forEachIndexed { i, k ->
            val ic = Icon(context, k)
            val tx = Ui.text(context, tabNames[i], 11.5f).apply { gravity = Gravity.CENTER }
            tabViews.add(ic to tx)
            row.addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; contentDescription = tabNames[i]
                addView(ic, LinearLayout.LayoutParams(dp(24f), dp(24f)))
                addView(tx, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(3f) })
                setOnClickListener { buzz(it); go(i) }
            }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        addView(row, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) moveMarker(false) }
    }

    private fun moveMarker(animate: Boolean) {
        val w = tabs.width / tabNames.size.toFloat()
        val x = w * tab + w / 2 - dp(14f)
        if (animate && Ease.on) {
            marker.animate().translationX(x).setDuration(380).setInterpolator(Ease.out).start()
            ValueAnimator.ofFloat(1f, 1.9f, 1f).apply { duration = 380; addUpdateListener { marker.scaleX = it.animatedValue as Float } }.start()
        } else marker.translationX = x
    }

    private fun go(i: Int, animate: Boolean = true) {
        val from = tab
        tab = i; sub = false; onTick = null; loader = null; stageText = null
        tabViews.forEachIndexed { k, (ic, tx) -> ic.on = k == i; tx.setTextColor(if (k == i) Ui.BLACK else Ui.GREY) }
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

    private fun open(v: View) { sub = true; onTick = null; tabs.visibility = View.GONE; show(v, 1) }

    @Deprecated("Simple back handling")
    override fun onBackPressed() {
        stopRecording(false)
        if (sub) { if (Packs.has(this, "core") || prefs.getBoolean("skipped", false)) go(tab) else setup() }
        else if (tab != 0) go(0) else @Suppress("DEPRECATION") super.onBackPressed()
    }

    private class Page(val view: ScrollView, val col: LinearLayout)

    private fun page(title: String, note: String = "", back: Boolean = false): Page {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(20f), dp(20f), dp(32f)) }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        if (back) head.addView(icon("back", "Back") { @Suppress("DEPRECATION") onBackPressed() }, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { leftMargin = -dp(14f) })
        head.addView(Ui.title(this, title, 32f))
        col.addView(head)
        if (note.isNotEmpty()) col.addView(Ui.text(this, note, 15f), lp(4f))
        return Page(ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(col) }, col)
    }

    private fun lp(top: Float = 0f, w: Int = MATCH_PARENT, h: Int = WRAP_CONTENT) = LinearLayout.LayoutParams(w, h).apply { topMargin = dp(top) }
    private fun head(s: String) = Ui.text(this, s, 17f, Ui.BLACK, true)

    private fun icon(kind: String, say: String, size: Float = 48f, pad: Float = 12f, ink: Int = Ui.BLACK, tap: (Icon) -> Unit) = Icon(this, kind, ink).apply {
        contentDescription = say; val p = dp(pad); setPadding(p, p, p, p); minimumWidth = dp(size); minimumHeight = dp(size)
        background = Ui.box(context, 0, 0, 30f); isFocusable = true
        setOnClickListener { buzz(it); tap(this) }
    }

    private fun chips(items: List<Pair<String, String>>, selected: String?, pick: (String) -> Unit): HorizontalScrollView = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false; clipToPadding = false
        val row = LinearLayout(context)
        var chosen: View? = null
        for ((id, label) in items) row.addView(Ui.chip(context, label, id == selected).apply { setOnClickListener { buzz(it); pick(id) }; if (id == selected) chosen = this },
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(8f) })
        addView(row)
        post { chosen?.let { scrollTo((it.left - dp(40f)).coerceAtLeast(0), 0) } }
    }

    private fun row(vararg v: View) = LinearLayout(this).apply { v.forEachIndexed { i, x -> addView(x, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (i > 0) leftMargin = dp(10f) }) } }

    /** A list arriving as a list: each row a beat after the one before, capped so long lists do not wait. */
    private fun stagger(v: View, i: Int) {
        if (!Ease.on || i > 9) return
        v.translationY = dp(18f).toFloat(); v.alpha = 0.2f
        v.animate().translationY(0f).alpha(1f).setStartDelay(28L * i).setDuration(340).setInterpolator(Ease.out).start()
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
        addView(SeekBar(context).apply {
            max = (hi - lo) / step; progress = (value - lo) / step; progressTintList = ColorStateList.valueOf(Ui.BLACK); thumbTintList = progressTintList
            progressBackgroundTintList = ColorStateList.valueOf(0xFF9A9A9A.toInt()); minimumHeight = dp(48f); contentDescription = name
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, u: Boolean) { val x = lo + v * step; t.text = show(x); if (u) { set(x); if (v % 4 == 0) buzz(s) } }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) = done()
            })
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = -dp(12f); marginEnd = -dp(12f) })
    }

    private fun toggle(title: String, note: String, on: Boolean, set: (Boolean) -> Unit) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12f), 0, dp(12f))
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(Ui.text(context, title, 16f, Ui.BLACK, true)); addView(Ui.text(context, note, 14f)) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { rightMargin = dp(12f) })
        val s = Switch(context).apply {
            isChecked = on; contentDescription = title; minimumHeight = dp(48f)
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Ui.BLACK, 0xFF9A9A9A.toInt()))
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(0xFF6A6A6A.toInt(), 0xFFC4C4C4.toInt()))
            setOnCheckedChangeListener { b, v -> buzz(b); set(v) }
        }
        addView(s)
        setOnClickListener { s.toggle() }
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
        val p = page("Set up your voices", "The app is small. Choose the parts you want; they download once and then work offline.")
        packList(p.col)
        p.col.addView(Ui.text(this, "Look around first", 16f, Ui.BLACK, true).apply {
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
                        isChecked = k.id in want; contentDescription = k.name; minimumHeight = dp(48f); buttonTintList = ColorStateList.valueOf(Ui.BLACK)
                        setOnCheckedChangeListener { _, on -> if (on) want.add(k.id) else want.remove(k.id); draw() }
                    })
                }.also { stagger(it, i) })
                holder.addView(View(this).apply { setBackgroundColor(Ui.LINE) }, LinearLayout.LayoutParams(MATCH_PARENT, 1))
            }
            if (running) {
                val ld = Loader(this).apply { style = prefs.getInt("loader", 0) }
                val note = Ui.text(this, "Starting", 15f, Ui.WHITE, true).apply { gravity = Gravity.CENTER }
                holder.addView(Ui.card(this, Ui.BLACK, Ui.BLACK).apply {
                    addView(ld, LinearLayout.LayoutParams(MATCH_PARENT, dp(170f))); addView(note, lp(10f))
                    addView(Ui.text(context, "Pause", 16f, Ui.WHITE, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(14f), 0, dp(6f)); setOnClickListener { Packs.stop = true } })
                    setOnClickListener { ld.style = (ld.style + 1) % Loader.STYLES.size; prefs.edit().putInt("loader", ld.style).apply() }
                }, lp(18f))
                if (store.game) holder.addView(Pulse(this, store), lp(14f, h = dp(240f)))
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

    private fun packagesPage() = page("Packages", "Parts of the voice engine on this phone.", true).also { p ->
        ui.post { }
        open(p.view); packList(p.col)
    }

    // ---------------------------------------------------------------- studio

    private fun studio(): View {
        val v = store.active()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(18f), dp(20f), dp(32f)) }
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(Mark(context), LinearLayout.LayoutParams(dp(38f), dp(38f)).apply { rightMargin = dp(12f) })
            addView(Ui.title(context, "Voice Box", 30f))
        })
        val missing = Engine.needs(v).firstOrNull { !Packs.has(this, it) }
        // who is speaking
        col.addView(Ui.card(this, Ui.SOFT, Ui.SOFT).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; Ui.press(this)
            addView(Avatar(context).show(v.name, v.glyph, v.photo), LinearLayout.LayoutParams(dp(56f), dp(56f)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14f), 0, 0, 0)
                addView(Ui.text(context, v.name, 20f, Ui.BLACK, true)); addView(Ui.text(context, v.about, 14f))
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(Ui.text(context, "Change", 15f, Ui.BLACK, true))
            contentDescription = "Voice: ${v.name}. Tap to change."
            setOnClickListener { buzz(it); go(1) }
        }, lp(18f))

        val input = Ui.field(this, if (v.hindi) "यहाँ हिन्दी में लिखें…" else "Write what ${v.name} should say…", draft, 6).apply { textSize = 18f }
        val count = Ui.text(this, "", 13f)
        fun tell() { val n = draft.trim().split(Regex("\\s+")).count { it.isNotEmpty() }; count.text = "$n words · about ${(n / 2.4).toInt()} s of speech" }
        watch(input) { draft = it; tell() }
        tell()
        col.addView(input, lp(14f))
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(count, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(Ui.text(context, "Paste", 15f, Ui.BLACK, true).apply { setPadding(dp(12f), dp(13f), dp(12f), dp(13f)); setOnClickListener {
                val c = getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
                if (c.isNullOrEmpty()) toast("Nothing to paste") else input.text.insert(input.selectionStart.coerceAtLeast(0), c)
            } })
            addView(Ui.text(context, "Clear", 15f, Ui.BLACK, true).apply { setPadding(dp(12f), dp(13f), 0, dp(13f)); setOnClickListener { input.setText("") } })
        })
        if (!v.hindi) {
            col.addView(head("Add a sound"), lp(8f))
            col.addView(chips(Expressions.SOUNDS.map { it to Expressions.label(it) }, null) { t -> input.text.insert(input.selectionStart.coerceAtLeast(0), " $t ") }, lp(8f))
            col.addView(head("Expression"), lp(18f))
            val holder = FrameLayout(this)
            fun draw() { holder.removeAllViews(); holder.addView(chips(listOf("" to "None") + Expressions.DEFAULTS.map { it to Expressions.label(it) }, expression ?: v.expression) { expression = it; draw() }) }
            draw()
            col.addView(holder, lp(8f))
        }
        val stage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(stage, lp(22f))
        val scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(col) }
        var state = -1
        fun draw() {
            val j = job
            val now = if (j != null) 1 else 0
            if (state == now) return
            state = now
            stage.removeAllViews()
            if (j != null) {
                val ld = Loader(this).apply { style = prefs.getInt("loader", 0) }
                val tx = Ui.text(this, j.stage, 16f, Ui.WHITE, true).apply { gravity = Gravity.CENTER }
                val card = Ui.card(this, Ui.BLACK, Ui.BLACK).apply {
                    addView(ld, LinearLayout.LayoutParams(MATCH_PARENT, dp(176f))); addView(tx, lp(10f))
                    addView(LinearLayout(context).apply {
                        gravity = Gravity.CENTER
                        addView(Ui.text(context, "Change style", 15f, 0xFFBDBDBD.toInt(), true).apply { setPadding(dp(16f), dp(14f), dp(16f), dp(4f)); setOnClickListener { buzz(it); ld.style = (ld.style + 1) % Loader.STYLES.size; prefs.edit().putInt("loader", ld.style).apply() } })
                        addView(Ui.text(context, "Cancel", 15f, Ui.WHITE, true).apply { setPadding(dp(16f), dp(14f), dp(16f), dp(4f)); setOnClickListener { j.cancelled = true; tx.text = "Stopping" } })
                    })
                }
                stage.addView(card)
                if (Ease.on) { card.scaleY = 0.32f; card.pivotY = 0f; card.animate().scaleY(1f).setDuration(420).setInterpolator(Ease.out).start() }
                if (store.game) { stage.addView(head("While you wait"), lp(20f)); stage.addView(Pulse(this, store), lp(6f, h = dp(260f))) }
                loader = ld; stageText = tx
                scroll.post { scroll.smoothScrollTo(0, stage.top) }
            } else {
                loader = null; stageText = null
                if (missing != null) {
                    val k = Packs.all(this).first { it.id == missing }
                    stage.addView(Ui.primary(this, "Get ${k.name}, ${mb(k.size)}").apply { setOnClickListener { want.add(missing); packagesPage() } })
                } else stage.addView(Ui.primary(this, "Speak").apply { setOnClickListener { buzz(it); speak() } })
                take?.let { stage.addView(result(it), lp(18f)) }
            }
        }
        draw()
        onTick = {
            draw()
            job?.let { loader?.percent = it.percent; if (!it.cancelled) stageText?.text = it.stage }
        }
        return scroll
    }

    /** The finished recording: player, download, share, and the sound controls. */
    private fun result(t: Store.Take): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bytes = t.file.readBytes()
        val wave = WavePlayer(this).apply { load(bytes) }
        val btn = icon("play", "Play", 56f, 15f, Ui.WHITE) { playToggle(t) }.apply { background = Ui.box(context, Ui.BLACK, Ui.BLACK, 40f) }
        val time = Ui.text(this, "", 13f, Ui.BLACK)
        box.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(btn, LinearLayout.LayoutParams(dp(56f), dp(56f)))
            addView(wave, LinearLayout.LayoutParams(0, dp(56f), 1f).apply { leftMargin = dp(14f) })
        })
        box.addView(time, lp(6f))
        wave.onSeek = { f -> if (playing != t.file.path) playToggle(t); player?.let { it.seekTo((it.duration * f).toInt()) } }
        val old = onTick
        fun clock(ms: Int) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
        box.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            val r = object : Runnable { override fun run() {
                val p = player
                if (p != null && playing == t.file.path) { try { wave.position = p.currentPosition / p.duration.coerceAtLeast(1).toFloat(); btn.set(if (p.isPlaying) "pause" else "play"); time.text = "${clock(p.currentPosition)} / ${clock(p.duration)}" } catch (_: IllegalStateException) { } }
                else { btn.set("play"); time.text = "${t.voice} · ${clock((t.seconds * 1000).toInt())}" }
                box.postDelayed(this, 60)
            } }
            override fun onViewAttachedToWindow(v: View) { r.run() }
            override fun onViewDetachedFromWindow(v: View) { box.removeCallbacks(r) }
        })
        onTick = old
        box.addView(Ui.primary(this, "Download").apply { setOnClickListener { buzz(it); download(t) } }, lp(12f))
        box.addView(row(Ui.secondary(this, "Share").apply { setOnClickListener { share(t) } }, Ui.secondary(this, "Sound").apply { setOnClickListener { buzz(it); soundPage(t) } }), lp(10f))
        if (takeNote.isNotEmpty()) box.addView(Ui.text(this, takeNote, 13f), lp(10f))
        return box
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
                val t0 = System.nanoTime()
                val raw = Engine.speak(applicationContext, store, v, text, expr, j)
                val wav = Engine.wav(Engine.finish(applicationContext, raw, store.tone, j))
                val t = store.addTake(wav, raw, v.name, text)
                val secs = (System.nanoTime() - t0) / 1e9
                ui.post {
                    take = t
                    takeNote = "%.1f s of speech made in %.0f s. ".format(t.seconds, secs) + when {
                        v.hindi || !store.check || !Packs.has(this, "check") -> ""
                        j.unsure == 0 -> "Every word checked."
                        else -> "${j.unsure} part(s) may have a wrong word; names and unusual words can be misheard."
                    }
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
            val fd = assets.openFd("previews/${v.id}.ogg")
            player = MediaPlayer().apply { setDataSource(fd.fileDescriptor, fd.startOffset, fd.length); prepare(); start(); setOnCompletionListener { stopPlayer() } }
            fd.close()
            playing = "preview:${v.id}"
        } catch (e: Exception) { toast("No preview for this voice") }
    }

    private fun fileName(t: Store.Take) = "VoiceBox ${t.voice} ${java.text.SimpleDateFormat("yyyy-MM-dd HH-mm-ss", java.util.Locale.US).format(java.util.Date(t.file.nameWithoutExtension.toLongOrNull() ?: 0))}.wav".replace(Regex("[\\\\/:*?\"<>|]"), "_")

    private var saving: Store.Take? = null

    private fun download(t: Store.Take) {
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
        val p = page("Sound", if (t != null) "Change how this recording sounds, then listen. New speech uses the same settings." else "How every new recording sounds.", true)
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p.col.addView(holder, lp(12f))
        fun draw() {
            holder.removeAllViews()
            val tn = store.tone
            holder.addView(chips(Tone.PRESETS.map { it.first to it.first }, Tone.PRESETS.firstOrNull { it.second == tn }?.first) { n -> store.tone = Tone.PRESETS.first { it.first == n }.second; draw() }, lp(6f))
            fun add(v: View) = holder.addView(v, lp(16f))
            add(slider("Noise removal", 0, 100, 5, tn.noise, { if (it == 0) "Off" else "$it%" }) { store.tone = store.tone.copy(noise = it) })
            add(slider("Clarity", 0, 100, 5, tn.clarity, { "$it%" }) { store.tone = store.tone.copy(clarity = it) })
            add(slider("Bass", -100, 100, 10, tn.bass, { if (it > 0) "+$it" else "$it" }) { store.tone = store.tone.copy(bass = it) })
            add(slider("Brightness", -100, 100, 10, tn.bright, { if (it > 0) "+$it" else "$it" }) { store.tone = store.tone.copy(bright = it) })
            add(slider("Speed", 60, 160, 5, tn.speed, { "%.2f×".format(it / 100.0) }) { store.tone = store.tone.copy(speed = it) })
            add(slider("Loudness", -28, -10, 1, tn.loudness, { "$it LUFS" }) { store.tone = store.tone.copy(loudness = it) })
            holder.addView(Ui.text(this, "Noise removal at 70% measured cleanest without touching the voice. Very high values can thin it.", 13f), lp(8f))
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
                            ui.post { stopPlayer(); take = t; playToggle(t) }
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
        p.col.addView(Ui.primary(this, "Add your own voice").apply { setOnClickListener { buzz(it); open(addVoicePage()) } }, lp(14f))
        val search = Ui.field(this, "Search by name or accent", query)
        p.col.addView(search, lp(12f))
        val chipBox = FrameLayout(this)
        p.col.addView(chipBox, lp(12f))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p.col.addView(list, lp(8f))
        fun draw(animate: Boolean) {
            val vs = store.voices()
            val groups = listOf("All", "Favourites") + vs.map { it.group }.distinct()
            chipBox.removeAllViews()
            chipBox.addView(chips(groups.map { it to it }, filter) { filter = it; draw(true) })
            list.removeAllViews()
            val active = store.active().id
            val shown = vs.filter { (filter == "All" || (filter == "Favourites" && it.fav) || it.group == filter) && (query.isBlank() || "${it.name} ${it.about} ${it.group}".contains(query.trim(), true)) }
            if (shown.isEmpty()) list.addView(Ui.text(this, if (filter == "Favourites") "No favourites yet. Tap the star on a voice." else "No voice matches. Try another word.", 15f), lp(20f))
            for ((i, v) in shown.withIndex()) list.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10f), dp(8f), 0, dp(8f))
                background = Ui.box(context, if (v.id == active) Ui.SOFT else Ui.WHITE, if (v.id == active) Ui.SOFT else Ui.WHITE)
                addView(Avatar(context).show(v.name, v.glyph, v.photo).apply { selectedRing = v.id == active }, LinearLayout.LayoutParams(dp(50f), dp(50f)))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(14f), 0, 0, 0)
                    addView(Ui.text(context, v.name, 17f, Ui.BLACK, true)); addView(Ui.text(context, v.about, 13.5f))
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                if (v.builtIn) addView(icon("play", "Hear ${v.name}", 46f, 12f) { if (playing == "preview:${v.id}") stopPlayer() else preview(v) }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
                addView(icon("star", "Favourite ${v.name}", 46f, 12f) { store.toggleFav(v.id); it.on = !it.on }.apply { on = v.fav }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
                addView(icon("edit", "Edit ${v.name}", 46f, 12f) { open(editPage(v)) }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
                contentDescription = "${v.name}, ${v.about}"
                setOnClickListener { buzz(it); stopPlayer(); store.activeId = v.id; expression = null; go(0) }
            }.also { if (animate) stagger(it, i) }, lp(4f))
        }
        watch(search) { query = it; draw(false) }
        draw(true)
        return p.view
    }

    private var photoFor: String? = null
    private var photoDone: (() -> Unit)? = null

    private fun editPage(v: Voice): View {
        val p = page("Edit voice", back = true)
        var glyph = v.glyph
        var expr = v.expression
        val name = Ui.field(this, "Voice name", v.name)
        val about = Ui.field(this, "Short description", v.about)
        val av = Avatar(this).show(v.name, glyph, v.photo)
        fun redraw() { av.show(name.text.toString(), glyph, store.photoFile(v.id).takeIf { it.exists() }); if (Ease.on) { av.scaleX = 0.86f; av.scaleY = 0.86f; av.animate().scaleX(1f).scaleY(1f).setDuration(360).setInterpolator(Ease.out).start() } }
        p.col.addView(av, LinearLayout.LayoutParams(dp(104f), dp(104f)).apply { topMargin = dp(10f); gravity = Gravity.CENTER_HORIZONTAL })
        p.col.addView(row(Ui.secondary(this, "Choose photo").apply { setOnClickListener { photoFor = v.id; photoDone = { redraw() }; pick("image/*", 2) } },
            Ui.secondary(this, "Remove photo").apply { setOnClickListener { store.photoFile(v.id).delete(); redraw() } }), lp(16f))
        p.col.addView(head("Or pick a symbol"), lp(20f))
        val symbols = FrameLayout(this)
        fun symbolRow() { symbols.removeAllViews(); symbols.addView(chips(listOf("" to "Initial") + listOf("★", "♪", "☾", "✦", "●", "▲", "◆", "♛", "✿", "∞").map { it to it }, glyph) { glyph = it; redraw(); symbolRow() }) }
        symbolRow()
        p.col.addView(symbols, lp(8f))
        p.col.addView(head("Name"), lp(20f)); p.col.addView(name, lp(8f))
        p.col.addView(head("Description"), lp(18f)); p.col.addView(about, lp(8f))
        if (!v.hindi) {
            p.col.addView(head("Default expression"), lp(18f))
            p.col.addView(Ui.text(this, "Used every time this voice speaks, unless you choose another in Studio. Moods are subtle; sounds open the speech.", 14f), lp(2f))
            val moods = FrameLayout(this)
            fun moodRow() { moods.removeAllViews(); moods.addView(chips(listOf("" to "None") + Expressions.DEFAULTS.map { it to Expressions.label(it) }, expr) { expr = it; moodRow() }) }
            moodRow()
            p.col.addView(moods, lp(8f))
        }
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
        val p = page("Add your voice", "Use 10 to 20 seconds of one person speaking. Background noise is cleaned for you, but a quiet room is best.", true)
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
            setTextColor(Ui.BLACK); buttonTintList = ColorStateList.valueOf(Ui.BLACK); isChecked = consent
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
        p.col.addView(Ui.text(this, "The sample stays on this phone.", 14f), lp(12f))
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
        val ld = Loader(this).apply { style = prefs.getInt("loader", 0) }
        val tx = Ui.text(this, j.stage, 16f, Ui.WHITE, true).apply { gravity = Gravity.CENTER }
        val p = page("Learning $name", "Keep the app open.")
        p.col.addView(Ui.card(this, Ui.BLACK, Ui.BLACK).apply { addView(ld, LinearLayout.LayoutParams(MATCH_PARENT, dp(190f))); addView(tx, lp(10f)) }, lp(18f))
        if (store.game) p.col.addView(Pulse(this, store), lp(20f, h = dp(280f)))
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
        val p = page("Library", "Your last 30 recordings.")
        val list = store.history()
        if (list.isEmpty()) {
            p.col.addView(Ui.text(this, "Nothing here yet. What you make in Studio is kept here.", 16f), lp(20f))
            p.col.addView(Ui.primary(this, "Go to Studio").apply { setOnClickListener { go(0) } }, lp(18f))
        }
        for ((i, t) in list.withIndex()) p.col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(14f), 0, dp(6f))
            addView(Ui.text(context, t.text, 16f, Ui.BLACK).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(Ui.text(context, "${t.voice} · ${"%.0f".format(t.seconds)} s", 14f), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(icon("play", "Play", 46f, 12f) { ic -> playToggle(t); ic.set(if (player?.isPlaying == true && playing == t.file.path) "pause" else "play"); player?.setOnCompletionListener { ic.set("play") } }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
                addView(icon("download", "Download", 46f, 12f) { download(t) }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
                addView(icon("share", "Share", 46f, 12f) { share(t) }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
                addView(icon("trash", "Delete", 46f, 12f) { ask("Delete this recording?", "It is removed from the app. Copies you downloaded stay.", "Delete") { stopPlayer(); store.deleteTake(t); if (take?.file == t.file) take = null; go(2) } }, LinearLayout.LayoutParams(dp(46f), dp(48f)))
            })
            addView(View(context).apply { setBackgroundColor(Ui.LINE) }, lp(6f, h = 1))
        }.also { stagger(it, i) })
        return p.view
    }

    // ---------------------------------------------------------------- API

    private fun apiPage(): View {
        val p = page("API", "Let your computers, phones and AI agents speak with these voices, several at once.")
        val on = ApiService.running
        val ink = if (on) Ui.WHITE else Ui.BLACK
        val ips = ApiService.addresses()
        val live = Ui.text(this, "", 14f, if (on) 0xFFC8C8C8.toInt() else Ui.GREY)
        p.col.addView(Ui.card(this, if (on) Ui.BLACK else Ui.SOFT, if (on) Ui.BLACK else Ui.SOFT).apply {
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(Ui.text(context, if (on) "API is on" else "API is off", 20f, ink, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(Switch(context).apply {
                    isChecked = on; contentDescription = "Turn the API on or off"; minimumHeight = dp(48f)
                    thumbTintList = ColorStateList.valueOf(if (on) Ui.WHITE else Ui.BLACK); trackTintList = ColorStateList.valueOf(0xFF8A8A8A.toInt())
                    setOnCheckedChangeListener { _, v ->
                        val i = Intent(context, ApiService::class.java)
                        if (v) { if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 8); startForegroundService(i) } else stopService(i)
                        ui.postDelayed({ if (tab == 3 && !sub) go(3) }, 500)
                    }
                })
            })
            if (on) for (ip in ips.ifEmpty { listOf("") }) addView(Ui.text(context, if (ip.isEmpty()) "Connect to Wi-Fi or turn on the hotspot to get an address." else "http://$ip:${ApiService.PORT}", 17f, ink, true).apply { setTextIsSelectable(true) }, lp(6f))
            else addView(Ui.text(context, ApiService.error ?: "Turn it on, then create a key for each device.", 15f, ink), lp(4f))
            addView(live, lp(6f))
        }, lp(16f))
        onTick = { live.text = if (on) "${ApiService.served} made · ${ApiService.waiting.get()} in line" else "" }
        p.col.addView(head("Keys"), lp(26f))
        val list = keys.list()
        if (list.isEmpty()) p.col.addView(Ui.text(this, "No keys yet. Make one per device, so you can revoke one without touching the others.", 15f), lp(4f))
        for (k in list) p.col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(Ui.text(context, k.name, 16f, Ui.BLACK, true)); addView(Ui.text(context, k.hint, 14f)) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(Ui.text(context, "Revoke", 15f, Ui.BLACK, true).apply { setPadding(dp(14f), dp(14f), 0, dp(14f)); setOnClickListener { ask("Revoke ${k.name}?", "Anything using this key stops working.", "Revoke") { keys.revoke(k.id); go(3) } } })
        }, lp(8f))
        p.col.addView(Ui.primary(this, "Create a key").apply { setOnClickListener { newKey() } }, lp(14f))
        p.col.addView(head("On another device"), lp(28f))
        val base = "http://${ips.firstOrNull() ?: "PHONE-IP"}:${ApiService.PORT}"
        p.col.addView(Ui.text(this, "Open $base in any browser to try it. For code and AI agents:", 15f), lp(4f))
        val sample = "curl $base/v1/speech \\\n  -H \"Authorization: Bearer YOUR_KEY\" \\\n  -d '{\"text\":\"Hello\",\"voice\":\"${store.active().id}\"}' \\\n  -o hello.wav"
        p.col.addView(Ui.card(this, Ui.SOFT, Ui.SOFT).apply { addView(TextView(context).apply { text = sample; typeface = android.graphics.Typeface.MONOSPACE; textSize = 12.5f; setTextColor(Ui.BLACK); setTextIsSelectable(true) }) }, lp(10f))
        p.col.addView(row(Ui.secondary(this, "Copy example").apply { setOnClickListener { copy(sample, false) } }, Ui.secondary(this, "Copy address").apply { setOnClickListener { copy(base, false) } }), lp(10f))
        p.col.addView(Ui.text(this, "POST /v1/jobs returns at once with an id; GET /v1/jobs/ID gives the percent, and /v1/jobs/ID/audio the result. Tools made for the OpenAI speech API can use $base/v1 with response_format wav.\n\n" +
            "Requests wait in line, up to ${ApiService.MAX_WAITING} at once. Devices must be on the same Wi-Fi, on this phone's hotspot, or on the same private VPN. The connection is not encrypted, so use networks you trust.", 14f), lp(14f))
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

    private fun settingsPage(): View {
        val p = page("Settings")
        fun link(title: String, note: String, run: () -> Unit) = p.col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(14f), 0, dp(14f)); background = Ui.box(context, Ui.WHITE, Ui.WHITE, 8f)
            addView(Ui.text(context, title, 17f, Ui.BLACK, true)); addView(Ui.text(context, note, 14f))
            setOnClickListener { buzz(it); run() }
        })
        link("Sound", "Noise, clarity, bass, brightness, speed, loudness") { soundPage(null) }
        link("Packages", Packs.all(this).count { Packs.installed(this, it) }.toString() + " of ${Packs.all(this).size} installed") { packagesPage() }
        p.col.addView(head("Speaking"), lp(18f))
        p.col.addView(chips(listOf("0" to "Steady", "1" to "Expressive"), store.mode.toString()) { store.mode = it.toInt(); go(4) }, lp(8f))
        p.col.addView(slider("Pause between sentences", 0, 800, 50, store.pauseMs, { "$it ms" }) { store.pauseMs = it }, lp(16f))
        p.col.addView(toggle("Check every word", "Listens back and redoes lines with wrong or missing words", store.check) { store.check = it })
        p.col.addView(toggle("Play when ready", "Starts playing as soon as speech is made", store.autoplay) { store.autoplay = it })
        p.col.addView(head("Feel"), lp(18f))
        p.col.addView(Ui.text(this, "Loading style", 15f, Ui.BLACK), lp(6f))
        val demo = Loader(this).apply { style = prefs.getInt("loader", 0) }
        p.col.addView(chips(Loader.STYLES.mapIndexed { i, s -> "$i" to s }, "${demo.style}") { prefs.edit().putInt("loader", it.toInt()).apply(); go(4) }, lp(6f))
        p.col.addView(Ui.card(this, Ui.BLACK, Ui.BLACK).apply { addView(demo, LinearLayout.LayoutParams(MATCH_PARENT, dp(150f))) }, lp(10f))
        var t = 0
        onTick = { t = (t + 1) % 130; demo.percent = minOf(t, 100) }
        p.col.addView(toggle("Game while waiting", "Pulse: tap when the ring meets the circle", store.game) { store.game = it })
        p.col.addView(toggle("Vibration", "Small taps on buttons", store.haptics) { store.haptics = it })
        p.col.addView(head("More"), lp(18f))
        link("Free memory", "Unloads the voice engine until you speak again") { thread { Engine.free(); ui.post { toast("Unloaded") } } }
        link("Download address", Packs.baseUrl(this).ifEmpty { "Not set" }) {
            val f = Ui.field(this, "https://…", Packs.baseUrl(this))
            val wrap = FrameLayout(this).apply { setPadding(dp(22f), dp(10f), dp(22f), 0); addView(f) }
            AlertDialog.Builder(this).setTitle("Where packages come from").setMessage("Files are only accepted when their checksum matches this app.").setView(wrap)
                .setPositiveButton("Save") { _, _ -> f.text.toString().trim().let { if (it.isEmpty() || it.startsWith("https://") || it.startsWith("http://")) Packs.setBaseUrl(this, it.ifEmpty { null }) else toast("Start with https://") }; go(4) }.setNegativeButton("Cancel", null).show()
        }
        link("Delete all my voices", "Removes every cloned voice from this phone") { ask("Delete all your voices?", "Every cloned voice is removed. This cannot be undone.", "Delete all") { store.voices().filter { !it.builtIn }.forEach { store.delete(it) }; toast("Deleted") } }
        link("Credits and licences", "Models, voices and fonts") { AlertDialog.Builder(this).setTitle("Credits").setMessage(Assets.lines(this, "credits.txt").joinToString("\n")).setPositiveButton("OK", null).show() }
        p.col.addView(Ui.text(this, "Speech is made on this phone. Your text and samples are not sent to any server. Made by Ayush.", 14f), lp(18f))
        return p.view
    }

    // ---------------------------------------------------------------- debug-build test hook (adb)

    private fun debugHooks(i: Intent) {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        i.getStringExtra("voice")?.let { store.activeId = it }
        i.getStringExtra("text")?.let { draft = it; if (Packs.has(this, "core")) go(0, false) }
        if (i.getBooleanExtra("speak", false)) speak()
    }

    override fun onStop() { stopRecording(false); super.onStop() }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        stopPlayer()
        super.onDestroy()
    }
}
