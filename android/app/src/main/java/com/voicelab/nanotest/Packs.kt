package com.voicelab.nanotest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

/** A downloadable part of the app. Files, sizes and SHA-256 sums come from assets/packs.json, so a download can be trusted. */
class Pack(val id: String, val name: String, val about: String, val files: List<Item>) {
    class Item(val name: String, val size: Long, val sha: String)
    val size get() = files.sumOf { it.size }
}

object Packs {
    class Progress(val pack: String, val done: Long, val total: Long, val speed: Long, val note: String) {
        val percent get() = if (total <= 0) 0 else (100 * done / total).toInt().coerceIn(0, 100)
    }

    @Volatile var progress: Progress? = null
    @Volatile var error: String? = null
    @Volatile var stop = false
    /** Bumped whenever something finishes, so screens know to redraw. */
    @Volatile var version = 0

    private var cached: List<Pack>? = null
    fun all(ctx: Context): List<Pack> = cached ?: JSONObject(String(Assets.bytes(ctx, "packs.json"))).getJSONArray("packs").let { a ->
        (0 until a.length()).map { a.getJSONObject(it) }.map { p ->
            val f = p.getJSONArray("files")
            Pack(p.getString("id"), p.getString("name"), p.getString("about"), (0 until f.length()).map { f.getJSONObject(it) }
                .map { Pack.Item(it.getString("name"), it.getLong("size"), it.getString("sha256")) })
        }
    }.also { cached = it }

    fun baseUrl(ctx: Context): String = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("pack_url", null)
        ?: JSONObject(String(Assets.bytes(ctx, "packs.json"))).getString("base_url")

    fun setBaseUrl(ctx: Context, u: String?) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("pack_url", u).apply()

    /** Not backed up and removed with the app. */
    fun dir(ctx: Context) = File(ctx.noBackupFilesDir, "models").apply { mkdirs() }
    fun file(ctx: Context, name: String) = File(dir(ctx), name)

    /** A file only gets its final name after its checksum matched, so name + size is enough to know it is good. */
    fun installed(ctx: Context, p: Pack) = p.files.all { file(ctx, it.name).length() == it.size }
    fun has(ctx: Context, id: String) = all(ctx).first { it.id == id }.let { installed(ctx, it) }

    fun remove(ctx: Context, p: Pack) {
        p.files.forEach { file(ctx, it.name).delete(); File(dir(ctx), it.name + ".part").delete() }
        version++
    }

    fun onMobileData(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false
    }

    internal fun sha(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun accept(ctx: Context, part: File, it: Pack.Item): Boolean {
        if (part.length() != it.size || sha(part) != it.sha) { part.delete(); return false }
        return part.renameTo(file(ctx, it.name))
    }

    /** Bytes still to fetch. */
    fun left(ctx: Context, p: Pack) = p.files.filter { file(ctx, it.name).length() != it.size }.sumOf { it.size - File(dir(ctx), it.name + ".part").length() }

    private fun needSpace(ctx: Context, p: Pack) {
        val left = left(ctx, p)
        val free = dir(ctx).usableSpace
        if (free < left + 200_000_000L) throw IOException("Not enough space. Free ${(left + 200_000_000L - free) / 1_000_000 + 1} MB and try again.")
    }

    /** Downloads what is missing; a broken connection continues where it stopped. */
    fun download(ctx: Context, p: Pack) {
        needSpace(ctx, p)
        val base = baseUrl(ctx).trimEnd('/')
        if (!base.startsWith("http")) throw IOException("No download address is set yet. Add one in Settings, or install from a file.")
        var done = p.files.filter { file(ctx, it.name).length() == it.size }.sumOf { it.size }
        for (it in p.files) {
            if (file(ctx, it.name).length() == it.size) continue
            val part = File(dir(ctx), it.name + ".part")
            if (part.length() > it.size) part.delete()
            var tries = 0
            var bad = 0
            while (file(ctx, it.name).length() != it.size) {
                if (part.length() < it.size) try { fetch("$base/${it.name}", part, it.size) { n, v -> progress = Progress(p.id, done + n, p.size, v, "Downloading") } }
                catch (e: InterruptedException) { throw e }
                catch (e: IOException) {
                    if (++tries > 5) throw IOException("The download stopped: ${e.message}. Press Download to continue from ${100 * (done + part.length()) / p.size}%.")
                    progress = Progress(p.id, done + part.length(), p.size, 0, "Reconnecting")
                    Thread.sleep(1500L * tries)
                    continue
                }
                if (part.length() < it.size) continue
                progress = Progress(p.id, done + it.size, p.size, 0, "Checking")
                // a damaged transfer is thrown away and fetched again, twice at most
                if (!accept(ctx, part, it) && ++bad > 2) throw IOException("${it.name} kept arriving damaged, so it was discarded. Try another network.")
            }
            done += it.size
        }
    }

    internal fun fetch(url: String, part: File, size: Long, tell: (Long, Long) -> Unit) {
        val have = part.length()
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "VoiceBox")
        c.setRequestProperty("Accept-Encoding", "identity")
        if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
        try {
            val code = c.responseCode
            if (code != 200 && code != 206) throw IOException("server answered $code")
            val append = code == 206
            FileOutputStream(part, append).use { out ->
                var n = if (append) have else 0L
                var mark = System.nanoTime(); var markN = n; var speed = 0L
                val b = ByteArray(1 shl 16)
                c.inputStream.use { s ->
                    while (true) {
                        if (stop) throw InterruptedException("Paused")
                        val r = s.read(b)
                        if (r < 0) break
                        n += r
                        if (n > size) throw IOException("the file is larger than expected")
                        out.write(b, 0, r)
                        val now = System.nanoTime()
                        if (now - mark > 400_000_000L) { speed = (n - markN) * 1_000_000_000L / (now - mark); mark = now; markN = n; tell(n, speed) }
                    }
                }
                if (n < size) throw IOException("the connection closed early")
            }
        } finally { c.disconnect() }
    }

