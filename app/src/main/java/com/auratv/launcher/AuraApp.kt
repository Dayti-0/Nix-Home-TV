package com.auratv.launcher

import android.app.Application
import android.content.ComponentCallbacks2
import com.auratv.launcher.apps.AppRepository
import com.auratv.launcher.apps.TileCache
import com.auratv.launcher.settings.Prefs
import com.auratv.launcher.util.Dp

class AuraApp : Application() {
    lateinit var prefs: Prefs
    lateinit var repo: AppRepository
    lateinit var tiles: TileCache

    /** True in the lightweight ":redirect" process, which must stay tiny: no app scan, no caches. */
    var isRedirectProcess = false
        private set

    override fun onCreate() {
        super.onCreate()
        // NixTV Home est entièrement en français : dates et jours aussi, quelle que soit la langue de la télé.
        java.util.Locale.setDefault(java.util.Locale.FRANCE)
        Dp.init(this)
        prefs = Prefs(this)
        isRedirectProcess = currentProcessName().endsWith(":redirect")
        if (isRedirectProcess) return
        // Plantage de l'accueil : noté, et une recherche de mise à jour part hors de l'accueil.
        com.auratv.launcher.update.CrashGuard.install(this)
        forgetRemovedFeatures()
        tiles = TileCache(this)
        repo = AppRepository(this, prefs)
        repo.tileInvalidator = { tiles.invalidatePackage(it) }
        repo.onScanned = { tiles.prune(it) }
        repo.registerPackageReceiver()
        forgetLastAppOnStandby()
        com.auratv.launcher.util.StartupTrace.mark("app")
    }

    /**
     * Settings of removed features (kids mode, remote button shortcuts) and outdated flags (Wi-Fi
     * name question) are erased once, so none of it lingers on the TV or in backups; that includes
     * the kids PIN verifier and its Keystore key.
     */
    private fun forgetRemovedFeatures() {
        val family = java.io.File(applicationInfo.dataDir, "shared_prefs/family.xml")
        val stale = REMOVED_KEYS.filter { prefs.sp.contains(it) }
        if (!family.exists() && stale.isEmpty()) return
        com.auratv.launcher.util.Bg.apps.execute {
            // Nothing loads this file any more: deleting it is enough.
            if (android.os.Build.VERSION.SDK_INT >= 24) deleteSharedPreferences("family") else family.delete()
            prefs.sp.edit().apply { stale.forEach { remove(it) } }.apply()
            if (android.os.Build.VERSION.SDK_INT >= 23) try {
                java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("glowhome.family.pin.v1")
            } catch (_: Exception) {}
        }
    }

    /**
     * Home focuses the app you were last using, so OK reopens it after it closes on its own. After
     * the TV has been switched off that looks like the app is about to open by itself (a TCL woke to
     * a big "YouTube" with its card selected), so standby and a fresh boot forget it and Home starts on the first card.
     */
    private fun forgetLastAppOnStandby() {
        // Started within a few minutes of the TV booting: that is a switch-on too.
        if (android.os.SystemClock.elapsedRealtime() < 3 * 60_000L) prefs.lastLaunchedKey = ""
        registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) {
                prefs.lastLaunchedKey = ""
            }
        }, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF))
    }

    private fun currentProcessName(): String = try {
        // Arguments separated (and ended) by NUL bytes: the process name is the first one.
        java.io.File("/proc/self/cmdline").readText().substringBefore('\u0000').trim()
    } catch (e: Exception) { packageName }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (isRedirectProcess) return
        // Keep tiles while merely hidden (fast return to Home); drop them under real pressure.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            tiles.trimMemory()
        }
    }

    private companion object {
        val REMOVED_KEYS = listOf("kids_chip", "kids_scenery", "home_button_mappings", "button_mappings",
            "tried_button", "button_capture_since", "asked_wifi_name", "asked_wifi_name_precise", "asked_wifi_location_on")
    }
}
