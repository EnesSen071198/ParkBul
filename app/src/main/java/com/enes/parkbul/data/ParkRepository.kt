package com.enes.parkbul.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Yakındaki parkları OpenStreetMap Overpass API (API anahtarı gerektirmez) üzerinden çeker.
 * Ana sunucu yanıt vermezse yedek sunucu denenir.
 */
class ParkRepository {

    private val endpoints = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
    )

    suspend fun fetchNearbyParks(center: LatLon, radiusMeters: Int): List<Park> =
        withContext(Dispatchers.IO) {
            val query = buildQuery(center, radiusMeters)
            var lastError: Exception? = null
            for (endpoint in endpoints) {
                try {
                    val body = post(endpoint, query)
                    return@withContext parse(body, center)
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw lastError ?: IOException("Bilinmeyen hata")
        }

    private fun buildQuery(c: LatLon, r: Int): String = """
        [out:json][timeout:25];
        (
          node["leisure"="park"](around:$r,${c.lat},${c.lon});
          way["leisure"="park"](around:$r,${c.lat},${c.lon});
          relation["leisure"="park"](around:$r,${c.lat},${c.lon});
        );
        out center tags;
    """.trimIndent()

    private fun post(endpoint: String, query: String): String {
        val conn = URL(endpoint).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            conn.setRequestProperty("User-Agent", "ParkBul-Android/1.0")
            val payload = "data=" + URLEncoder.encode(query, "UTF-8")
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Sunucu hatası: $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(json: String, center: LatLon): List<Park> {
        val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        val result = ArrayList<Park>(elements.length())
        for (i in 0 until elements.length()) {
            val el = elements.getJSONObject(i)
            val type = el.optString("type")
            // node'larda lat/lon doğrudan gelir; way/relation'da "center" içinde gelir.
            val point = el.optJSONObject("center")
            val lat = point?.optDouble("lat") ?: el.optDouble("lat")
            val lon = point?.optDouble("lon") ?: el.optDouble("lon")
            if (lat.isNaN() || lon.isNaN()) continue

            val tags = el.optJSONObject("tags")
            val name = tags?.optString("name:tr")?.takeIf { it.isNotBlank() }
                ?: tags?.optString("name")?.takeIf { it.isNotBlank() }

            result += Park(
                id = "$type/${el.optLong("id")}",
                name = name,
                lat = lat,
                lon = lon,
                distanceMeters = haversineMeters(center, LatLon(lat, lon)),
                openingHours = tags?.optString("opening_hours")?.takeIf { it.isNotBlank() },
                website = tags?.optString("website")?.takeIf { it.isNotBlank() },
            )
        }
        return result.sortedBy { it.distanceMeters }
    }
}