    /** Install from a .zip on the phone. Only files named in packs.json, with the right checksum, are accepted. */
    fun importZip(ctx: Context, uri: Uri): Int {
        val items = all(ctx).flatMap { p -> p.files.map { it to p } }.associateBy { it.first.name }
        val total = ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        var read = 0L
        var ok = 0
        ZipInputStream(ctx.contentResolver.openInputStream(uri) ?: throw IOException("Could not open that file")).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val (it, p) = items[e.name.substringAfterLast('/')] ?: continue
                if (file(ctx, it.name).length() == it.size) { read += it.size; ok++; continue }
                needSpace(ctx, p)
                val part = File(dir(ctx), it.name + ".part")
                copyLimited(z, part, it.size) { n -> progress = Progress(p.id, read + n, total, 0, "Installing") }
                if (!accept(ctx, part, it)) throw IOException("${it.name} in that file is damaged or from another version.")
                read += it.size; ok++
            }
        }
        if (ok == 0) throw IOException("That file is not a Voice Box package.")
        return ok
    }

    private fun copyLimited(s: InputStream, f: File, max: Long, tell: (Long) -> Unit) {
        FileOutputStream(f).use { out ->
            val b = ByteArray(1 shl 16)
            var n = 0L
            while (true) {
                if (stop) throw InterruptedException("Cancelled")
                val r = s.read(b)
                if (r < 0) break
                n += r
                if (n > max) throw IOException("A file in the package is larger than expected.")
                out.write(b, 0, r); tell(n)
            }
        }
    }
}

/** Keeps a download going while the app is in the background. */
class PackService : Service() {
    companion object {
        fun start(ctx: Context, ids: List<String>) = ctx.startForegroundService(Intent(ctx, PackService::class.java).putStringArrayListExtra("ids", ArrayList(ids)))
        fun import(ctx: Context, uri: Uri) = ctx.startForegroundService(Intent(ctx, PackService::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        @Volatile var running = false
    }

    override fun onBind(i: Intent?): IBinder? = null

    private fun note(text: String, percent: Int): Notification = Notification.Builder(this, "packs").setSmallIcon(R.drawable.ic_wave)
        .setContentTitle("Voice Box").setContentText(text).setProgress(100, percent, percent == 0).setOngoing(true).setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("packs", "Voice package downloads", NotificationManager.IMPORTANCE_LOW))
        val n = note("Getting ready", 0)
        if (Build.VERSION.SDK_INT >= 29) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(2, n)
        if (running || i == null) return START_NOT_STICKY
        running = true
        Packs.stop = false; Packs.error = null
        val uri = i.data
        val ids = i.getStringArrayListExtra("ids") ?: emptyList<String>()
        val wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "voicebox:packs").apply { acquire(3 * 3600_000L) }
        thread {
            val ticker = thread {
                try { while (true) { Thread.sleep(1000); Packs.progress?.let { nm.notify(2, note("${it.note} ${it.percent}%", it.percent)) } } } catch (_: InterruptedException) { }
            }
            try {
                if (uri != null) Packs.importZip(this, uri)
                else for (p in Packs.all(this).filter { it.id in ids }) Packs.download(this, p)
            } catch (e: InterruptedException) { // paused by the person
            } catch (e: Throwable) { Packs.error = e.message ?: e.toString() }
            ticker.interrupt()
            Packs.progress = null
            Packs.version++
            running = false
            if (wake.isHeld) wake.release()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }
}
