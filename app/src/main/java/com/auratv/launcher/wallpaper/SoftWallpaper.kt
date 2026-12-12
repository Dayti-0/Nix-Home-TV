package com.auratv.launcher.wallpaper

import android.graphics.Bitmap
import android.util.Log
import com.auratv.launcher.nixtv.SoftBlur

/**
 * Fond photo de l'accueil (1.0.25) : la photo, réduite au tiers de l'écran, légèrement floutée et
 * jamais trop claire, puis agrandie par la carte graphique. Les cartes des applis ressortent dessus
 * sans que la photo disparaisse. Calculé une fois par photo (quelques dizaines de millisecondes,
 * hors du fil principal) ; rien n'est redessiné ensuite : une image fixe coûte autant qu'un fond uni.
 */
object SoftWallpaper {
    /** Flou : trois passes de flou de boîte de ce rayon, sur l'image réduite. */
    const val RADIUS = 2
    /** Luminosité moyenne gardée au plus (une photo claire, la forêt de brume, est assombrie). */
    const val MAX_MEAN_LUMA = 0.26f

    /** Taille de calcul : le tiers de l'écran (le quart sur une télé à peu de mémoire), format de l'écran. */
    fun size(screenW: Int, screenH: Int, lowRam: Boolean): Pair<Int, Int> {
        val (w, h) = DecodeSize.forScreen(screenW, screenH)
        val div = if (lowRam) 4 else 3
        return (w / div).coerceAtLeast(16) to (h / div).coerceAtLeast(9)
    }

    /**
     * [src] flouté et assombri au besoin (le même objet, modifié), ou null. Jamais d'exception : le
     * calcul tourne hors du fil principal, où une erreur fermerait tout l'accueil. Si le flou échoue
     * (mémoire), la photo est rendue telle quelle.
     */
    fun of(src: Bitmap?): Bitmap? {
        if (src == null || src.isRecycled || src.width < 2 || src.height < 2) return null
        val b: Bitmap = try {
            if (src.isMutable && src.config == Bitmap.Config.ARGB_8888) src else {
                val copy: Bitmap? = src.copy(Bitmap.Config.ARGB_8888, true)
                if (copy == null) return src
                src.recycle()
                copy
            }
        } catch (e: Exception) { return src } catch (e: OutOfMemoryError) { return src }
        try {
            val w = b.width; val h = b.height
            val px = IntArray(w * h)
            b.getPixels(px, 0, w, 0, 0, w, h)
            repeat(3) { SoftBlur.boxBlur(px, w, h, RADIUS) }
            SoftBlur.dimBright(px, MAX_MEAN_LUMA)
            b.setPixels(px, 0, w, 0, 0, w, h)
        } catch (e: Exception) {
            Log.w(TAG, "flou du fond impossible : ${e.javaClass.simpleName}")
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "flou du fond impossible : mémoire")
        }
        return b
    }

    private const val TAG = "AuraWallpaper"
}
