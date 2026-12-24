package com.auratv.launcher.settings

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * All user preferences. Stored locally in a single SharedPreferences file.
 * No accounts, no telemetry, no network.
 */
class Prefs(context: Context) {
    val sp: SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val backupTypes = mutableMapOf("bg_solid_062" to "b", KEY_PHOTO_BACKGROUND to "b")

    // Wallpaper
    var wallpaperType by str("wp_type", TYPE_IMAGE)
    var wallpaperId by str("wp_id", DEFAULT_WALLPAPER)
    var videoPath by str("wp_video", "")
    var rotationMinutes by int("wp_rotate_min", 30)
    var lastWallpaperChange by long("wp_last_change", 0L)
    var importedWallpapers by list("wp_imported")
    var dimPercent by int("dim", 20)

    // Motion
    var uiAnimSpeed by int("ui_anim", 1)

    // Appearance
    var themeId by str("theme", "nixtv")
    var accentColor by int("accent", 0)
    var iconSize by int("icon_size", 1)
    var showLabels by bool("labels", false)
    var showClock by bool("clock", true)
    var clockFormat by int("clock_format", 2) // 0 system, 1 = 12h, 2 = 24h (NixTV Home : 24 h)
    var showDate by bool("date", true)

    // NixTV
    /** Rangées NixTV (chaînes favorites, Reprendre, matchs) en haut de l'accueil. */
    var nixRows by bool("nix_rows", true)
    /**
     * Grande image de l'élément sélectionné (fond d'un film, image du programme) et aperçu vidéo derrière l'accueil.
     * Une appli, ou une chaîne sans image, laisse voir le fond choisi (1.0.25 : plus de logo ni de bannière flouté).
     */
    var heroBackdrop by bool("hero_backdrop", true)
    /** Aperçu vidéo d'une chaîne restée sélectionnée (contrat NixTV v2). */
    var nixPreview by bool("nix_preview", true)
    /** Son de cet aperçu (en fondu, à la première image). */
    var nixPreviewSound by bool("nix_preview_sound", true)
    /** Rangée « Dernières chaînes » : les chaînes regardées récemment dans NixTV (contrat v3). */
    var nixRecentRow by bool("nix_recent_row", true)
    /** Météo : ville choisie (vide = pas de météo) et dernière valeur reçue. */
    var weatherCity by str("weather_city", "")
    var weatherResolvedCity by str("weather_resolved", "")
    /** Lieu trouvé pour cette ville, ex. « Valence, Auvergne-Rhône-Alpes, France » (affiché dans les paramètres). */
    var weatherPlace by str("weather_place", "")
    var weatherLat by float("weather_lat", 0f)
    var weatherLon by float("weather_lon", 0f)
    var weatherTemp by int("weather_temp", 0)
    var weatherCode by int("weather_code", -1)
    /** Il fait jour dans cette ville (« Ensoleillé » le jour, « Ciel dégagé » la nuit). */
    var weatherDay by bool("weather_day", true)
    /** Températures la plus basse et la plus haute du jour ; [NO_TEMP] tant qu'on ne les a pas reçues. */
    var weatherMin by int("weather_min", NO_TEMP)
    var weatherMax by int("weather_max", NO_TEMP)
    var weatherFetchedAt by long("weather_at", 0L)

    // Home & apps
    /** Release launcher artwork caches after leaving Home. */
    var keepTvLight by bool("keep_light", context.resources.getBoolean(com.auratv.launcher.R.bool.def_keep_tv_light))

    // Screensaver (Android starts it after the idle time set in its own Screen saver settings).
    var screensaverSource by int("ss_source", 0)
    var screensaverFetchedAt by long("ss_fetched_at", 0L)
    var screensaverFetchedSource by int("ss_fetched_source", -1)
    var showAppsRow by bool("apps_row", false)
    /** The app last opened from Aura: Home returns focus to its card (survives Aura being killed). */
    var lastLaunchedKey by str("last_launched", "")

