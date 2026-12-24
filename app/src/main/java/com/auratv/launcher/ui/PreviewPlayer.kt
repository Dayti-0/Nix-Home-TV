package com.auratv.launcher.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Matrix
import android.os.IBinder
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.util.Log
import android.view.Surface
import android.view.TextureView
import com.auratv.launcher.util.Bg

/**
 * Aperçu vidéo d'une chaîne dans le grand bandeau (contrat NixTV v2).
 *
 * Un seul MediaPlayer natif dans une TextureView (elle peut se fondre et passer sous les dégradés,
 * contrairement à une SurfaceView). Le lecteur est libéré dès que l'aperçu s'arrête : rien ne
 * reste en mémoire ni connecté. L'image n'apparaît qu'au premier rendu, en fondu, et le son
 * (réglage « Son de l'aperçu », [withSound]) arrive avec elle, en fondu lui aussi : jamais de son
 * sur un écran encore vide (voir [PreviewSound]).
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
    /** Aperçu avec le son (lu à la première image et par [soundChanged]). */
    var withSound: () -> Boolean = { false }
    private val sound = PreviewSound(view.context.applicationContext) { v -> player?.setVolume(v, v) }
    /** La première image est affichée (le son peut venir). */
    private var shown = false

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
    /** Le lecteur natif en cours (tests). */
    internal val mediaPlayer: MediaPlayer? get() = player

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

    private fun open(st: SurfaceTexture? = view.surfaceTexture) {
        val u = url ?: return
        if (st == null) return
        val s = Surface(st).also { surface = it }
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setSurface(s)
            mp.setAudioAttributes(PreviewSound.ATTRIBUTES)
            mp.setVolume(0f, 0f) // le son vient avec l'image (PreviewSound)
            mp.isLooping = false
            mp.setOnPreparedListener { if (player === it) { it.setVolume(0f, 0f); it.start() } }
            mp.setOnVideoSizeChangedListener { _, w, h -> videoW = w; videoH = h; fit() }
            mp.setOnInfoListener { p, what, _ ->
                if (p === player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    Bg.main.removeCallbacks(timeout)
                    shown = true
                    onLoading?.invoke(false)
                    onShown?.invoke()
                    view.animate().alpha(1f).setDuration(Style.dur(500)).setInterpolator(Style.easeOut).start()
                    if (withSound()) sound.start()
                }
                false
            }
            // Un direct ne finit pas : NixTV a coupé le flux. L'image du bandeau revient, au lieu d'une vidéo figée.
            mp.setOnCompletionListener { p -> if (p === player) { stop(); onFailed?.invoke() } }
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

    /** Réglage « Son de l'aperçu » changé pendant un aperçu : le son vient ou se coupe tout de suite. */
    fun soundChanged() {
        if (player == null || !shown) return
        if (withSound()) sound.start() else sound.stop()
    }

    /** Le son de l'aperçu est en train de jouer (tests). */
    val isAudible get() = player != null && sound.audible

    /** Arrêt immédiat : l'image et le son disparaissent, le lecteur et la connexion sont libérés. */
    fun stop() {
        url = null
        ready = false
        shown = false
        sound.stop() // avant de libérer le lecteur : le son se tait et l'autre appli retrouve le sien
        Bg.main.removeCallbacks(timeout)
        onLoading?.invoke(false)
        if (bound) { bound = false; try { ctx.unbindService(connection) } catch (_: Exception) {} }
        view.animate().cancel()
        view.alpha = 0f
        val mp = player ?: run { surface?.release(); surface = null; return }
        player = null
        try { mp.setOnInfoListener(null); mp.setOnErrorListener(null); mp.setOnPreparedListener(null); mp.setOnCompletionListener(null) } catch (_: Exception) {}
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

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { if (url != null && ready && player == null) open(st) }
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
