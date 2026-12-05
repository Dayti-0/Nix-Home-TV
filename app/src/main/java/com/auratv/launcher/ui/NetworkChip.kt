package com.auratv.launcher.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings

/**
 * Home's network chip: the Wi-Fi network's name with its signal bars, "Ethernet" or "Hors ligne";
 * selecting it opens the network settings. Kept current while Home is shown, signal included, and
 * [onConnectivityChange] runs whenever the connection changes (e.g. to look for an update).
 */
internal class NetworkChip(
    private val activity: MainActivity,
    private val chip: ChipButton,
    private val onConnectivityChange: () -> Unit,
) {
    private val wifi get() = activity.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    /** The chip says "Wi-Fi" only because Android hides the network's name. */
    private var nameHidden = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == WifiManager.RSSI_CHANGED_ACTION) {
                if (chip.glyph == ChipButton.ICON_WIFI) chip.level = signalLevel(i.getIntExtra(WifiManager.EXTRA_NEW_RSSI, INVALID_RSSI))
                return
            }
            update()
            if (i.action == ConnectivityManager.CONNECTIVITY_ACTION) onConnectivityChange()
        }
    }

    fun start() {
        update()
        @Suppress("DEPRECATION")
        activity.registerReceiver(receiver, IntentFilter().apply {
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
            addAction(WifiManager.RSSI_CHANGED_ACTION)
        })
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
        @Suppress("DEPRECATION")
        val wired = online && net?.type == ConnectivityManager.TYPE_ETHERNET
        @Suppress("DEPRECATION")
        val info = if (isWifi) try { wifi?.connectionInfo } catch (_: Exception) { null } else null
        // Android 8.1+ reveals the network's name only to apps allowed to use the location (precise
        // location from Android 10) while location is on; some older TVs also report it in extraInfo.
        @Suppress("DEPRECATION")
        val ssid = if (isWifi) cleanSsid(info?.ssid) ?: cleanSsid(net?.extraInfo) else null
        chip.text = when { !online -> "Hors ligne"; isWifi -> ssid?.let(::shortName) ?: "Wi-Fi"; wired -> "Ethernet"; else -> "Connecté" }
        chip.glyph = when { !online -> ChipButton.ICON_OFFLINE; isWifi -> ChipButton.ICON_WIFI; else -> ChipButton.ICON_ETHERNET }
        chip.level = if (isWifi) signalLevel(info?.rssi ?: INVALID_RSSI) else -1
        nameHidden = isWifi && ssid == null
        if (nameHidden) askForWifiName(auto = true)
    }

    /**
     * Selecting the chip while Android hides the network's name explains again how to show it, even
     * after "Passer"; returns false when the caller should simply open the network settings.
     */
    fun onChipClicked(): Boolean = nameHidden && askForWifiName(auto = false)

    /** The system's own 0–4 Wi-Fi level (what its status bar shows), or -1 when unknown. */
    private fun signalLevel(rssi: Int): Int {
        if (rssi <= INVALID_RSSI || rssi >= 0) return -1
        val w = wifi
        return try {
            if (Build.VERSION.SDK_INT >= 30 && w != null) {
                val max = w.maxSignalLevel
                if (max <= 0) levelFromRssi(rssi) else (w.calculateSignalLevel(rssi) * 4 + max / 2) / max
            } else {
                @Suppress("DEPRECATION")
                WifiManager.calculateSignalLevel(rssi, 5)
            }
        } catch (_: Exception) { levelFromRssi(rssi) }
    }

    /** True if [requestCode] was this chip's permission request; the chip is then refreshed. */
    fun onPermissionResult(requestCode: Int): Boolean {
        if (requestCode != REQ_WIFI_NAME) return false
        update()
        return true
    }

    /** Before Android 6, permissions are granted at install time. */
    private fun granted(p: String) = Build.VERSION.SDK_INT < 23 || activity.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** Android 10+ needs the precise location for the network's name; 8.1 and 9 the approximate one. */
    private fun hasNamePermission() = when {
        Build.VERSION.SDK_INT >= 29 -> granted(Manifest.permission.ACCESS_FINE_LOCATION)
        Build.VERSION.SDK_INT >= 27 -> granted(Manifest.permission.ACCESS_COARSE_LOCATION)
        else -> true
    }

    private fun locationOn(): Boolean = Build.VERSION.SDK_INT < 28 ||
        (activity.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.isLocationEnabled != false

    /**
     * Explains what Android requires before it reveals the Wi-Fi network's name: the location
     * permission (Android's own dialog only says "location"), then, if the TV's location is off, to
     * switch it on. Shown by itself until answered ("Continuer", "Passer"): closed with Home or Back,
     * it comes back on the next visit. [auto] false: the chip was selected, so it is offered again
     * whatever the earlier answer, with the Wi-Fi settings as another choice. Returns true if shown.
     */
    private fun askForWifiName(auto: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < 27 || activity.topOverlay != null) return false
        val sp = activity.prefs.sp
        fun answered(key: String) = sp.edit().putBoolean(key, true).apply()
        val wifiSettings = "Réglages Wi-Fi" to { activity.openSystemSettings(Settings.ACTION_WIFI_SETTINGS) }
        val (key, message, choices) = when {
            !hasNamePermission() -> {
                val perms = if (Build.VERSION.SDK_INT >= 29)
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
                Triple(ASKED_PERMISSION, message(), mutableListOf(
                    "Continuer" to {
                        answered(ASKED_PERMISSION)
                        try { activity.requestPermissions(perms, REQ_WIFI_NAME) } catch (_: Exception) {}
                    },
                    "Passer" to { answered(ASKED_PERMISSION) },
                ))
            }
            !locationOn() -> Triple(ASKED_LOCATION, LOCATION_MESSAGE, mutableListOf(
                "Ouvrir les réglages" to { answered(ASKED_LOCATION); openLocationSettings() },
                "Passer" to { answered(ASKED_LOCATION) },
            ))
            else -> return false
        }
        if (auto && sp.getBoolean(key, false)) return false
        if (!auto) choices.add(1, wifiSettings)
        activity.openOverlay(ConfirmOverlay(activity, HEADING, message, choices))
        return true
    }

    private fun openLocationSettings() {
        try {
            activity.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) { activity.openSystemSettings() }
    }

    companion object {
        private const val REQ_WIFI_NAME = 8
        private const val INVALID_RSSI = -127
        /** Set only once answered (1.0.12): earlier keys were set as soon as the question was shown. */
        private const val ASKED_PERMISSION = "wifi_name_answered"
        private const val ASKED_LOCATION = "wifi_location_answered"
        private const val MAX_NAME = 22

        const val HEADING = "Afficher le nom de votre Wi-Fi\u00A0?"
        /**
         * The explanation before Android's location request. Only Android 12+ lets the viewer pick
         * the approximate location, which keeps the name hidden: before that (the TCL's Android 9)
         * there is no such choice to warn about.
         */
        fun message(sdk: Int = Build.VERSION.SDK_INT): String =
            "Android ne donne le nom du réseau Wi-Fi qu’aux applis autorisées à accéder à la position. " +
                "NixTV Home s’en sert uniquement pour afficher ce nom sur l’accueil et n’utilise jamais votre position.\n" +
                (if (sdk >= 31) "Si Android vous laisse choisir, prenez la position exacte\u00A0: avec la position approximative, le nom reste caché. " else "") +
                "Vous pouvez aussi passer\u00A0: le bouton affichera simplement «\u00A0Wi-Fi\u00A0»."
        const val LOCATION_MESSAGE = "La localisation de la télé est désactivée\u00A0: Android cache alors le nom du réseau Wi-Fi " +
            "à toutes les applis. Activez-la dans les réglages de la télé pour le voir sur l’accueil " +
            "(NixTV Home n’utilise jamais votre position)."

        /** The network name without Android's quotes and placeholders, or null when it is hidden. */
        fun cleanSsid(s: String?): String? =
            s?.trim()?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != "0x" }

        /** A long network name is shortened so the chips never run into the clock. */
        fun shortName(ssid: String): String = if (ssid.length <= MAX_NAME) ssid else ssid.take(MAX_NAME - 1).trimEnd() + "…"

        /** AOSP's default thresholds (-88/-77/-66/-55 dBm), used if the system can't rate the signal. */
        fun levelFromRssi(rssi: Int): Int = listOf(-88, -77, -66, -55).count { rssi >= it }
    }
}