    // Home button redirect (Fire OS). Off by default so it never competes with an existing helper.
    var redirectEnabled by bool("redirect_enabled", false)
    var openAfterRestart by bool("open_after_restart", false)
    var redirectSpeed by int("redirect_speed", 1)
    var redirectDoublePress by bool("redirect_double_press", true)
    var redirectResident by bool("redirect_resident", true)
    var redirectCover by bool("redirect_cover", false)
    var redirectLog by list("redirect_log")
    var showSystemApps by bool("system_apps", false)
    var autoAddNew by bool("auto_add", true)
    var allAppsSort by int("all_sort", 0) // 0 A–Z, 1 recently installed
    var favorites by list("favorites")
    var favoritesSeeded by bool("favorites_seeded", false)
    var hidden by list("hidden")
    var knownApps by list("known_apps")

    var videoWarningShown by bool("video_warning_shown", false)
    /** The first-start "Faire de NixTV Home l’écran d’accueil" prompt was answered (or dismissed) once. */
    var homePromptAnswered by bool("home_prompt_answered", false)

    /**
     * La proposition « sans ordinateur » (débogage USB, 1.0.22) a été vue une fois au démarrage. Propre à la télé :
     * pas dans la sauvegarde.
     */
    var homePromptAdbOffered: Boolean
        get() = sp.getBoolean("home_prompt_adb_offered", false)
        set(v) { sp.edit().putBoolean("home_prompt_adb_offered", v).apply() }

    /**
     * Accueils de la télé mis en pause par NixTV Home (par le débogage USB) : à rallumer pour revenir en arrière.
     * Propre à la télé : pas dans la sauvegarde.
     */
    var pausedHomes: List<String>
        get() = sp.getString(KEY_PAUSED_HOMES, "").orEmpty().split('\n').filter { it.isNotEmpty() }
        set(v) { sp.edit().putString(KEY_PAUSED_HOMES, v.distinct().joinToString("\n")).apply() }

    /** Mise à jour automatique depuis GitHub (au démarrage de la télé, puis toutes les 6 h). */
    var autoUpdate by bool("auto_update", true)
    var updateCheckedAt by long("update_checked_at", 0L)
    /** Version refusée par Android (autre clé de signature) : pas retentée. */
    var updateSkip by str("update_skip", "")

    fun hiddenSet(): Set<String> = hidden.toHashSet()

    // ---------- backup / restore ----------

    fun toJson(): JSONObject {
        val root = JSONObject()
        root.put("format", "aura-tv-backup")
        root.put("version", 1)
        val values = JSONObject()
        for ((k, v) in sp.all) {
            if (k in DEVICE_KEYS) continue
            val typed = JSONObject()
            when (v) {
                is String -> typed.put("t", "s").put("v", v)
                is Int -> typed.put("t", "i").put("v", v)
                is Long -> typed.put("t", "l").put("v", v)
                is Boolean -> typed.put("t", "b").put("v", v)
                is Float -> typed.put("t", "f").put("v", v.toDouble())
                else -> continue
            }
            values.put(k, typed)
        }
        root.put("values", values)
        return root
    }

    /**
     * Returns the number of values restored. Throws on a file that is not an Aura backup. What
     * belongs to this TV ([DEVICE_KEYS]: questions already asked, update checks…) stays as it is.
     */
    fun restoreJson(root: JSONObject): Int {
        require(root.optString("format") == "aura-tv-backup") { "Ce n’est pas une sauvegarde NixTV Home" }
        require(root.optInt("version", 1) == 1) { "Version de sauvegarde non prise en charge" }
        val values = root.getJSONObject("values")
        val e = sp.edit()
        for (k in sp.all.keys) if (k !in DEVICE_KEYS) e.remove(k)
        var n = 0
        for (k in values.keys()) {
            if (k in DEVICE_KEYS) continue
            val type = backupTypes[k] ?: continue
            val o = values.getJSONObject(k)
            require(o.getString("t") == type) { "Valeur invalide pour $k" }
            when (o.getString("t")) {
                "s" -> e.putString(k, o.getString("v"))
                "i" -> e.putInt(k, o.getInt("v"))
                "l" -> e.putLong(k, o.getLong("v"))
                "b" -> e.putBoolean(k, o.getBoolean("v"))
                "f" -> e.putFloat(k, o.getDouble("v").toFloat())
                else -> continue
            }
            n++
        }
        e.apply()
        return n
    }

