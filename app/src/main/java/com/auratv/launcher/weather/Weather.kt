package com.auratv.launcher.weather

import android.content.Context
import com.auratv.launcher.settings.Prefs
import com.auratv.launcher.util.Bg
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Météo discrète en haut de l'accueil (Open-Meteo : gratuit, sans compte ni clé). Désactivée tant
 * qu'aucune ville n'est choisie dans Paramètres › Accueil. Seuls le nom de la ville et ses
 * coordonnées sont envoyés ; actualisée au plus toutes les 30 minutes.
 */
object Weather {
    private const val MAX_AGE_MS = 30 * 60_000L

    /** Texte affiché, ex. « 12° · Nuageux », ou "" si rien à montrer (ville non choisie, trop ancien). */
    fun label(p: Prefs): String {
        if (p.weatherCity.isEmpty() || p.weatherFetchedAt == 0L) return ""
        if (System.currentTimeMillis() - p.weatherFetchedAt > 6 * MAX_AGE_MS) return ""
        return "${p.weatherTemp}°  ·  ${describe(p.weatherCode)}"
    }

    /** Actualise si besoin, hors du fil principal ; [done] est appelé sur le fil principal si ça a changé. */
    fun refreshIfStale(ctx: Context, p: Prefs, force: Boolean = false, done: () -> Unit) {
        val city = p.weatherCity
        if (city.isEmpty()) return
        if (!force && System.currentTimeMillis() - p.weatherFetchedAt < MAX_AGE_MS) return
        Bg.apps.execute {
            try {
                var lat = p.weatherLat; var lon = p.weatherLon
                if (p.weatherResolvedCity != city || (lat == 0f && lon == 0f)) {
                    val geo = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=fr&name=" +
                        URLEncoder.encode(city, "UTF-8"))
                    val r = geo.optJSONArray("results")?.optJSONObject(0) ?: return@execute
                    lat = r.getDouble("latitude").toFloat(); lon = r.getDouble("longitude").toFloat()
                    p.weatherLat = lat; p.weatherLon = lon; p.weatherResolvedCity = city
                }
                val cur = get("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code&latitude=$lat&longitude=$lon")
                    .getJSONObject("current")
                p.weatherTemp = Math.round(cur.getDouble("temperature_2m")).toInt()
                p.weatherCode = cur.getInt("weather_code")
                p.weatherFetchedAt = System.currentTimeMillis()
                Bg.main.post(done)
            } catch (_: Exception) { /* hors ligne : on garde la dernière valeur */ }
        }
    }

    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 6_000; c.readTimeout = 8_000
            return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }

    /** Codes météo WMO → mot court en français. */
    fun describe(code: Int): String = when (code) {
        0 -> "Ensoleillé"
        1, 2 -> "Éclaircies"
        3 -> "Nuageux"
        45, 48 -> "Brouillard"
        in 51..57 -> "Bruine"
        in 61..67, in 80..82 -> "Pluie"
        in 71..77, 85, 86 -> "Neige"
        in 95..99 -> "Orage"
        else -> "—"
    }
}
