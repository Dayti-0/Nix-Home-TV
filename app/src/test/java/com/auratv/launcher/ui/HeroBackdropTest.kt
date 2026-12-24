package com.auratv.launcher.ui

import android.graphics.Bitmap
import android.os.Looper
import android.widget.ImageView
import com.auratv.launcher.nixtv.NixItem
import com.auratv.launcher.util.Bg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/** Le grand fond de l'accueil : ses fondus et l'affiche qui arrive en retard. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], qualifiers = "w960dp-h540dp-land-xhdpi")
class HeroBackdropTest {

    /** Les animations avancent image par image, comme à l'écran (sinon Robolectric les finit d'un coup). */
    @Before fun realFrames() {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    private fun idle(ms: Long) = repeat((ms / 10).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10)) }
    private fun picture() = Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF405060.toInt()) }
    private fun HeroBackdrop.alphas() = (0 until childCount).map { getChildAt(it) }.filterIsInstance<ImageView>().map { it.alpha }

    @Test fun clearingInTheMiddleOfAFadeLeavesNoOldPictureBehind() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val h = HeroBackdrop(a)
        a.addContentView(h, android.view.ViewGroup.LayoutParams(960, 540))
        h.show(picture(), 400); idle(600)
        assertEquals(listOf(0f, 1f), h.alphas().sorted())
        h.show(picture(), 400); idle(150)
        assertTrue("fondu en cours", h.alphas().any { it > 0f && it < 1f })
        h.show(null, 300); idle(600)
        assertEquals("plus aucune image", listOf(0f, 0f), h.alphas())
        // Et une image de nouveau, seule.
        h.show(picture(), 400); idle(600)
        assertEquals(listOf(0f, 1f), h.alphas().sorted())
    }

    @Test fun aPosterThatArrivesLateStillFillsTheBackground() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val h = HeroBackdrop(a)
        val hero = NixHero(a, h, previewAllowed = { false }, keyOf = { "carte" })
        val film = NixItem(1, "film", "Rivages", image = "content://tv.nextv.app.launcher/image/affiche/9", target = "film:9")
        val cell = TileCell(a, null, TileView.KIND_APP)
        cell.media = film
        cell.nixArt = NixCardArt(cell.tile, film)
        fun settle() { idle(500); Bg.decode.submit {}.get(); idle(500) }
        hero.scheduleBackdrop(cell); settle()
        assertFalse("affiche pas encore téléchargée", h.hasImage)
        cell.nixArt!!.image = picture()
        hero.scheduleBackdrop(cell); settle()
        assertTrue("elle arrive : le fond vient avec elle", h.hasImage)
    }
}
