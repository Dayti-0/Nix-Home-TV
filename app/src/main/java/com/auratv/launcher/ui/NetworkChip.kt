package com.auratv.launcher.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Build

/**
 * Home's network chip: the Wi-Fi network's name, "Ethernet" or "Hors ligne", with a matching glyph;
 * selecting it opens the network settings. Kept current while Home is shown, and [onConnectivityChange]
 * runs whenever the connection changes (e.g. to look for an update once the TV is online).
 */
internal class NetworkChip(
    private val activity: MainActivity,
    private val chip: ChipButton,
    private val onConnectivityChange: () -> Unit,
) {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { update(); onConnectivityChange() }
    }

    fun start() {
        update()
        @Suppress("DEPRECATION")
        activity.registerReceiver(receiver, IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION))
    }

    fun stop() {
        try { activity.unregisterReceiver(receiver) } catch (_: Exception) {}
    }

    fun update() {
        val cm = activity.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        @Suppress("DEPRECATION")
        val net = try { cm?.activeNetworkInfo } catch (_: Exception) { null }
        @Suppress("DEPRECATION")
        val online = net?.isConnected == true
        @Suppress("DEPRECATION")
        val isWifi = online && net?.type == ConnectivityManager.TYPE_WIFI
        fun clean(s: String?) = s?.trim()?.trim('"')?.takeIf { it.isNotEmpty() && it != "<unknown ssid>" && it != "0x" }
        val ssid = if (isWifi) {
            // Android 8.1+ reveals the network name only to apps with location permission (and with
            // location services on); older TVs and some vendors also report it in NetworkInfo.extraInfo.
            clean(try {
                @Suppress("DEPRECATION")
                (activity.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.connectionInfo?.ssid
            } catch (_: Exception) { null }) ?: clean(@Suppress("DEPRECATION") net?.extraInfo)
        } else null
        @Suppress("DEPRECATION")
        val wired = online && net?.type == ConnectivityManager.TYPE_ETHERNET
        chip.text = when { !online -> "Hors ligne"; isWifi -> ssid ?: "Wi-Fi"; wired -> "Ethernet"; else -> "Connecté" }
        chip.glyph = when { !online -> ChipButton.ICON_OFFLINE; isWifi -> ChipButton.ICON_WIFI; else -> ChipButton.ICON_ETHERNET }
        if (isWifi && ssid == null) askForWifiNameOnce()
    }

    /** True if [requestCode] was this chip's permission request; the chip is then refreshed. */
    fun onPermissionResult(requestCode: Int): Boolean {
        if (requestCode != REQ_WIFI_NAME) return false
        update()
        return true
    }

    /**
     * Asks once for the permission Android 8.1+ requires to read the Wi-Fi network's name. Android's
     * own dialog only says "location", so NixTV Home first explains why and that saying no is fine.
     * It uses it for nothing else; declining just keeps the chip saying "Wi-Fi".
     */
    private fun askForWifiNameOnce() {
        if (Build.VERSION.SDK_INT < 27 || activity.topOverlay != null) return
        val perm = Manifest.permission.ACCESS_COARSE_LOCATION
        if (activity.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) return
        val sp = activity.prefs.sp
        if (sp.getBoolean("asked_wifi_name", false)) return
        sp.edit().putBoolean("asked_wifi_name", true).apply()
        activity.openOverlay(ConfirmOverlay(activity, HEADING, MESSAGE, listOf(
            "Continuer" to { try { activity.requestPermissions(arrayOf(perm), REQ_WIFI_NAME) } catch (_: Exception) {} },
            "Passer" to {},
        )))
    }

    companion object {
        private const val REQ_WIFI_NAME = 8
        const val HEADING = "Afficher le nom de votre Wi-Fi ?"
        const val MESSAGE = "Android demande l’autorisation de localisation avant qu’une appli puisse lire le nom de " +
            "votre réseau Wi-Fi. NixTV Home s’en sert uniquement pour afficher ce nom sur l’accueil et n’utilise jamais votre position.\n" +
            "Si vous préférez, choisissez Passer, ou “Ne pas autoriser” à l’écran suivant. NixTV Home fonctionne pareil ; " +
            "le bouton affiche simplement “Wi-Fi”."
    }
}
