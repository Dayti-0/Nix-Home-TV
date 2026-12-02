package com.auratv.launcher

import com.auratv.launcher.ui.NetworkChip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkChipTest {
    @Test fun networkNameWithoutAndroidQuotesOrPlaceholders() {
        assertEquals("Maison", NetworkChip.cleanSsid("\"Maison\""))
        assertEquals("Box \"5G\"", NetworkChip.cleanSsid("\"Box \"5G\"\""))
        assertNull(NetworkChip.cleanSsid("<unknown ssid>"))
        assertNull(NetworkChip.cleanSsid("\"\""))
        assertNull(NetworkChip.cleanSsid(null))
    }

    @Test fun longNamesAreShortenedShortOnesKept() {
        assertEquals("Livebox-1A2B", NetworkChip.shortName("Livebox-1A2B"))
        val long = NetworkChip.shortName("Freebox-ABCDEF-Salon-Étage-5GHz")
        assertEquals(22, long.length)
        assertEquals('…', long.last())
    }

    @Test fun signalBarsFollowAndroidsDefaultThresholds() {
        assertEquals(0, NetworkChip.levelFromRssi(-95))
        assertEquals(1, NetworkChip.levelFromRssi(-85))
        assertEquals(2, NetworkChip.levelFromRssi(-70))
        assertEquals(3, NetworkChip.levelFromRssi(-60))
        assertEquals(4, NetworkChip.levelFromRssi(-50))
    }
}
