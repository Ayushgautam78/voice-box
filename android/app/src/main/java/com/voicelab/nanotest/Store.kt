package com.voicelab.nanotest

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A voice: built-in ones live in the APK, cloned ones in private storage. Edits are kept in meta/<id>.json for both. */
class Voice(val id: String, val builtIn: Boolean, val hindi: Boolean, val name: String, val about: String,
            val expression: String, val glyph: String, val photo: Any?, val group: String, val fav: Boolean, val color: Int)

class Store(private val ctx: Context) {
    private val clones = File(ctx.filesDir, "profiles") // same folder as earlier versions, so voices cloned there still work
    private val meta = File(ctx.filesDir, "meta").apply { mkdirs() }
    private val prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private fun int(k: String, d: Int) = prefs.getInt(k, d)
    private fun put(k: String, v: Int) = prefs.edit().putInt(k, v).apply()
    private fun flag(k: String) = prefs.getBoolean(k, true)
    private fun put(k: String, v: Boolean) = prefs.edit().putBoolean(k, v).apply()

    /** 0 = steady, 1 = expressive */
    var mode: Int get() = int("mode", 0); set(v) = put("mode", v)
    /** Talk instead of read, with the larger engine. */
    var natural: Boolean get() = prefs.getBoolean("natural", false); set(v) = put("natural", v)
    var calm: Int get() = int("calm", 40); set(v) = put("calm", v)
    var pauseMs: Int get() = int("pause", 180); set(v) = put("pause", v)
    var check: Boolean get() = flag("check"); set(v) = put("check", v)
    var autoplay: Boolean get() = flag("autoplay"); set(v) = put("autoplay", v)
    var haptics: Boolean get() = flag("haptics"); set(v) = put("haptics", v)
    fun best(id: String) = int("best_$id", 0)
    fun best(id: String, n: Int) = put("best_$id", n)
    var bestGoals: Int get() = int("best_goals", 0); set(v) = put("best_goals", v)
    var activeId: String get() = prefs.getString("active", "aarav")!!; set(v) = prefs.edit().putString("active", v).apply()
    var tone: Tone
        get() = Tone(int("t_noise", 70), int("t_clarity", 35), int("t_bass", 0), int("t_bright", 20), int("t_speed", 100), int("t_loud", -16))
        set(t) { put("t_noise", t.noise); put("t_clarity", t.clarity); put("t_bass", t.bass); put("t_bright", t.bright); put("t_speed", t.speed); put("t_loud", t.loudness) }

    private val builtIns: List<JSONObject> by lazy { Assets.lines(ctx, "voices/index.jsonl").filter { it.isNotBlank() }.map { JSONObject(it) } }

    private fun edits(id: String) = File(meta, "$id.json").takeIf { it.exists() }?.let { try { JSONObject(it.readText()) } catch (e: Exception) { null } } ?: JSONObject()

    private fun make(id: String, builtIn: Boolean, d: JSONObject): Voice {
        val e = edits(id)
        fun s(k: String, def: String) = if (e.has(k)) e.getString(k) else d.optString(k, def)
        return Voice(id, builtIn, d.optBoolean("hindi"), s("name", id), s("about", if (builtIn) "" else "Cloned voice"), s("expression", ""), s("glyph", ""),
            File(meta, "$id.jpg").takeIf { it.exists() } ?: "avatars/$id.webp".takeIf { builtIn }, if (builtIn) d.optString("group", "World") else "Yours", id in favs(),
            d.optString("color").takeIf { it.isNotEmpty() }?.let { android.graphics.Color.parseColor(it) } ?: Tint.of(id))
    }

    private fun favs(): Set<String> = prefs.getStringSet("favs", emptySet())!!
    fun toggleFav(id: String) = prefs.edit().putStringSet("favs", favs().let { if (id in it) it - id else it + id }).apply()

    fun voices(): List<Voice> =
        (clones.listFiles()?.filter { File(it, "shapes.txt").exists() }?.sortedByDescending { it.lastModified() } ?: emptyList())
            .map { make(it.name, false, JSONObject().put("name", it.name)) } + builtIns.map { make(it.getString("id"), true, it) }

    fun active(): Voice = voices().let { vs -> vs.firstOrNull { it.id == activeId } ?: vs.first { it.builtIn } }

    fun edit(id: String, name: String, about: String, expression: String, glyph: String) =
        File(meta, "$id.json").writeText(JSONObject().put("name", name).put("about", about).put("expression", expression).put("glyph", glyph).toString())

    fun photoFile(id: String) = File(meta, "$id.jpg")
    fun newId() = "voice_" + System.currentTimeMillis()
    fun dir(id: String) = File(clones, id)

    fun delete(v: Voice) {
        File(meta, "${v.id}.json").delete(); photoFile(v.id).delete()
        if (!v.builtIn) { dir(v.id).deleteRecursively(); if (activeId == v.id) activeId = "aarav" }
    }

    /** Voices cloned before the Natural engine existed kept only what the first engine needs. */
    fun canTalk(v: Voice) = !v.hindi && (v.builtIn || File(dir(v.id), "t3_tokens.i64").exists())

    fun asset(v: Voice) = Assets.bytes(ctx, "voices/${v.id}/voice.bin")

    // ---- the last recordings, newest first
    class Take(val file: File, val voice: String, val text: String, val seconds: Double)
    private val takes = File(ctx.filesDir, "takes").apply { mkdirs() }

    fun history(): List<Take> = (takes.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray()).sortedByDescending { it.name }.mapNotNull {
        try { val j = JSONObject(it.readText()); Take(File(takes, it.name.removeSuffix(".json") + ".wav"), j.getString("voice"), j.getString("text"), j.getDouble("seconds")) }
        catch (e: Exception) { null }
    }.filter { it.file.exists() }

    fun addTake(wav: ByteArray, raw: Raw, voice: String, text: String): Take {
        val id = System.currentTimeMillis().toString()
        val t = Take(File(takes, "$id.wav"), voice, text, (wav.size - 44) / 48000.0)
        t.file.writeBytes(wav)
        rawFile(t).writeBytes(ByteBuffer.allocate(raw.pcm.size * 4).order(ByteOrder.LITTLE_ENDIAN).also { b -> raw.pcm.forEach { b.putFloat(it) } }.array())
        File(takes, "$id.json").writeText(JSONObject().put("voice", voice).put("text", text.take(400)).put("seconds", t.seconds).put("keep", raw.keep.joinToString(" ") { "${it.first}-${it.last}" }).toString())
        val all = history()
        all.drop(30).forEach { deleteTake(it) } // keeps storage small
        all.drop(3).forEach { rawFile(it).delete() } // the untouched sound is only needed to re-tune recent ones
        return t
    }

    private fun rawFile(t: Take) = File(t.file.path.removeSuffix(".wav") + ".raw")
    fun raw(t: Take): Raw? = rawFile(t).takeIf { it.exists() }?.readBytes()?.let { b ->
        val keep = try { JSONObject(File(t.file.path.removeSuffix(".wav") + ".json").readText()).optString("keep") } catch (e: Exception) { "" }
        Raw(ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().let { f -> FloatArray(f.remaining()).also { f.get(it) } },
            keep.split(" ").filter { it.contains('-') }.map { it.substringBefore('-').toInt()..it.substringAfter('-').toInt() })
    }
    fun deleteTake(t: Take) { t.file.delete(); rawFile(t).delete(); File(t.file.path.removeSuffix(".wav") + ".json").delete() }
}
