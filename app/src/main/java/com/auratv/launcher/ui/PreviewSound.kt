package com.auratv.launcher.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import com.auratv.launcher.util.Bg

/**
 * Le son de l'aperçu d'une chaîne ([PreviewPlayer]).
 *
 * Il ne vient qu'avec l'image, en fondu, et seulement si Android le donne : le lanceur demande le
 * son « pour un moment » (une musique qui jouait en fond se met en pause le temps de l'aperçu et
 * reprend après). Une autre appli qui prend le son (assistant vocal, appel, NixTV qui s'ouvre) le
 * coupe aussitôt ; une notification le baisse seulement, le temps qu'elle passe. [stop] le rend à
 * Android.
 *
 * [setVolume] reçoit le volume du lecteur (0 à 1) ; tout se passe sur le fil principal.
 */
internal class PreviewSound(context: Context, private val setVolume: (Float) -> Unit) {

    private val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    /** Android nous a donné le son (et ne l'a pas repris pour de bon). */
    private var focused = false
    /** Volume visé : 0 coupé, [DUCKED] baissé, 1 normal. */
    private var target = 0f
    /** Volume appliqué au lecteur en ce moment. */
    private var level = 0f
    private var fadeFrom = 0f
    private var fadeStart = 0L
    private var fadeMs = 0L

    /** Le son est donné et pas coupé (il peut encore être en train de monter). */
    val audible get() = focused && target > 0f

    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        if (!focused) return@OnAudioFocusChangeListener
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> fadeTo(1f, FADE_IN_MS)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> fadeTo(DUCKED, DUCK_MS)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> fadeTo(0f, 0)
            // Une autre appli garde le son : l'aperçu reste muet jusqu'à son arrêt.
            AudioManager.AUDIOFOCUS_LOSS -> { fadeTo(0f, 0); abandon() }
        }
    }

    private val request: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= 26)
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(ATTRIBUTES)
            .setOnAudioFocusChangeListener(listener, Bg.main)
            .setWillPauseWhenDucked(false)
            .build()
    else null

    private val step = object : Runnable {
        override fun run() {
            val t = if (fadeMs <= 0) 1f else ((SystemClock.uptimeMillis() - fadeStart).toFloat() / fadeMs).coerceIn(0f, 1f)
            // Courbe au carré : le fondu s'entend régulier (l'oreille suit le volume en décibels).
            level = if (target >= fadeFrom) fadeFrom + (target - fadeFrom) * t * t
                else target + (fadeFrom - target) * (1 - t) * (1 - t)
            apply(level)
            if (t < 1f) Bg.main.postDelayed(this, STEP_MS)
        }
    }

    /** Première image de l'aperçu : demande le son à Android, puis le fait monter en fondu. */
    fun start() {
        if (focused) { fadeTo(1f, FADE_IN_MS); return }
        val m = am ?: return
        val granted = try {
            if (Build.VERSION.SDK_INT >= 26) m.requestAudioFocus(request!!)
            else @Suppress("DEPRECATION") m.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        } catch (e: Exception) { AudioManager.AUDIOFOCUS_REQUEST_FAILED }
        if (granted != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return // un appel, un assistant… : l'aperçu reste muet
        focused = true
        fadeTo(1f, FADE_IN_MS)
    }

    /** Silence immédiat et son rendu à Android (aperçu arrêté, ou réglage coupé). */
    fun stop() {
        fadeTo(0f, 0)
        abandon()
    }

    private fun abandon() {
        if (!focused) return
        focused = false
        val m = am ?: return
        try {
            if (Build.VERSION.SDK_INT >= 26) m.abandonAudioFocusRequest(request!!)
            else @Suppress("DEPRECATION") m.abandonAudioFocus(listener)
        } catch (_: Exception) {}
    }

    private fun fadeTo(to: Float, ms: Long) {
        Bg.main.removeCallbacks(step)
        target = to
        fadeFrom = level
        fadeStart = SystemClock.uptimeMillis()
        fadeMs = ms
        step.run()
    }

    private fun apply(v: Float) { try { setVolume(v) } catch (_: Exception) {} }

    companion object {
        /** Son d'un programme télé, comme celui de NixTV. */
        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        /** Volume pendant une notification (environ −10 dB). */
        const val DUCKED = 0.3f
        const val FADE_IN_MS = 800L
        private const val DUCK_MS = 250L
        private const val STEP_MS = 30L
    }
}
