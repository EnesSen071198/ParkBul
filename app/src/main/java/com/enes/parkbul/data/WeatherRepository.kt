package com.enes.parkbul.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

data class Weather(val tempC: Int, val code: Int, val windKmh: Int, val isDay: Boolean) {
    val description: String
        get() = when (code) {
            0 -> "Açık"
            1, 2 -> "Parçalı bulutlu"
            3 -> "Kapalı"
            45, 48 -> "Sisli"
            51, 53, 55, 56, 57 -> "Çisenti"
            61, 63, 65, 66, 67, 80, 81, 82 -> "Yağmurlu"
            71, 73, 75, 77, 85, 86 -> "Karlı"
            95, 96, 99 -> "Fırtına"
            else -> "—"
        }

    val emoji: String
        get() = when (code) {
            0 -> if (isDay) "☀️" else "🌙"
            1, 2 -> if (isDay) "⛅" else "☁️"
            3 -> "☁️"
            45, 48 -> "🌫️"
            in 51..67, in 80..82 -> "🌧️"
            in 71..77, 85, 86 -> "❄️"
            in 95..99 -> "⛈️"
            else -> "🌡️"
        }

    /** Dışarıda vakit geçirmeye uygun mu? */
    val isNiceOutside: Boolean get() = code <= 3 && tempC in 12..30 && windKmh < 30

    fun tip(category: Category): String = when {
        code >= 51 -> "Yağış var, kapalı mekanlar daha iyi olabilir."
        category == Category.PARK && isNiceOutside -> "Parka gitmek için güzel bir hava!"
        category == Category.CAFE && isNiceOutside -> "Dış mekan masaları için ideal hava."
        tempC < 8 -> "Hava soğuk, sıkı giyin."
        tempC > 32 -> "Çok sıcak, gölgede kal ve su iç."
        else -> "Dışarı çıkmak için uygun."
    }
}

/** Open-Meteo: ücretsiz, API anahtarı gerektirmeyen hava durumu servisi. */
class WeatherRepository {
    suspend fun current(at: LatLon): Weather? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=${at.lat}&longitude=${at.lon}" +
                "&current=temperature_2m,weather_code,wind_speed_10m,is_day&timezone=auto"
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val cur = JSONObject(text).getJSONObject("current")
            Weather(
                tempC = cur.getDouble("temperature_2m").roundToInt(),
                code = cur.getInt("weather_code"),
                windKmh = cur.getDouble("wind_speed_10m").roundToInt(),
                isDay = cur.optInt("is_day", 1) == 1,
            )
        }.getOrNull()
    }
}
