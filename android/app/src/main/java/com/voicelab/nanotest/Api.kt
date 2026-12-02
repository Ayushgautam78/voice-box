package com.voicelab.nanotest

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom

/** API keys: only a SHA-256 of each key is stored, so a key can be shown once and never again. */
class Keys(ctx: Context) {
    class Key(val id: String, val name: String, val hint: String, val hash: String)
    private val prefs = ctx.getSharedPreferences("keys", Context.MODE_PRIVATE)

    fun list(): List<Key> = JSONArray(prefs.getString("keys", "[]")).let { a ->
        (0 until a.length()).map { a.getJSONObject(it) }.map { Key(it.getString("id"), it.getString("name"), it.getString("hint"), it.getString("hash")) }
    }

    private fun save(l: List<Key>) = prefs.edit().putString("keys", JSONArray(l.map {
        JSONObject().put("id", it.id).put("name", it.name).put("hint", it.hint).put("hash", it.hash)
    }).toString()).apply()

    fun create(name: String): String {
        val raw = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val key = "vb_$raw"
        save(list() + Key(raw.take(8), name, "vb_…" + key.takeLast(4), hash(key)))
        return key
    }

    fun revoke(id: String) = save(list().filter { it.id != id })

    /** The id of the key, or null when it is not one of ours. */
    fun owner(key: String): String? {
        val h = hash(key).toByteArray()
        var found: String? = null
        for (k in list()) if (MessageDigest.isEqual(k.hash.toByteArray(), h)) found = k.id
        return found
    }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}

/** A request the parser refused; [code] is the HTTP status to answer with. */
class HttpError(val code: Int, msg: String) : Exception(msg)

/** Minimal HTTP/1.1 request reading, kept free of Android classes so it is unit-tested on the JVM. */
object Http {
    class Request(val method: String, val path: String, val headers: Map<String, String>, val body: String)

    private const val MAX_HEAD = 16_384
    private const val MAX_BODY = 65_536

    fun read(input: InputStream): Request {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val c = input.read()
            if (c < 0) throw HttpError(400, "Incomplete request")
            head.append(c.toChar())
            if (head.length > MAX_HEAD) throw HttpError(431, "Headers too large")
        }
        val lines = head.trimEnd().split("\r\n")
        val first = lines[0].split(" ")
        if (first.size != 3 || !first[2].startsWith("HTTP/1.")) throw HttpError(400, "Bad request line")
        val headers = lines.drop(1).filter { it.contains(':') }
            .associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
        if (headers.containsKey("transfer-encoding")) throw HttpError(411, "Send a Content-Length")
        val n = headers["content-length"]?.let { it.toIntOrNull() ?: throw HttpError(400, "Bad Content-Length") } ?: 0
        if (n < 0) throw HttpError(400, "Bad Content-Length")
        if (n > MAX_BODY) throw HttpError(413, "Body larger than 64 KB")
        val body = ByteArray(n)
        var at = 0
        while (at < n) {
            val r = input.read(body, at, n - at)
            if (r < 0) throw HttpError(400, "Incomplete body")
            at += r
        }
        return Request(first[0], first[1].substringBefore('?'), headers, String(body, Charsets.UTF_8))
    }

    /** "Authorization: Bearer vb_…" or "x-api-key: vb_…" */
    fun key(r: Request): String? = r.headers["x-api-key"]
        ?: r.headers["authorization"]?.takeIf { it.startsWith("Bearer ", true) }?.substring(7)?.trim()
}
