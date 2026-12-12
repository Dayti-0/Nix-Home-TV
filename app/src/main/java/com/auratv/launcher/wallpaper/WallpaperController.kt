package com.auratv.launcher.wallpaper

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.auratv.launcher.settings.Prefs
import com.auratv.launcher.util.Bg
import java.io.File

/**
 * Glue between preferences and [WallpaperView]: chooses image vs video, decodes off-thread (Home photos
 * softly blurred by [SoftWallpaper]) and handles memory trims. The chosen photo stays: no rotation.
 */
class WallpaperController(
    private val view: WallpaperView,
    private val prefs: Prefs,
    val catalog: WallpaperCatalog,
    private val callbacks: Callbacks,
) {
    interface Callbacks {
        fun onFirstWallpaperShown()
        fun onVideoStruggling(dropPercent: Int)
        fun onVideoError(message: String)
    }

    private var currentId: String? = null
    private var loadingId: String? = null
    private var visible = false
    private var firstShown = false
    private var decodeToken = 0

    /** Home wallpapers are always still since 0.6.2: no Ken Burns pan, no parallax (the screensaver keeps its own pan). */
    fun applyMotionSettings() {
        view.cinematic = false
        view.fps60 = false
        view.parallaxEnabled = false
    }

    /** Solid or glow: Home draws its own backdrop and no wallpaper image is decoded at all. */
    private val noImage get() = prefs.wallpaperType == Prefs.TYPE_GLOW || prefs.wallpaperType == Prefs.TYPE_SOLID

    /** Shows whatever the preferences say should be on screen. */
    fun refresh(animate: Boolean = true) {
        applyMotionSettings()
        if (noImage) {
            // No image at all: drop any decoded wallpaper (and with it the motion loop).
            decodeToken++
            loadingId = null
            currentId = null
            view.onHidden() // stops Ken Burns and releases a video decoder
            view.releaseImages()
            if (!firstShown) { firstShown = true; callbacks.onFirstWallpaperShown() }
            return
        }
        if (visible) view.onShown() // coming back from glow while Home is visible
        if (prefs.wallpaperType == Prefs.TYPE_VIDEO && prefs.videoPath.isNotEmpty() && File(prefs.videoPath).canRead()) {
            currentId = null
            view.showVideo(prefs.videoPath, videoListener)
            if (!firstShown) { firstShown = true; callbacks.onFirstWallpaperShown() }
            return
        }
        showImage(prefs.wallpaperId, animate)
    }

    private val videoListener = object : VideoLoopPlayer.Listener {
        override fun onVideoSize(width: Int, height: Int) {
            Log.i(TAG, "video ${width}x$height")
        }
        override fun onStruggling(dropPercent: Int) = callbacks.onVideoStruggling(dropPercent)
        override fun onError(message: String) {
            // A video wallpaper only comes from an old GlowHome backup: fall back to the plain
            // background, one of the two NixTV Home offers (Settings › Apparence › Fond).
            prefs.wallpaperType = Prefs.TYPE_SOLID
            refresh()
            callbacks.onVideoError(message)
        }
    }

    private fun showImage(id: String, animate: Boolean) {
        if (id == currentId && view.hasImage && !view.isVideo) return
        if (id == loadingId) return
        loadingId = id
        val token = ++decodeToken
        val (w, h) = SoftWallpaper.size(
            view.width.takeIf { it > 0 } ?: view.resources.displayMetrics.widthPixels,
            view.height.takeIf { it > 0 } ?: view.resources.displayMetrics.heightPixels,
            lowRam)
        Bg.decode.execute {
            val t0 = SystemClock.uptimeMillis()
            var bmp: Bitmap? = SoftWallpaper.of(catalog.decode(id, w, h))
            var shownId = id
            if (bmp == null) { // imported file deleted? fall back to the default art
                shownId = Prefs.DEFAULT_WALLPAPER
                bmp = SoftWallpaper.of(catalog.decode(shownId, w, h))
            }
            Log.i(TAG, "decoded $shownId ${bmp?.width}x${bmp?.height} (soft) in ${SystemClock.uptimeMillis() - t0} ms")
            Bg.main.post {
                if (token != decodeToken) return@post
                loadingId = null
                if (bmp == null) return@post
                currentId = shownId
                val firstFrame = !firstShown
                view.setImage(bmp, animate = true, zoom = false,
                    durationMs = if (firstFrame) 450 else if (animate) 900 else 600)
                if (firstFrame) { firstShown = true; callbacks.onFirstWallpaperShown() }
            }
        }
    }

    /** Télé à peu de mémoire : fond décodé plus petit (il est flou, la différence ne se voit pas). */
    private val lowRam by lazy {
        (view.context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice
    }

    /** Photo choisie dans les paramètres : elle reste (plus de changement automatique toutes les 30 min). */
    fun select(id: String) {
        prefs.wallpaperId = id
        prefs.wallpaperType = Prefs.TYPE_IMAGE
        prefs.lastWallpaperChange = System.currentTimeMillis()
        refresh()
    }

    fun onStart() {
        visible = true
        if (noImage) return
        view.onShown()
        if (prefs.wallpaperType == Prefs.TYPE_IMAGE && !view.hasImage) {
            currentId = null
            showImage(prefs.wallpaperId, true)
        }
    }

    val isGlow get() = prefs.wallpaperType == Prefs.TYPE_GLOW
    val usesBackdrop get() = noImage

    fun onStop() {
        visible = false
        view.onHidden()
    }

    /** Called on memory pressure while hidden: drop the decoded wallpaper (re-decoded on return). */
    fun releaseMemory() {
        if (visible) return
        decodeToken++
        loadingId = null
        currentId = null
        view.releaseImages()
    }

    companion object {
        private const val TAG = "AuraWallpaper"
    }
}
