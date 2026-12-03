package com.enes.parkbul.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.cos

/**
 * Yakındaki parkları OpenStreetMap verisinden çeker. API anahtarı gerekmez.
 *
 * Neden iki kaynak? Ücretsiz Overpass sunucuları sık sık "kapasite dolu" (HTTP 502/504)
 * ya da 200 kodlu HTML hata sayfası döndürüyor. Bu yüzden:
 *  - Overpass (tam veri) ve Nominatim (hızlı, kararlı) paralel sorgulanır.
 *  - Overpass 12 sn içinde geçerli JSON döndürürse o kullanılır, yoksa Nominatim sonucu.
 */
class ParkRepository {

    private companion object {
        /** Listede gösterilecek en fazla park (en yakından başlayarak). */
        const val MAX_RESULTS = 300
    }

    private val overpassEndpoints = listOf(
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass-api.de/api/interpreter",
    )

    private val userAgent = "ParkBul/1.0 (Android; +https://github.com/EnesSen071198/ParkBul)"

    /** Engelleyen (blocking) HTTP çağrıları için bağımsız kapsam: zaman aşımında ekranı bekletmez. */
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun fetchNearbyParks(center: LatLon, radiusMeters: Int): List<Park> {
        val nominatim = ioScope.async { runCatching { fromNominatim(center, radiusMeters) } }
        val overpassJob = ioScope.async { fromOverpass(center, radiusMeters) }
        // Büyük yarıçapta sorgu daha uzun sürer: bekleme süresini ona göre ayarla.
        val wait = if (radiusMeters > 10_000) 16_000L else 12_000L
        val overpass = withTimeoutOrNull(wait) { overpassJob.await() }?.take(MAX_RESULTS)
        if (!overpass.isNullOrEmpty()) return overpass
        val fallback = nominatim.await()
        fallback.getOrNull()?.let { return it.take(MAX_RESULTS) }
        if (overpass != null) return overpass // Overpass gerçekten "0 park" dedi
        throw fallback.exceptionOrNull() ?: IOException("Park verisi alınamadı")
    }

    // ---------------- Overpass ----------------

    private fun fromOverpass(c: LatLon, r: Int): List<Park>? {
        // 5 km üstünde yüzlerce küçük isimsiz yeşil alan gelir: sadece isimli parkları iste.
        val filter = if (r > 5_000) """["leisure"="park"]["name"]""" else """["leisure"="park"]"""
        val serverTimeout = if (r > 10_000) 25 else 15
        val query = """
            [out:json][timeout:$serverTimeout];
            nwr$filter(around:$r,${c.lat},${c.lon});
            out center tags;
        """.trimIndent()
        val httpTimeout = if (r > 10_000) 24_000 else 10_000
        for (endpoint in overpassEndpoints) {
            val body = runCatching {
                http(endpoint, post = "data=" + URLEncoder.encode(query, "UTF-8"), timeoutMs = httpTimeout)
            }.getOrNull() ?: continue
            // Bazı sunucular hata durumunda HTTP 200 ile HTML döndürüyor: JSON değilse atla.
            if (!body.trimStart().startsWith("{")) continue
            val parsed = runCatching { parseOverpass(body, c) }.getOrNull() ?: continue
            return parsed
        }
        return null
    }

    private fun parseOverpass(json: String, center: LatLon): List<Park> {
        val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        val result = ArrayList<Park>(elements.length())
        for (i in 0 until elements.length()) {
            val el = elements.getJSONObject(i)
            val point = el.optJSONObject("center")
            val lat = point?.optDouble("lat") ?: el.optDouble("lat")
            val lon = point?.optDouble("lon") ?: el.optDouble("lon")
            if (lat.isNaN() || lon.isNaN()) continue
            val tags = el.optJSONObject("tags")
            result += Park(
                id = "${el.optString("type")}/${el.optLong("id")}",
                name = tags.str("name:tr") ?: tags.str("name"),
                lat = lat,
                lon = lon,
                distanceMeters = haversineMeters(center, LatLon(lat, lon)),
                openingHours = tags.str("opening_hours"),
                website = tags.str("website"),
            )
        }
        return result.sortedBy { it.distanceMeters }
    }

    // ---------------- Nominatim ----------------

    private fun fromNominatim(c: LatLon, r: Int): List<Park> {
        val dLat = r / 111_320.0
        val dLon = r / (111_320.0 * cos(Math.toRadians(c.lat)).coerceAtLeast(0.01))
        val viewbox = "${c.lon - dLon},${c.lat + dLat},${c.lon + dLon},${c.lat - dLat}"
        val url = "https://nominatim.openstreetmap.org/search" +
            "?q=" + URLEncoder.encode("[park]", "UTF-8") +
            "&format=jsonv2&limit=50&bounded=1&extratags=1&namedetails=1" +
            "&accept-language=tr&viewbox=$viewbox"
        val body = http(url, post = null, timeoutMs = 15_000)
        val arr = JSONArray(body)
        val result = ArrayList<Park>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val lat = o.optString("lat").toDoubleOrNull() ?: continue
            val lon = o.optString("lon").toDoubleOrNull() ?: continue
            val dist = haversineMeters(c, LatLon(lat, lon))
            if (dist > r) continue
            val names = o.optJSONObject("namedetails")
            val extra = o.optJSONObject("extratags")
            result += Park(
                id = "${o.optString("osm_type")}/${o.optLong("osm_id")}",
                name = names.str("name:tr") ?: names.str("name") ?: o.optString("name").takeIf { it.isNotBlank() },
                lat = lat,
                lon = lon,
                distanceMeters = dist,
                openingHours = extra.str("opening_hours"),
                website = extra.str("website"),
            )
        }
        return result.distinctBy { it.id }.sortedBy { it.distanceMeters }
    }

    // ---------------- Ortak ----------------

    private fun http(url: String, post: String?, timeoutMs: Int): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json")
            if (post != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                conn.outputStream.use { it.write(post.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun JSONObject?.str(key: String): String? =
        this?.optString(key)?.takeIf { it.isNotBlank() }
}
