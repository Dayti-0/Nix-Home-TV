package com.auratv.launcher

import com.auratv.launcher.settings.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// 28 : la télé TCL UnionTV (Android TV 9) ; 34 : les télés récentes.
@Config(sdk = [28, 34], application = android.app.Application::class)
class PrefsBackupTest {

    @Test fun restoreBringsBackTheSettingsButKeepsWhatBelongsToThisTv() {
        val p = Prefs(RuntimeEnvironment.getApplication())
        p.themeId = "midnight"
        p.favorites = listOf("a/A", "b/B")
        p.sp.edit().putBoolean("asked_wifi_name_precise", true).putString("profile_label", "Cette télé").commit()
        p.updateCheckedAt = 123L
        val backup = p.toJson()
        val values = backup.getJSONObject("values")
        assertTrue(values.has("theme"))
        assertFalse("les questions déjà posées ne voyagent pas d'une télé à l'autre", values.has("asked_wifi_name_precise"))
        assertFalse(values.has("profile_label"))
        assertFalse(values.has("update_checked_at"))

        // Réglages modifiés puis sauvegarde restaurée.
        p.themeId = "warm"
        p.favorites = listOf("c/C")
        p.sp.edit().putBoolean("old_removed_option", true).commit() // reste d'une ancienne version
        p.restoreJson(backup)
        assertEquals("midnight", p.themeId)
        assertEquals(listOf("a/A", "b/B"), p.favorites)
        assertFalse(p.sp.contains("old_removed_option"))
        // Propre à cette télé : intact.
        assertTrue(p.sp.getBoolean("asked_wifi_name_precise", false))
        assertEquals("Cette télé", p.sp.getString("profile_label", null))
        assertEquals(123L, p.updateCheckedAt)
    }

    @Test fun aNewVersionIsAnnouncedOnceAndAFirstInstallSaysNothing() {
        val p = Prefs(RuntimeEnvironment.getApplication())
        val update = com.auratv.launcher.update.AutoUpdate
        assertEquals(null, update.updateNotice(p, "1.0.11")) // première installation
        assertEquals(null, update.updateNotice(p, "1.0.11")) // même version : rien
        assertEquals("NixTV Home a été mis à jour\u00A0: version 1.0.12", update.updateNotice(p, "1.0.12"))
        assertEquals(null, update.updateNotice(p, "1.0.12")) // une seule fois
        assertEquals(null, update.updateNotice(p, "1.0.9")) // retour en arrière : pas de « mise à jour »
        assertFalse("propre à la télé", p.toJson().getJSONObject("values").has(update.KEY_LAST_VERSION))
    }
}
