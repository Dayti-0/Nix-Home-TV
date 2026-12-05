package com.auratv.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import com.auratv.launcher.apps.drawScaled
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
// 28 : la télé TCL UnionTV (Android TV 9) ; 34 : les télés récentes.
@Config(sdk = [28, 34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TileArtworkTest {
    /** A 640×360 white banner with a red logo placed by 200/120 px margins (a layer-list banner). */
    private fun xmlBanner() = LayerDrawable(arrayOf(
        GradientDrawable().apply { setColor(Color.WHITE); setSize(640, 360) },
        GradientDrawable().apply { setColor(Color.RED) },
    )).apply { setLayerInset(1, 200, 120, 200, 120) }

    @Test fun xmlBannerKeepsItsLogoOnASmallCard() {
        val card = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        drawScaled(xmlBanner(), Canvas(card), 0, 0, 320, 180)
        assertEquals("le logo est au centre de la carte", Color.RED, card.getPixel(160, 90))
        assertEquals("le fond reste blanc", Color.WHITE, card.getPixel(10, 10))
    }

    @Test fun drawableWithoutSizeFillsTheBox() {
        val card = Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888)
        drawScaled(GradientDrawable().apply { setColor(Color.BLUE) }, Canvas(card), 0, 0, 32, 18)
        assertEquals(Color.BLUE, card.getPixel(31, 17))
    }
}
