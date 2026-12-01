package com.auratv.launcher.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Matrix
import android.os.IBinder
import android.graphics.SurfaceTexture
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import android.view.Surface
import android.view.TextureView
import com.auratv.launcher.util.Bg

/**
 * Aperçu vidéo d'une chaîne dans le grand bandeau (contrat NixTV v2).
 *
 * Un seul MediaPlayer natif, sans le son, dans une TextureView (elle peut se fondre et passer sous
 * les dégradés, contrairement à une SurfaceView). Le lecteur est libéré dès que l'aperçu s'arrête :
 * rien ne reste en mémoire ni connecté. L'image n'apparaît qu'au premier rendu, en fondu.
 *
 * Contrat v2.1 : avant de lire, le lanceur se lie au service d'aperçu de NixTV
 * (`tv.nextv.app.PREVIEW`). Sans ce lien, Android 15 gèle NixTV dès qu'il passe en arrière-plan
 * et son relais local ne répond plus. Le lien est rompu à l'arrêt de l'aperçu. Si rien ne
 * s'affiche en 8 s, l'aperçu est abandonné sans message.
 */
class PreviewPlayer(private val view: TextureView) : TextureView.SurfaceTextureListener {

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var url: String? = null
    private var videoW = 0
    private var videoH = 0
    /** Appelé quand l'aperçu échoue (le bandeau garde l'image). */
    var onFailed: (() -> Unit)? = null
    /** Appelé à la première image affichée. */
    var onShown: (() -> Unit)? = null
    /** Rond de chargement : true pendant la mise en route, false dès l'image ou l'arrêt. */
    var onLoading: ((Boolean) -> Unit)? = null

    private val ctx: Context = view.context.applicationContext
    private var bound = false
    /** Service NixTV lié (ou absent : ancien NixTV, on tente quand même la lecture). */
    private var ready = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (url == null) return
            ready = true
            if (player == null && view.isAvailable) open()
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            // NixTV arrêté pendant l'aperçu : on abandonne sans bruit.
            if (url != null) { stop(); onFailed?.invoke() }
        }
    }

    private val timeout = Runnable {
        if (url != null) { Log.w(TAG, "aperçu abandonné : rien après ${TIMEOUT_MS / 1000} s"); stop(); onFailed?.invoke() }
    }

    init {
        view.surfaceTextureListener = this
        view.alpha = 0f
        view.isOpaque = false
    }

    val isPlaying get() = player != null
    val currentUrl get() = url

    fun start(u: String) {
        if (u == url && (player != null || bound)) return
        stop()
        url = u
        onLoading?.invoke(true)
        Bg.main.postDelayed(timeout, TIMEOUT_MS)
        bound = try {
            ctx.bindService(Intent(ACTION_PREVIEW).setPackage(PACKAGE), connection,
                Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT)
        } catch (e: Exception) { false }
        if (!bound) {
            // NixTV sans service d'aperçu (contrat v2) : lecture directe.
            try { ctx.unbindService(connection) } catch (_: Exception) {}
            ready = true
            if (view.isAvailable) open() // sinon : onSurfaceTextureAvailable
        }
    }

    private fun open() {
        val u = url ?: return
        val st = view.surfaceTexture ?: return
        val s = Surface(st).also { surface = it }
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setSurface(s)
            @Suppress("DEPRECATION") mp.setAudioStreamType(AudioManager.STREAM_MUSIC)
            mp.setVolume(0f, 0f)
            mp.isLooping = false
            mp.setOnPreparedListener { if (player === it) { it.setVolume(0f, 0f); it.start() } }
            mp.setOnVideoSizeChangedListener { _, w, h -> videoW = w; videoH = h; fit() }
            mp.setOnInfoListener { p, what, _ ->
                if (p === player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    Bg.main.removeCallbacks(timeout)
                    onLoading?.invoke(false)
                    onShown?.invoke()
                    view.animate().alpha(1f).setDuration(Style.dur(500)).setInterpolator(Style.easeOut).start()
                }
                false
            }
            mp.setOnErrorListener { p, what, extra ->
                Log.w(TAG, "aperçu impossible ($what/$extra)")
                if (p === player) { stop(); onFailed?.invoke() }
                true
            }
            mp.setDataSource(u)
            mp.prepareAsync()
        } catch (e: Exception) {
            Log.w(TAG, "aperçu impossible: ${e.javaClass.simpleName}")
            stop()
            onFailed?.invoke()
        }
    }

    /** Arrêt immédiat : l'image disparaît, le lecteur et la connexion sont libérés. */
    fun stop() {
        url = null
        ready = false
        Bg.main.removeCallbacks(timeout)
        onLoading?.invoke(false)
        if (bound) { bound = false; try { ctx.unbindService(connection) } catch (_: Exception) {} }
        view.animate().cancel()
        view.alpha = 0f
        val mp = player ?: run { surface?.release(); surface = null; return }
        player = null
        try { mp.setOnInfoListener(null); mp.setOnErrorListener(null); mp.setOnPreparedListener(null) } catch (_: Exception) {}
        // release() peut prendre quelques millisecondes : hors du fil principal.
        Bg.decode.execute { try { mp.reset(); mp.release() } catch (_: Exception) {} }
        surface?.release(); surface = null
        videoW = 0; videoH = 0
    }

    /** Recadrage au centre (comme l'image) dans la zone de la vue. */
    private fun fit() {
        val vw = view.width.toFloat(); val vh = view.height.toFloat()
        if (vw == 0f || vh == 0f || videoW == 0 || videoH == 0) return
        val s = maxOf(vw / videoW, vh / videoH)
        val sx = videoW * s / vw; val sy = videoH * s / vh
        view.setTransform(Matrix().apply { setScale(sx, sy, vw / 2, vh / 2) })
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { if (url != null && ready && player == null) open() }
    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = fit()
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { stop(); return true }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}

    companion object {
        private const val TAG = "NixPreview"
        const val PACKAGE = "tv.nextv.app"
        /** Service d'aperçu de NixTV (contrat v2.1) : `tv.nextv.launcher.PreviewService`. */
        const val ACTION_PREVIEW = "tv.nextv.app.PREVIEW"
        const val TIMEOUT_MS = 8_000L
    }
}
