package com.auratv.launcher.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import java.io.File
import java.io.InputStream

/**
 * Wallpaper sources: "asset:<name>" for bundled art, "file:<path>" for images imported by earlier
 * versions (kept working for restored settings). Used by the screensaver and the theme previews.
 */
class WallpaperCatalog(private val ctx: Context) {

    data class Item(val id: String, val name: String)

    val builtIns = listOf(
        Item("asset:lake.jpg", "Lac de montagne"),
        Item("asset:aurora.jpg", "Aurore"),
        Item("asset:alpine.jpg", "Aube alpine"),
        Item("asset:dunes.jpg", "Dunes"),
        Item("asset:ocean.jpg", "Heure bleue"),
        Item("asset:nebula.jpg", "Nébuleuse"),
        Item("asset:forest.jpg", "Forêt de brume"),
        Item("asset:silk.jpg", "Soie"),
    )

    fun all(imported: List<String>): List<Item> =
        builtIns + imported.filter { File(it.removePrefix("file:")).exists() }
            .mapIndexed { i, id -> Item(id, "Import ${i + 1}") }

    fun open(id: String): InputStream? = try {
        when {
            id.startsWith("asset:") -> ctx.assets.open("wallpapers/" + id.removePrefix("asset:"))
            id.startsWith("file:") -> File(id.removePrefix("file:")).inputStream()
            else -> null
        }
    } catch (e: Exception) {
        null
    }

    /**
     * Decode at (approximately) the screen's resolution: subsample with inSampleSize, then a final
     * exact scale to "cover" the target. Peak memory stays near one screen-sized bitmap.
     */
    fun decode(id: String, targetW: Int, targetH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (open(id) ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) } // bounds only: returns null by design
        if (bounds.outWidth <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, targetW, targetH)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = open(id)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        return coverScale(raw, targetW, targetH)
    }

    /** Small thumbnail for the picker. */
    fun thumbnail(id: String, w: Int, h: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (open(id) ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) } // bounds only: returns null by design
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, w, h)
        }
        val raw = open(id)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        return coverScale(raw, w, h)
    }

    companion object {
        fun sampleSize(w: Int, h: Int, tw: Int, th: Int): Int {
            var s = 1
            while (w / (s * 2) >= tw && h / (s * 2) >= th) s *= 2
            return s
        }

        /** Scales (and centre-crops) to exactly targetW×targetH. */
        fun coverScale(src: Bitmap, tw: Int, th: Int): Bitmap {
            if (src.width == tw && src.height == th) return src
            val scale = maxOf(tw.toFloat() / src.width, th.toFloat() / src.height)
            val cropW = (tw / scale).toInt().coerceAtMost(src.width)
            val cropH = (th / scale).toInt().coerceAtMost(src.height)
            val x = (src.width - cropW) / 2
            val y = (src.height - cropH) / 2
            val m = Matrix().apply { setScale(tw.toFloat() / cropW, th.toFloat() / cropH) }
            val out = Bitmap.createBitmap(src, x, y, cropW, cropH, m, true)
            if (out != src) src.recycle()
            return out
        }
    }
}
