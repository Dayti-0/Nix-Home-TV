package com.auratv.launcher.nixtv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect

/**
 * Flou « pré-calculé » pour le grand fond de l'accueil : l'image est réduite à 96×54 points, floutée
 * en logiciel (trois passes de flou de boîte, quelques millisecondes), puis affichée en plein écran
 * avec un simple filtrage bilinéaire. Aucun effet temps réel : le GPU d'une Fire TV Stick Lite ne
 * dessine qu'une image déjà prête.
 */
object SoftBlur {
    const val W = 96
    const val H = 54

    /** Version floutée de [src] recadrée en 16:9, ou null si [src] est inutilisable. */
    fun of(src: Bitmap?, radius: Int = 5, zoomLogo: Boolean = false): Bitmap? {
        if (src == null || src.isRecycled || src.width < 2 || src.height < 2) return null
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFF0B0D14.toInt())
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        val srcRect = if (zoomLogo) Rect(0, 0, src.width, src.height) else crop169(src.width, src.height)
        val dst = if (zoomLogo) {
            // Logo : centré et grossi, il devient une lueur de sa couleur au lieu d'une image.
            val s = minOf(W * 0.9f / src.width, H * 0.9f / src.height)
            val dw = (src.width * s).toInt(); val dh = (src.height * s).toInt()
            Rect((W - dw) / 2, (H - dh) / 2, (W + dw) / 2, (H + dh) / 2)
        } else Rect(0, 0, W, H)
        c.drawBitmap(src, srcRect, dst, p)
        val px = IntArray(W * H)
        out.getPixels(px, 0, W, 0, 0, W, H)
        repeat(3) { boxBlur(px, W, H, radius) }
        dimBright(px)
        out.setPixels(px, 0, W, 0, 0, W, H)
        return out
    }

    /** Mean brightness a backdrop may keep: a white banner (YouTube…) must not flood the room with light. */
    const val MAX_MEAN_LUMA = 0.40f

    /** Darkens [px] uniformly, keeping its colours, when its mean luma is above [MAX_MEAN_LUMA]. */
    fun dimBright(px: IntArray) {
        if (px.isEmpty()) return
        var sum = 0.0
        for (c in px) sum += 0.2126 * ((c shr 16) and 255) + 0.7152 * ((c shr 8) and 255) + 0.0722 * (c and 255)
        val mean = (sum / px.size / 255).toFloat()
        if (mean <= MAX_MEAN_LUMA) return
        val k = MAX_MEAN_LUMA / mean
        for (i in px.indices) {
            val c = px[i]
            px[i] = (c and 0xFF000000.toInt()) or ((((c shr 16) and 255) * k).toInt() shl 16) or
                ((((c shr 8) and 255) * k).toInt() shl 8) or ((c and 255) * k).toInt()
        }
    }

    /** Partie centrale de l'image au format 16:9. */
    fun crop169(w: Int, h: Int): Rect = if (w * 9 > h * 16) {
        val cw = h * 16 / 9; Rect((w - cw) / 2, 0, (w + cw) / 2, h)
    } else {
        val ch = w * 9 / 16; Rect(0, (h - ch) / 2, w, (h + ch) / 2)
    }

    /** Flou de boîte séparable (horizontal puis vertical), bords répétés. */
    fun boxBlur(px: IntArray, w: Int, h: Int, r: Int) {
        if (r <= 0) return
        val tmp = IntArray(px.size)
        pass(px, tmp, w, h, r, horizontal = true)
        pass(tmp, px, w, h, r, horizontal = false)
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h
        val lines = if (horizontal) h else w
        val div = 2 * r + 1
        for (line in 0 until lines) {
            var a = 0; var rr = 0; var g = 0; var b = 0
            fun at(i: Int): Int {
                val k = i.coerceIn(0, len - 1)
                return if (horizontal) src[line * w + k] else src[k * w + line]
            }
            for (i in -r..r) { val c = at(i); a += c ushr 24; rr += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255 }
            for (i in 0 until len) {
                val o = if (horizontal) line * w + i else i * w + line
                dst[o] = ((a / div) shl 24) or ((rr / div) shl 16) or ((g / div) shl 8) or (b / div)
                val out = at(i - r); val inn = at(i + r + 1)
                a += (inn ushr 24) - (out ushr 24)
                rr += ((inn shr 16) and 255) - ((out shr 16) and 255)
                g += ((inn shr 8) and 255) - ((out shr 8) and 255)
                b += (inn and 255) - (out and 255)
            }
        }
    }
}
