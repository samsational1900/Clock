package com.valarie.android.clock.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class CityWeather(
    val tempC: Int,
    val highC: Int,
    val lowC: Int,
    val weatherCode: Int,
    val isDay: Boolean,
)

/**
 * Lightweight live weather fetcher backed by Open-Meteo (free, no API key required).
 * Results are cached in memory per city for 30 minutes and fail gracefully when offline.
 */
object WeatherRepository {

    private const val CACHE_TTL_MS = 30 * 60 * 1000L

    private data class CachedWeather(val weather: CityWeather, val fetchedAtMs: Long)
    private data class Coords(val lat: Double, val lon: Double)

    private val weatherCache = ConcurrentHashMap<String, CachedWeather>()
    private val coordsCache = ConcurrentHashMap<String, Coords>()

    suspend fun fetch(cityName: String): CityWeather? = withContext(Dispatchers.IO) {
        val key = cityName.trim().lowercase()
        val now = System.currentTimeMillis()
        weatherCache[key]?.let { cached ->
            if (now - cached.fetchedAtMs < CACHE_TTL_MS) return@withContext cached.weather
        }

        val coords = coordsCache[key] ?: geocode(cityName)?.also { coordsCache[key] = it }
            ?: return@withContext null

        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=${coords.lat}&longitude=${coords.lon}" +
            "&current=temperature_2m,weather_code,is_day" +
            "&daily=temperature_2m_max,temperature_2m_min" +
            "&timezone=auto&forecast_days=1"

        runCatching {
            val body = httpGet(url) ?: return@runCatching null
            val json = JSONObject(body)
            val current = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            val highs = daily.getJSONArray("temperature_2m_max")
            val lows = daily.getJSONArray("temperature_2m_min")
            val weather = CityWeather(
                tempC = current.getDouble("temperature_2m").roundToInt(),
                highC = highs.getDouble(0).roundToInt(),
                lowC = lows.getDouble(0).roundToInt(),
                weatherCode = current.optInt("weather_code", 0),
                isDay = current.optInt("is_day", 1) == 1,
            )
            weatherCache[key] = CachedWeather(weather, now)
            weather
        }.getOrNull()
    }

    private fun geocode(cityName: String): Coords? = runCatching {
        val encoded = URLEncoder.encode(cityName.trim(), "UTF-8")
        val body = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&format=json")
            ?: return@runCatching null
        val results = JSONObject(body).optJSONArray("results") ?: return@runCatching null
        if (results.length() == 0) return@runCatching null
        val first = results.getJSONObject(0)
        Coords(first.getDouble("latitude"), first.getDouble("longitude"))
    }.getOrNull()

    private fun httpGet(urlString: String): String? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }
}
