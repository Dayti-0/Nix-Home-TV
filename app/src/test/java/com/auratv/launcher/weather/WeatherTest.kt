package com.auratv.launcher.weather

import com.auratv.launcher.settings.Prefs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Le texte de la météo, à partir de réponses à la forme de celles d'Open-Meteo (aucun accès au réseau). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeatherTest {
    private val prefs = Prefs(RuntimeEnvironment.getApplication()).apply {
        weatherCity = "Lyon"; weatherResolvedCity = "Lyon"
    }

    private fun answer(temp: Double, code: Int, day: Int, daily: String = "") =
        JSONObject("""{"current":{"time":"2026-11-30T20:30","interval":900,"temperature_2m":$temp,"weather_code":$code,"is_day":$day}$daily}""")

    @Test fun showsTheLowestAndHighestOfTheDay() {
        Weather.store(prefs, answer(6.6, 3, 1,
            ""","daily":{"time":["2026-11-30"],"temperature_2m_max":[8.4],"temperature_2m_min":[-1.6]}"""))
        assertEquals("7°  ·  Nuageux  ·  de -2° à 8°", Weather.label(prefs))
    }

    @Test fun aClearNightIsNotSunny() {
        Weather.store(prefs, answer(3.0, 0, 0))
        assertEquals("3°  ·  Ciel dégagé", Weather.label(prefs))
        Weather.store(prefs, answer(3.0, 0, 1))
        assertEquals("3°  ·  Ensoleillé", Weather.label(prefs))
    }

    @Test fun dayTemperaturesMissingFromTheAnswerAreLeftOut() {
        Weather.store(prefs, answer(6.6, 3, 1, ""","daily":{"temperature_2m_max":[8.4],"temperature_2m_min":[4.0]}"""))
        Weather.store(prefs, answer(6.6, 3, 1, ""","daily":{"temperature_2m_max":[null],"temperature_2m_min":[]}"""))
        assertEquals("7°  ·  Nuageux", Weather.label(prefs))
    }

    @Test fun theWeatherOfTheFormerTownIsNeverShownForTheNewOne() {
        Weather.store(prefs, answer(12.0, 61, 1))
        assertEquals("12°  ·  Pluie", Weather.label(prefs))
        prefs.weatherCity = "Ville inconnue"
        assertEquals("", Weather.label(prefs))
    }
}
