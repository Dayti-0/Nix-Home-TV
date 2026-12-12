package com.auratv.launcher

import android.graphics.Bitmap
import android.graphics.Color
import com.auratv.launcher.wallpaper.SoftWallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SoftWallpaperTest {
    private fun luma(c: Int) = (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255

    @Test fun theWallpaperIsSoftenedAndNeverTooBright() {
        // Moitié gauche noire, moitié droite blanche : un bord net, et une image trop claire en moyenne.
        val src = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
        for (y in 0 until 36) for (x in 0 until 64) src.setPixel(x, y, if (x < 32) Color.BLACK else Color.WHITE)

        val out = SoftWallpaper.of(src)!!
        assertEquals(64, out.width); assertEquals(36, out.height)
        val mean = (0 until 64).sumOf { x -> luma(out.getPixel(x, 18)) } / 64
        assertTrue("luminosité moyenne gardée sous ${SoftWallpaper.MAX_MEAN_LUMA} ($mean)", mean <= SoftWallpaper.MAX_MEAN_LUMA + 0.02)
        val left = luma(out.getPixel(31, 18)); val right = luma(out.getPixel(32, 18))
        assertTrue("le bord est adouci par le flou ($left, $right)", left > 0.02 && right - left < 0.3)
        assertEquals("opaque", 0xFF, Color.alpha(out.getPixel(10, 10)))
    }

    @Test fun nothingToShowGivesNullNotACrash() {
        assertNull(SoftWallpaper.of(null))
        val recycled = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { recycle() }
        assertNull(SoftWallpaper.of(recycled))
        // Une image non modifiable (format 565, comme certaines photos décodées) est recopiée.
        assertNotNull(SoftWallpaper.of(Bitmap.createBitmap(16, 9, Bitmap.Config.RGB_565)))
    }

    @Test fun theSizeFollowsTheScreenAndTheMemory() {
        val (w, h) = SoftWallpaper.size(1920, 1080, lowRam = false)
        val (lw, lh) = SoftWallpaper.size(1920, 1080, lowRam = true)
        assertTrue("petite image calculée ($w × $h)", w in 200..700 && h in 100..400)
        assertTrue("plus petite sur une télé à peu de mémoire", lw < w && lh < h)
    }
}
