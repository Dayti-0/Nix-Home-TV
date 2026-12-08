package com.auratv.launcher.ui

import android.graphics.Bitmap
import com.auratv.launcher.nixtv.NixItem
import com.auratv.launcher.nixtv.SoftBlur
import com.auratv.launcher.util.Bg

/**
 * The big picture behind Home's title: the selected card's backdrop (a sharp image, or a
 * pre-computed blur of its poster, logo or app banner) and, on a channel card left selected
 * for [PREVIEW_DELAY_MS], its video preview, with sound unless turned off (NixTV contract v2).
 */
internal class NixHero(
    private val a: MainActivity,
    private val backdrop: HeroBackdrop,
    /** Home is on screen with nothing over it: only then may a preview play. */
    private val previewAllowed: () -> Boolean,
    /** Stable key of a card (its app or NixTV item), to skip re-showing the same backdrop. */
    private val keyOf: (TileCell) -> String,
) {
    // ---- aperçu vidéo des chaînes

    private var player: PreviewPlayer? = null
    private var previewKey = ""
    private var pendingPreview: NixItem? = null
    private val previewRunnable = Runnable {
        val item = pendingPreview ?: return@Runnable
        if (!canPreview(item)) return@Runnable
        previewKey = item.key
        val p = player ?: PreviewPlayer(backdrop.video).also {
            it.onShown = { backdrop.videoShown() }
            it.onLoading = { on -> backdrop.setLoading(on) }
            it.withSound = { a.prefs.nixPreviewSound }
            player = it
        }
        p.onFailed = { previewKey = "" }
        p.start(item.preview)
    }

    private fun canPreview(item: NixItem?) = item != null && item.isChannel && item.preview.isNotEmpty() &&
        a.prefs.nixPreview && a.prefs.heroBackdrop && previewAllowed()

    /**
     * Une chaîne qui reste sélectionnée 1,5 s lance son aperçu (avec le son, en fondu, si le
     * réglage le permet) ; toute autre sélection l'arrête tout de suite. La même chaîne redonnée
     * par NixTV (nouveau jeton) ne relance pas la lecture.
     */
    fun schedulePreview(item: NixItem?) {
        Bg.main.removeCallbacks(previewRunnable)
        if (item != null && item.key == previewKey && player?.isPlaying == true) return
        stopPreview()
        if (!canPreview(item)) return
        pendingPreview = item
        Bg.main.postDelayed(previewRunnable, PREVIEW_DELAY_MS)
    }

    /** Adresse de l'aperçu en cours ou en attente de surface (tests). */
    val previewUrl: String? get() = player?.currentUrl

    /** Lecteur de l'aperçu (tests). */
    internal val previewPlayer: PreviewPlayer? get() = player

    /** Réglage « Son de l'aperçu » changé : appliqué à l'aperçu en cours. */
    fun previewSoundChanged() { player?.soundChanged() }

    /** Arrêt immédiat et libération du lecteur (NixTV n'a qu'une connexion par abonnement). */
    fun stopPreview() {
        Bg.main.removeCallbacks(previewRunnable)
        pendingPreview = null
        previewKey = ""
        player?.stop()
    }

    // ---- grand fond

    private var backdropKey = ""
    private var pendingBackdrop: TileCell? = null
    private val backdropRunnable = Runnable { pendingBackdrop?.let { applyBackdrop(it) } }

    /** Le fond change quand la sélection se pose (pas à chaque carte traversée en rafale). */
    fun scheduleBackdrop(cell: TileCell) {
        pendingBackdrop = cell
        Bg.main.removeCallbacks(backdropRunnable)
        Bg.main.postDelayed(backdropRunnable, if (backdrop.hasImage) 140 else 0)
    }

    /** The activity is going away: nothing scheduled may run after it. */
    fun release() {
        Bg.main.removeCallbacks(backdropRunnable)
        stopPreview()
    }

    private fun applyBackdrop(cell: TileCell) {
        if (!a.prefs.heroBackdrop) { backdrop.show(null, 0); return }
        val item = cell.media
        val key = item?.let { "nix:${it.key}:${it.backdrop.ifEmpty { it.image }}" } ?: "app:${keyOf(cell)}"
        if (key == backdropKey) return
        backdropKey = key
        if (item == null || item.backdrop.isEmpty()) BlurCache.get(key)?.let { backdrop.show(it, Style.dur(450)); return }
        fun blurAndShow(src: Bitmap?, logo: Boolean) {
            if (src == null) { if (backdropKey == key) backdrop.show(null, Style.dur(300)); return }
            Bg.decode.execute {
                val b = SoftBlur.of(src, zoomLogo = logo)
                Bg.main.post {
                    if (b != null) BlurCache.put(key, b)
                    if (backdropKey == key && !a.isDestroyed) backdrop.show(b, Style.dur(450))
                }
            }
        }
        if (item != null && item.backdrop.isNotEmpty()) {
            // Grande image nette (style plateforme), à la taille de l'écran (moitié sur une télé
            // à peu de mémoire) ; si elle ne vient pas, retour au fond flou de l'affiche / du logo.
            val dm = a.resources.displayMetrics
            val div = if (a.nixImages.lowRam) 2 else 1
            fun showSharp(b: Bitmap?) {
                if (backdropKey != key || a.isDestroyed) return
                if (b != null) backdrop.show(b, Style.dur(550))
                else blurAndShow(cell.nixArt?.image, logo = item.isChannel || item.isMatch)
            }
            a.nixImages.get(item.backdrop, dm.widthPixels / div, dm.heightPixels / div, true) { showSharp(it) }?.let { showSharp(it) }
        } else if (item != null) {
            blurAndShow(cell.nixArt?.image, logo = item.isChannel || item.isMatch)
        } else {
            blurAndShow(cell.tile.bitmap, logo = false)
        }
    }

    companion object {
        /** Une chaîne doit rester sélectionnée ce temps-là avant que son aperçu démarre. */
        const val PREVIEW_DELAY_MS = 1_500L
    }
}
