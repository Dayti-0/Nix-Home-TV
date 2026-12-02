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
 * qu'aucune ville n'est choisie dans Paramètres › NixTV. Seuls le nom de la ville et ses
 * coordonnées sont envoyés ; actualisée au plus toutes les 30 minutes.
 */
object Weather {
    private const val MAX_AGE_MS = 30 * 60_000L
    /** Après un essai sans réponse (hors ligne, ville introuvable), pas de nouvel essai automatique avant 5 min. */
    private const val RETRY_MS = 5 * 60_000L
    @Volatile private var lastTry = 0L

    /** Texte affiché, ex. « 12° · Nuageux », ou "" si rien à montrer (ville non choisie, trop ancien). */
    fun label(p: Prefs): String {
        if (p.weatherCity.isEmpty() || p.weatherFetchedAt == 0L) return ""
        if (System.currentTimeMillis() - p.weatherFetchedAt > 6 * MAX_AGE_MS) return ""
        return "${p.weatherTemp}°  ·  ${describe(p.weatherCode)}"
    }

    /**
     * Actualise si besoin, hors du fil principal ; [done] est appelé sur le fil principal si ça a
     * changé, [notFound] si la ville est inconnue d'Open-Meteo. Appelable chaque minute : sans
     * [force], rien n'est fait tant que la météo a moins de 30 min ou qu'un essai date de moins de 5 min.
     */
    fun refreshIfStale(ctx: Context, p: Prefs, force: Boolean = false, notFound: () -> Unit = {}, done: () -> Unit) {
        if (p.weatherCity.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && (isFresh(p, now) || now - lastTry in 0 until RETRY_MS)) return
        lastTry = now
        Bg.net.execute {
            // Une seule file : une demande déjà servie par la précédente n'interroge pas le réseau.
            val city = p.weatherCity
            if (city.isEmpty() || (!force && isFresh(p, System.currentTimeMillis()))) return@execute
            try {
                var lat = p.weatherLat; var lon = p.weatherLon
                if (p.weatherResolvedCity != city || (lat == 0f && lon == 0f)) {
                    val geo = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=fr&name=" +
                        URLEncoder.encode(city, "UTF-8"))
                    val r = geo.optJSONArray("results")?.optJSONObject(0)
                    if (r == null) { Bg.main.post(notFound); return@execute }
                    lat = r.getDouble("latitude").toFloat(); lon = r.getDouble("longitude").toFloat()
                    p.weatherLat = lat; p.weatherLon = lon; p.weatherResolvedCity = city
                    p.weatherPlace = place(r)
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

    /** « Valence, Auvergne-Rhône-Alpes, France » : de quoi voir qu'Open-Meteo a pris la bonne ville. */
    fun place(r: JSONObject): String = listOf("name", "admin1", "country")
        .map { r.optString(it).trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ")

    /** Météo de la ville choisie reçue il y a moins de 30 min. */
    private fun isFresh(p: Prefs, now: Long) =
        p.weatherResolvedCity == p.weatherCity && now - p.weatherFetchedAt in 0 until MAX_AGE_MS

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
