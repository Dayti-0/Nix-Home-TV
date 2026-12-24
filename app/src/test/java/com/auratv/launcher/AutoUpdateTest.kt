package com.auratv.launcher

import com.auratv.launcher.update.AutoUpdate
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoUpdateTest {
    private fun release(tag: String, vararg assets: String, pre: Boolean = false) = JSONObject()
        .put("tag_name", tag).put("prerelease", pre)
        .put("assets", JSONArray(assets.map { JSONObject().put("name", it).put("browser_download_url", "https://github.com/x/$it") }))

    @Test fun findsANewerReleaseAndItsChecksum() {
        val r = AutoUpdate.newer(release("v1.0.10", "NixTVHome-1.0.10.apk", "NixTVHome-1.0.10.apk.sha256"), "1.0.9")!!
        assertEquals("1.0.10", r.version)
        assertTrue(r.apk.endsWith("/NixTVHome-1.0.10.apk"))
        assertTrue(r.sha256.endsWith("/NixTVHome-1.0.10.apk.sha256"))
    }

    @Test fun ignoresSameOlderSkippedPreOrIncompleteReleases() {
        val full = arrayOf("NixTVHome-1.0.8.apk", "NixTVHome-1.0.8.apk.sha256")
        assertNull(AutoUpdate.newer(release("v1.0.8", *full), "1.0.8"))
        assertNull(AutoUpdate.newer(release("v1.0.8", *full), "1.1.0"))
        assertNull(AutoUpdate.newer(release("v1.0.8", *full), "1.0.7", skip = "1.0.8"))
        assertNull(AutoUpdate.newer(release("v1.0.8", *full, pre = true), "1.0.7"))
        assertNull("sans .sha256, pas de mise à jour", AutoUpdate.newer(release("v1.0.8", "NixTVHome-1.0.8.apk"), "1.0.7"))
    }

    @Test fun aDownloadCutHalfWayIsRetriedAfterAWhileNotSixHoursLater() {
        val h = 3_600_000L
        val now = 1_796_067_660_000L
        assertTrue("première recherche depuis l'allumage", AutoUpdate.isDue(now, now - 2 * h, uptimeMs = h))
        assertFalse("déjà cherché il y a 1 h", AutoUpdate.isDue(now, now - h, uptimeMs = 10 * h))
        assertTrue("6 h plus tard", AutoUpdate.isDue(now, now - 7 * h, uptimeMs = 10 * h))
        assertTrue("horloge de la télé remise à l'heure", AutoUpdate.isDue(now, now + 48 * h, uptimeMs = 10 * h))
        // Téléchargement coupé : la recherche n'est pas notée comme faite, mais on laisse passer 15 min.
        assertFalse(AutoUpdate.isDue(now, now - 7 * h, uptimeMs = 10 * h, sinceCutMs = 60_000L))
        assertTrue(AutoUpdate.isDue(now, now - 7 * h, uptimeMs = 10 * h, sinceCutMs = 16 * 60_000L))
    }

    @Test fun readsSha256Files() {
        val hex = "0123456789abcdef".repeat(4)
        assertEquals(hex, AutoUpdate.parseSha256("${hex.uppercase()}  NixTVHome-1.0.8.apk\n"))
        assertNull(AutoUpdate.parseSha256("introuvable"))
    }
}
