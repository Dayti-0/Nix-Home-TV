package com.auratv.launcher.nixtv

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SoftBlurTest {
    private fun luma(c: Int) = (0.2126 * ((c shr 16) and 255) + 0.7152 * ((c shr 8) and 255) + 0.0722 * (c and 255)) / 255

    @Test fun brightBackdropsAreDimmedDarkOnesKept() {
        val white = IntArray(64) { 0xFFFFFFFF.toInt() }
        SoftBlur.dimBright(white)
        assertEquals("un fond blanc ne fait plus que 40 % de luminosité", SoftBlur.MAX_MEAN_LUMA.toDouble(), luma(white[0]), 0.01)
        assertEquals("opacité intacte", 0xFF, white[0] ushr 24)

        val dark = IntArray(64) { 0xFF203048.toInt() }
        val before = dark.copyOf()
        SoftBlur.dimBright(dark)
        assertArrayEquals("un fond sombre n'est pas touché", before, dark)
    }
}
