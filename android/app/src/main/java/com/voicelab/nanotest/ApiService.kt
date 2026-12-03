package com.voicelab.nanotest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Speech for other devices on the network. Every caller shares one engine through a first-come queue. */
class ApiService : Service() {
    companion object {
        const val PORT = 8808
        const val MAX_WAITING = 12
        @Volatile var running = false
        @Volatile var served = 0
        @Volatile var error: String? = null
        val waiting = AtomicInteger()

        /** Every address another device could reach this phone on: Wi-Fi, hotspot, or a private VPN such as Tailscale. */
        fun addresses(): List<String> = try {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .sortedBy { n -> listOf("wlan", "ap", "swlan", "eth", "tun").indexOfFirst { n.name.startsWith(it) }.let { if (it < 0) 9 else it } }
                .flatMap { it.inetAddresses.toList() }.filterIsInstance<Inet4Address>()
                .filter { it.isSiteLocalAddress || (it.address[0].toInt() and 255 == 100 && it.address[1].toInt() and 255 in 64..127) }
                .mapNotNull { it.hostAddress }.distinct()
        } catch (e: Exception) { emptyList() }
    }

    private class Work(val job: Job, val owner: String) {
        @Volatile var wav: ByteArray? = null
        @Volatile var error: String? = null
        @Volatile var code = 500
        @Volatile var doneAt = 0L
        val done get() = doneAt > 0
    }

