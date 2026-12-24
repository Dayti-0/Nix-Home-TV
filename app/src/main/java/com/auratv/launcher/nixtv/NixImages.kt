package com.auratv.launcher.nixtv

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Process
import android.util.LruCache
import com.auratv.launcher.util.Bg
import com.auratv.launcher.util.replaceSafely
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Logos et affiches des rangées NixTV : décodés à la taille de la carte (jamais plus), gardés dans
 * un petit cache mémoire (2 Mo sur une télé à peu de mémoire comme la Fire TV Stick Lite) et, pour
 * les images https, dans un cache disque.
 */
class NixImages(private val ctx: Context) {

    val lowRam = (ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.let {
        it.isLowRamDevice || it.memoryClass <= 128
    } ?: true

    private val memory = object : LruCache<String, Bitmap>(if (lowRam) 2 * 1024 * 1024 else 12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val pending = HashMap<String, MutableList<(Bitmap?) -> Unit>>()
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "nixtv-images")
    }
    /** Créé au premier téléchargement ; les images périmées sont alors supprimées (une fois par démarrage). */
    private val diskDir by lazy { File(ctx.cacheDir, "nixtv-images").apply { mkdirs(); worker.execute { prune(this) } } }

    /** Image prête tout de suite (cache), sinon null et [cb] sera appelé sur le fil principal. */
    fun get(uri: String, w: Int, h: Int, opaque: Boolean, cb: (Bitmap?) -> Unit): Bitmap? {
        if (uri.isEmpty() || w <= 0 || h <= 0) return null
        val key = "$uri@${w}x$h"
        memory.get(key)?.let { return it }
        pending[key]?.let { it += cb; return null }
        pending[key] = mutableListOf(cb)
        worker.execute {
            val b = try { decode(uri, w, h, opaque) } catch (_: Throwable) { null }
            Bg.main.post {
                if (b != null) memory.put(key, b)
                pending.remove(key)?.forEach { it(b) }
            }
        }
        return null
    }

    fun trimMemory() = memory.evictAll()

    private fun decode(uri: String, w: Int, h: Int, opaque: Boolean): Bitmap? {
        val bytes = when {
            uri.startsWith("content://") -> ctx.contentResolver.openInputStream(Uri.parse(uri))?.use(::readCapped)
            uri.startsWith("https://") -> download(uri)
            else -> null
        } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, w, h)
            inPreferredConfig = if (opaque) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    /** Image https : du disque si elle a moins de 7 jours, sinon téléchargée ; hors ligne, l'ancienne copie. */
    private fun download(url: String): ByteArray? {
        val f = File(diskDir, sha1(url))
        if (f.exists() && System.currentTimeMillis() - f.lastModified() in 0 until REFRESH_MS) return f.readBytes()
        val fresh = try { fetch(url) } catch (_: Exception) { null }
        if (fresh != null) { try { f.replaceSafely { it.write(fresh) } } catch (_: Exception) {}; return fresh }
        return if (f.exists()) f.readBytes() else null
    }

    private fun fetch(url: String): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 6_000; c.readTimeout = 8_000
            c.instanceFollowRedirects = true
            if (c.responseCode != 200) return null
            c.inputStream.use(::readCapped)
        } finally { c.disconnect() }
    }

    /** Le contenu de [input], ou null au-delà de 4 Mo : une image énorme ne fait pas tomber la télé. */
    private fun readCapped(input: java.io.InputStream): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > 4 * 1024 * 1024) return null
            out.write(buf, 0, n)
        }
    }

    /** Images inutilisées depuis 30 jours supprimées, puis les plus anciennes au-delà de [DISK_BYTES]. */
    private fun prune(dir: File) {
        val files = dir.listFiles() ?: return
        val now = System.currentTimeMillis()
        val (old, kept) = files.partition { now - it.lastModified() !in 0 until KEEP_MS }
        old.forEach { it.delete() }
        val over = com.auratv.launcher.apps.TileFiles.overBudget(
            kept.map { com.auratv.launcher.apps.TileFiles.Info(it.name, it.length(), it.lastModified()) }, DISK_BYTES).toHashSet()
        kept.forEach { if (it.name in over) it.delete() }
    }

    companion object {
        /** Images https : retéléchargées après 7 jours, effacées après 30 ; 32 Mo au plus sur le disque. */
        private const val REFRESH_MS = 7 * 24 * 3600_000L
        private const val KEEP_MS = 30 * 24 * 3600_000L
        private const val DISK_BYTES = 32L * 1024 * 1024

        /** Plus grande puissance de 2 qui garde l'image au moins aussi grande que la carte. */
        fun sampleSize(srcW: Int, srcH: Int, w: Int, h: Int): Int {
            var s = 1
            while (srcW / (s * 2) >= w && srcH / (s * 2) >= h) s *= 2
            return s
        }

        private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