    /**
     * Tout revient par défaut, sauf les accueils de la télé mis en pause : oubliés, « Remettre l’accueil de la télé »
     * ne saurait plus lesquels rallumer.
     */
    fun resetAll() {
        val paused = pausedHomes
        // Le fond par défaut est déjà la photo de la 1.0.25 : ne pas l'imposer de nouveau au prochain démarrage.
        sp.edit().clear().putBoolean(KEY_PHOTO_BACKGROUND, true).apply()
        if (paused.isNotEmpty()) pausedHomes = paused
    }

    // ---------- delegates ----------

    private fun str(key: String, def: String) = object : ReadWriteProperty<Any, String> {
        override fun getValue(thisRef: Any, property: KProperty<*>) = sp.getString(key, def) ?: def
        override fun setValue(thisRef: Any, property: KProperty<*>, value: String) =
            sp.edit().putString(key, value).apply()
    }.also { backupTypes[key] = "s" }

    private fun int(key: String, def: Int) = object : ReadWriteProperty<Any, Int> {
        override fun getValue(thisRef: Any, property: KProperty<*>) = sp.getInt(key, def)
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Int) =
            sp.edit().putInt(key, value).apply()
    }.also { backupTypes[key] = "i" }

    private fun long(key: String, def: Long) = object : ReadWriteProperty<Any, Long> {
        override fun getValue(thisRef: Any, property: KProperty<*>) = sp.getLong(key, def)
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Long) =
            sp.edit().putLong(key, value).apply()
    }.also { backupTypes[key] = "l" }

    private fun bool(key: String, def: Boolean) = object : ReadWriteProperty<Any, Boolean> {
        override fun getValue(thisRef: Any, property: KProperty<*>) = sp.getBoolean(key, def)
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Boolean) =
            sp.edit().putBoolean(key, value).apply()
    }.also { backupTypes[key] = "b" }

    private fun float(key: String, def: Float) = object : ReadWriteProperty<Any, Float> {
        override fun getValue(thisRef: Any, property: KProperty<*>) = sp.getFloat(key, def)
        override fun setValue(thisRef: Any, property: KProperty<*>, value: Float) =
            sp.edit().putFloat(key, value).apply()
    }.also { backupTypes[key] = "f" }

    /** Ordered string list stored newline-separated (keys never contain newlines). */
    private fun list(key: String) = object : ReadWriteProperty<Any, List<String>> {
        override fun getValue(thisRef: Any, property: KProperty<*>): List<String> =
            sp.getString(key, "").orEmpty().split('\n').filter { it.isNotEmpty() }

        override fun setValue(thisRef: Any, property: KProperty<*>, value: List<String>) =
            sp.edit().putString(key, value.joinToString("\n")).apply()
    }.also { backupTypes[key] = "s" }

    companion object {
        const val FILE = "aura_prefs"
        const val TYPE_IMAGE = "image"
        const val TYPE_VIDEO = "video"
        /** Ambient glow in the focused app's colour (no wallpaper image at all). */
        const val TYPE_GLOW = "glow"
        /** One flat colour: nothing to decode, animate or redraw (the default from 0.6.2 to 1.0.24). */
        const val TYPE_SOLID = "solid"
        /** Fond de l'accueil depuis 1.0.25 : photo immobile, légèrement floutée (l'aurore, sombre en bas sous les rangées). */
        const val DEFAULT_WALLPAPER = "asset:aurora.jpg"
        /** Le fond photo de la 1.0.25 a été mis en place une fois (un autre fond choisi depuis reste). */
        const val KEY_PHOTO_BACKGROUND = "bg_photo_125"
        private const val KEY_PAUSED_HOMES = "paused_homes"
        const val NO_TEMP = Int.MIN_VALUE
        /** This TV's own state: never written to a backup, kept as it is by a restore. */
        private val DEVICE_KEYS = setOf("known_apps", "wp_last_change", "redirect_log", "launch_history", "last_launched",
            "update_checked_at", "update_skip", "profile_applied_v1", "profile_label", "home_step_started",
            "asked_wifi_name", "asked_wifi_name_precise", "asked_wifi_location_on", "last_version_started",
            "wifi_name_answered", "wifi_location_answered", "home_prompt_adb_offered", "home_takeover_waiting", KEY_PAUSED_HOMES)

        /** Multiplier for UI animation durations: Relaxed, Normal, Quick, Off. */
        val UI_ANIM_FACTORS = floatArrayOf(1.4f, 1.0f, 0.65f, 0f)
    }
}