    private val works = ConcurrentHashMap<String, Work>()
    private var server: ServerSocket? = null
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var nsd: NsdManager.RegistrationListener? = null
    private val pool = ThreadPoolExecutor(2, 40, 30, TimeUnit.SECONDS, SynchronousQueue())

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("api", "Local API", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "api").setSmallIcon(R.drawable.ic_wave).setContentTitle("Voice Box API is on")
            .setContentText("Other devices on your network can use it with a key").setContentIntent(open).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
        if (server != null) return START_STICKY
        try {
            server = ServerSocket(PORT, 64)
            running = true; error = null
            wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "voicebox:api").apply { acquire(12 * 3600_000L) }
            @Suppress("DEPRECATION") // the replacement mode only works while the screen is on
            wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "voicebox:api").apply { acquire() }
            announce()
            thread { accept(server!!) }
        } catch (e: Exception) {
            error = "Port $PORT is busy. Close the other app using it and try again."
            stopSelf()
        }
        return START_STICKY
    }

    /** Lets other devices find the phone by name when its address changes. */
    private fun announce() {
        val l = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(s: NsdServiceInfo?, e: Int) {}
            override fun onUnregistrationFailed(s: NsdServiceInfo?, e: Int) {}
            override fun onServiceRegistered(s: NsdServiceInfo?) {}
            override fun onServiceUnregistered(s: NsdServiceInfo?) {}
        }
        try {
            getSystemService(NsdManager::class.java).registerService(NsdServiceInfo().apply { serviceName = "Voice Box"; serviceType = "_http._tcp"; port = PORT }, NsdManager.PROTOCOL_DNS_SD, l)
            nsd = l
        } catch (_: Exception) { } // discovery is a convenience; the address still works
    }

    private fun accept(s: ServerSocket) {
        while (!s.isClosed) {
            val c = try { s.accept() } catch (e: Exception) { break }
            try { pool.execute { c.use { try { handle(it) } catch (_: Exception) { } } } }
            catch (e: Exception) { try { c.use { json(it, 503, JSONObject().put("error", "Too many connections")) } } catch (_: Exception) { } }
        }
    }

    private fun handle(c: Socket) {
        c.soTimeout = 20_000
        c.tcpNoDelay = true
        c.keepAlive = true
        try {
            val r = Http.read(BufferedInputStream(c.getInputStream()))
            if (r.method == "OPTIONS") return send(c, 204, "text/plain", ByteArray(0))
            if (r.method == "GET" && r.path == "/") return send(c, 200, "text/html; charset=utf-8", Assets.bytes(this, "console.html"))
            if (r.method == "GET" && r.path == "/v1/health") return json(c, 200, JSONObject().put("status", "ok").put("app", "Voice Box").put("waiting", waiting.get()))
            val keys = Keys(this)
            val who = Http.key(r)?.let { keys.owner(it) } ?: throw HttpError(401, "Missing or wrong API key")
            val store = Store(this)
            when {
                r.path == "/v1/voices" && r.method == "GET" -> json(c, 200, JSONObject().put("voices", JSONArray(store.voices().map {
                    JSONObject().put("id", it.id).put("name", it.name).put("about", it.about).put("language", if (it.hindi) "hi" else "en").put("built_in", it.builtIn).put("expression", it.expression)
                })))
                r.path == "/v1/expressions" && r.method == "GET" -> { Expressions.load(this); json(c, 200, JSONObject().put("expressions", JSONObject().apply { for ((g, l) in Expressions.groups) put(g, JSONArray(l.map { it.name })) }).put("names", JSONArray(Expressions.known()))) }
                r.path == "/v1/models" && r.method == "GET" -> json(c, 200, JSONObject().put("object", "list").put("data", JSONArray().put(JSONObject().put("id", "voicebox").put("object", "model"))))
                (r.path == "/v1/speech" || r.path == "/v1/audio/speech") && r.method == "POST" -> {
                    val w = enqueue(r, store, who)
                    while (!w.done) Thread.sleep(40)
                    works.remove(w.job.id)
                    w.wav?.let { send(c, 200, "audio/wav", it) } ?: throw HttpError(w.code, w.error ?: "Failed")
                }
                r.path == "/v1/jobs" && r.method == "POST" -> json(c, 202, state(enqueue(r, store, who)))
                r.path.startsWith("/v1/jobs/") -> jobs(c, r, who)
                r.path in listOf("/v1/speech", "/v1/audio/speech", "/v1/voices", "/v1/jobs", "/v1/models") -> throw HttpError(405, "Method not allowed")
                else -> throw HttpError(404, "Not found. Use GET /v1/voices, POST /v1/speech or POST /v1/jobs")
            }
        } catch (e: HttpError) {
            json(c, e.code, JSONObject().put("error", e.message))
        }
    }

    private fun state(w: Work) = JSONObject().put("id", w.job.id).put("percent", if (w.wav != null) 100 else w.job.percent).put("stage", if (w.wav != null) "Done" else w.error ?: w.job.stage)
        .put("status", when { w.wav != null -> "done"; w.error != null -> "failed"; else -> "working" }).apply { w.error?.let { put("error", it) } }

    private fun jobs(c: Socket, r: Http.Request, who: String) {
        val p = r.path.removePrefix("/v1/jobs/").split("/")
        val w = works[p[0]]?.takeIf { it.owner == who } ?: throw HttpError(404, "No such job for this key")
        when {
            p.size == 1 && r.method == "GET" -> json(c, 200, state(w))
            p.size == 1 && r.method == "DELETE" -> { w.job.cancelled = true; json(c, 200, JSONObject().put("status", "cancelled")) }
            p.size == 2 && p[1] == "audio" && r.method == "GET" -> w.wav?.let { send(c, 200, "audio/wav", it) } ?: throw HttpError(if (w.error != null) w.code else 409, w.error ?: "Still working")
            else -> throw HttpError(404, "Not found")
        }
    }

    private fun enqueue(r: Http.Request, store: Store, who: String): Work {
        val j = try { JSONObject(r.body) } catch (e: Exception) { throw HttpError(400, "Body must be JSON, for example {\"text\":\"Hello\"}") }
        val text = j.optString("text").ifEmpty { j.optString("input") }.trim()
        if (text.isEmpty()) throw HttpError(400, "\"text\" is empty")
        if (text.length > 5000) throw HttpError(413, "\"text\" is over 5000 characters")
        j.optString("response_format", "wav").let { if (it != "wav") throw HttpError(400, "Only wav audio is available; send response_format wav") }
        val want = j.optString("voice", store.activeId)
        val v = store.voices().let { vs -> vs.firstOrNull { it.id == want } ?: vs.firstOrNull { it.name.equals(want, true) } } ?: throw HttpError(404, "No voice called \"$want\". See GET /v1/voices")
        val expr = j.optString("expression", v.expression).trim()
        Expressions.load(this)
        if (expr.isNotEmpty() && Expressions.find(expr) == null) throw HttpError(400, "Unknown expression. See GET /v1/expressions")
        Engine.problem(v, text)?.let { throw HttpError(422, it) }
        val natural = when (val s = j.optString("style", if (store.natural) "natural" else "standard")) { "natural" -> true; "standard" -> false; else -> throw HttpError(400, "\"style\" must be natural or standard, not $s") }
        val calm = j.optDouble("calm", store.calm.toDouble()).let { if (it.isNaN() || it < 0 || it > 100) throw HttpError(400, "\"calm\" must be from 0 to 100"); it.toInt() }
        if (natural && j.has("style") && !v.hindi && !store.canTalk(v)) throw HttpError(422, "${v.name} was cloned in an older version. Clone it again to use style natural")
        Engine.needs(v, natural && store.canTalk(v)).firstOrNull { !Packs.has(this, it) }?.let { throw HttpError(503, "The voice package for ${v.name} is not installed on the phone") }
        var tone = store.tone
        fun num(k: String, lo: Int, hi: Int, set: (Int) -> Tone) { if (j.has(k)) { val n = j.optDouble(k, Double.NaN); if (n.isNaN() || n < lo || n > hi) throw HttpError(400, "\"$k\" must be from $lo to $hi"); tone = set(n.toInt()) } }
        num("noise", 0, 100) { tone.copy(noise = it) }
        num("clarity", 0, 100) { tone.copy(clarity = it) }
        num("bass", -100, 100) { tone.copy(bass = it) }
        num("bright", -100, 100) { tone.copy(bright = it) }
        if (j.has("speed")) { // 1.0 = normal, as in other speech APIs
            val s = j.optDouble("speed", Double.NaN)
            if (s.isNaN() || s < 0.6 || s > 1.6) throw HttpError(400, "\"speed\" must be from 0.6 to 1.6")
            tone = tone.copy(speed = Math.round(s * 100).toInt())
        }
        if (waiting.incrementAndGet() > MAX_WAITING) { waiting.decrementAndGet(); throw HttpError(429, "Busy: $MAX_WAITING requests are already waiting. Try again shortly") }
        val now = System.currentTimeMillis()
        works.values.removeAll { it.done && now - it.doneAt > 600_000 } // finished audio is kept for ten minutes
        while (works.values.count { it.done } > 8) works.values.filter { it.done }.minByOrNull { it.doneAt }?.let { works.remove(it.job.id) }
        val w = Work(Job(java.util.UUID.randomUUID().toString()), who)
        works[w.job.id] = w
        thread {
            try {
                val raw = Engine.speak(this, store, v, text, expr, natural, calm, w.job)
                w.wav = Engine.wav(Engine.finish(this, raw, tone, w.job))
                served++
            } catch (e: InterruptedException) { w.code = 499; w.error = "Cancelled" }
            catch (e: IllegalArgumentException) { w.code = 422; w.error = e.message }
            catch (e: Throwable) { w.error = if (e is OutOfMemoryError) "The phone ran out of memory" else "Could not make the speech: ${e.message ?: e}" }
            finally { waiting.decrementAndGet(); w.doneAt = System.currentTimeMillis() }
        }
        return w
    }

    private fun json(c: Socket, code: Int, o: JSONObject) = send(c, code, "application/json", o.toString().toByteArray())

    private fun send(c: Socket, code: Int, type: String, body: ByteArray) {
        val names = mapOf(200 to "OK", 202 to "Accepted", 204 to "No Content", 400 to "Bad Request", 401 to "Unauthorized", 404 to "Not Found", 429 to "Too Many Requests")
        val out = c.getOutputStream()
        out.write(("HTTP/1.1 $code ${names[code] ?: "Error"}\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n" +
            "Access-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: authorization, x-api-key, content-type\r\nAccess-Control-Allow-Methods: GET, POST, DELETE, OPTIONS\r\n" +
            (if (code == 429) "Retry-After: 15\r\n" else "") + "\r\n").toByteArray())
        out.write(body)
        out.flush()
    }

    override fun onDestroy() {
        running = false
        nsd?.let { try { getSystemService(NsdManager::class.java).unregisterService(it) } catch (_: Exception) { } }
        server?.close()
        works.values.forEach { it.job.cancelled = true }
        pool.shutdownNow()
        wake?.takeIf { it.isHeld }?.release()
        wifi?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }
}
