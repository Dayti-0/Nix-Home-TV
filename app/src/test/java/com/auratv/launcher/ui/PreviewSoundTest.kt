package com.auratv.launcher.ui

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Looper
import android.view.TextureView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioManager
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.time.Duration

/**
 * Le son de l'aperçu d'une chaîne : il vient avec la première image, en fondu, seulement quand
 * Android le donne ; une autre appli qui prend le son le coupe ; il est rendu à l'arrêt.
 * Android 9 (Fire TV Stick Lite) et 14 : les deux façons de demander le son.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34])
class PreviewSoundTest {

    private val ctx get() = RuntimeEnvironment.getApplication()
    private val audio: ShadowAudioManager get() = shadowOf(ctx.getSystemService(AudioManager::class.java))

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Un aperçu lancé comme par le bandeau : lien au service de NixTV, surface, lecteur prêt. */
    private fun preview(sound: Boolean = true): PreviewPlayer {
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(URL), ShadowMediaPlayer.MediaInfo(600_000, 0))
        val p = PreviewPlayer(TextureView(ctx)).apply { withSound = { sound } }
        p.start(URL)
        idle(50) // NixTV répond au lien
        p.onSurfaceTextureAvailable(SurfaceTexture(0), 1280, 720)
        idle(50) // lecteur prêt
        assertNotNull("le lecteur est ouvert", p.mediaPlayer)
        return p
    }

    private fun volume(p: PreviewPlayer) = shadowOf(p.mediaPlayer!!).leftVolume

    private fun firstImage(p: PreviewPlayer) =
        shadowOf(p.mediaPlayer!!).invokeInfoListener(MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START, 0)

    private fun assertGivenBack(request: ShadowAudioManager.AudioFocusRequest) {
        if (android.os.Build.VERSION.SDK_INT >= 26) assertSame(request.audioFocusRequest, audio.lastAbandonedAudioFocusRequest)
        else assertSame(request.listener, audio.lastAbandonedAudioFocusListener)
    }

    @Test fun theSoundComesWithTheFirstImageInAFadeAndIsGivenBackAtStop() {
        val p = preview()
        val mp = p.mediaPlayer!!
        assertEquals("son d'un programme télé", AudioAttributes.USAGE_MEDIA, shadowOf(mp).audioAttributes.usage)
        assertNull("pas de son tant que l'écran est vide", audio.lastAudioFocusRequest)
        assertEquals(0f, volume(p), 0f)

        firstImage(p)
        val request = audio.lastAudioFocusRequest
        assertNotNull("le son est demandé à Android à la première image", request)
        assertEquals("pour un moment : une musique en fond reprend après", AudioManager.AUDIOFOCUS_GAIN_TRANSIENT, request.durationHint)
        idle(200)
        assertTrue("fondu en cours (${volume(p)})", volume(p) > 0f && volume(p) < 1f)
        idle(1000)
        assertEquals("fondu fini : volume normal", 1f, volume(p), 0f)
        assertTrue(p.isAudible)

        p.stop()
        assertEquals("silence immédiat à l'arrêt", 0f, shadowOf(mp).leftVolume, 0f)
        assertGivenBack(request)
        assertFalse(p.isAudible)
    }

    @Test fun anotherAppTakingTheSoundSilencesThePreview() {
        val p = preview()
        firstImage(p)
        idle(1200)
        val request = audio.lastAudioFocusRequest
        val listener = request.listener

        // Assistant vocal, appel : coupé tout de suite, puis rendu quand il a fini.
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertEquals(0f, volume(p), 0f)
        assertFalse(p.isAudible)
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        idle(1200)
        assertEquals(1f, volume(p), 0f)

        // Notification : baissé seulement, le temps qu'elle passe.
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        idle(500)
        assertEquals(PreviewSound.DUCKED, volume(p), 0.001f)
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        idle(1200)
        assertEquals(1f, volume(p), 0f)

        // Une autre appli garde le son (NixTV qui s'ouvre) : muet jusqu'à la fin de l'aperçu.
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS)
        assertEquals(0f, volume(p), 0f)
        assertGivenBack(request)
        listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        idle(1200)
        assertEquals("rien ne revient sans nouvelle demande", 0f, volume(p), 0f)
        p.stop()
    }

    @Test fun theSoundSettingAppliesAtOnceAndARefusalKeepsThePreviewMuted() {
        var sound = false
        val p = preview(sound = false).apply { withSound = { sound } }
        firstImage(p)
        idle(1200)
        assertNull("réglage coupé : le son n'est pas demandé", audio.lastAudioFocusRequest)
        assertEquals(0f, volume(p), 0f)

        // Réglage remis pendant l'aperçu : le son vient tout de suite, en fondu.
        sound = true
        p.soundChanged()
        val request = audio.lastAudioFocusRequest
        assertNotNull(request)
        idle(1200)
        assertEquals(1f, volume(p), 0f)
        // Et recoupé : silence, son rendu.
        sound = false
        p.soundChanged()
        assertEquals(0f, volume(p), 0f)
        assertGivenBack(request)
        p.stop()

        // Android refuse le son (un appel en cours) : l'aperçu reste muet, l'image continue.
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        val q = preview()
        firstImage(q)
        idle(1200)
        assertEquals(0f, volume(q), 0f)
        assertFalse(q.isAudible)
        assertTrue("l'aperçu continue", q.isPlaying)
        q.stop()
    }

    @Test fun aStreamThatEndsLeavesNoFrozenPicture() {
        val p = preview()
        var failed = 0
        p.onFailed = { failed++ }
        firstImage(p)
        idle(1200)
        val request = audio.lastAudioFocusRequest
        shadowOf(p.mediaPlayer!!).invokeCompletionListener() // NixTV a coupé le flux
        assertFalse("lecteur libéré", p.isPlaying)
        assertNull(p.currentUrl)
        assertEquals("le bandeau reprend son image", 1, failed)
        assertGivenBack(request)
    }

    companion object {
        const val URL = "http://127.0.0.1:8765/apercu/jeton/100"
    }
}
