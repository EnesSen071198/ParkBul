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
 * Yakındaki yerleri OpenStreetMap verisinden çeker. API anahtarı gerekmez.
 *
 * - Overpass (tam veri) ve Nominatim (hızlı, kararlı yedek) paralel sorgulanır.
 * - Büyük yarıçapta yoğun kategoriler (kafe, restoran) on binlerce sonuç verebilir. Bu yüzden
 *   arama halka halka büyür (1 → 3 → 10 → 25 → 50 km) ve yeterli sonuç bulununca durur.
 *   Böylece en yakın yerler hızlı gelir.
 */
class PlaceRepository {

    private companion object {
        const val MAX_RESULTS = 300
        const val ENOUGH = 40
        val RINGS_M = listOf(1_000, 3_000, 10_000, 25_000, 50_000)
    }

    private val overpassEndpoints = listOf(
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass-api.de/api/interpreter",
    )
    private val userAgent = "Nearo/1.0 (Android; +https://github.com/EnesSen071198/ParkBul)"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun fetchNearby(category: Category, center: LatLon, radiusMeters: Int): List<Place> {
        val nominatim = ioScope.async { runCatching { fromNominatim(category, center, radiusMeters) } }

        val rings = (RINGS_M.filter { it < radiusMeters } + radiusMeters)
        var overpass: List<Place>? = null
        for (r in rings) {
            val wait = if (r > 10_000) 18_000L else 12_000L
            val job = ioScope.async { fromOverpass(category, center, r) }
            val res = withTimeoutOrNull(wait) { job.await() } ?: break
            overpass = res
            if (res.size >= ENOUGH) break
        }
        if (!overpass.isNullOrEmpty()) return overpass.take(MAX_RESULTS)

        val fallback = nominatim.await()
        fallback.getOrNull()?.let { return it.take(MAX_RESULTS) }
        if (overpass != null) return overpass
        throw fallback.exceptionOrNull() ?: IOException("Veri alınamadı")
    }

    // ---------------- Overpass ----------------

    private fun fromOverpass(category: Category, c: LatLon, r: Int): List<Place>? {
        // Parklarda 5 km üstünde yüzlerce küçük isimsiz yeşil alan gelir: sadece isimlileri iste.
        val nameFilter = if (category == Category.PARK && r > 5_000) """["name"]""" else ""
        val around = "(around:$r,${c.lat},${c.lon})"
        val body = category.osm.joinToString("\n") { "nwr$it$nameFilter$around;" }
        val serverTimeout = if (r > 10_000) 25 else 15
        val query = "[out:json][timeout:$serverTimeout];\n(\n$body\n);\nout center tags;"
        val httpTimeout = if (r > 10_000) 18_000 else 10_000
        for (endpoint in overpassEndpoints) {
            val text = runCatching {
                http(endpoint, post = "data=" + URLEncoder.encode(query, "UTF-8"), timeoutMs = httpTimeout)
            }.getOrNull() ?: continue
            // Bazı sunucular hata durumunda HTTP 200 ile HTML döndürüyor: JSON değilse atla.
            if (!text.trimStart().startsWith("{")) continue
            return runCatching { parseOverpass(text, category, c) }.getOrNull() ?: continue
        }
        return null
    }

    private fun parseOverpass(json: String, category: Category, center: LatLon): List<Place> {
        val elements = JSONObject(json).optJSONArray("elements") ?: return emptyList()
        val result = ArrayList<Place>(elements.length())
        for (i in 0 until elements.length()) {
            val el = elements.getJSONObject(i)
            val point = el.optJSONObject("center")
            val lat = point?.optDouble("lat") ?: el.optDouble("lat")
            val lon = point?.optDouble("lon") ?: el.optDouble("lon")
            if (lat.isNaN() || lon.isNaN()) continue
            val tags = el.optJSONObject("tags").toMap()
            result += Place(
                id = "${el.optString("type")}/${el.optLong("id")}",
                category = category,
                name = tags["name:tr"] ?: tags["name"] ?: tags["brand"],
                lat = lat,
                lon = lon,
                distanceMeters = haversineMeters(center, LatLon(lat, lon)),
                tags = tags,
            )
        }
        return result.distinctBy { it.id }.sortedBy { it.distanceMeters }
    }

    // ---------------- Nominatim ----------------

    private fun fromNominatim(category: Category, c: LatLon, r: Int): List<Place> {
        val rr = r.coerceAtMost(15_000) // Nominatim en fazla 50 sonuç döndürür; çok geniş kutu anlamsız.
        val dLat = rr / 111_320.0
        val dLon = rr / (111_320.0 * cos(Math.toRadians(c.lat)).coerceAtLeast(0.01))
        val viewbox = "${c.lon - dLon},${c.lat + dLat},${c.lon + dLon},${c.lat - dLat}"
        val url = "https://nominatim.openstreetmap.org/search" +
            "?q=" + URLEncoder.encode("[${category.nominatim}]", "UTF-8") +
            "&format=jsonv2&limit=50&bounded=1&extratags=1&namedetails=1&addressdetails=1" +
            "&accept-language=tr&viewbox=$viewbox"
        val arr = JSONArray(http(url, post = null, timeoutMs = 15_000))
        val result = ArrayList<Place>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val lat = o.optString("lat").toDoubleOrNull() ?: continue
            val lon = o.optString("lon").toDoubleOrNull() ?: continue
            val dist = haversineMeters(c, LatLon(lat, lon))
            if (dist > r) continue
            val names = o.optJSONObject("namedetails").toMap()
            val tags = o.optJSONObject("extratags").toMap().toMutableMap()
            o.optJSONObject("address")?.let { a ->
                a.optString("road").takeIf { it.isNotBlank() }?.let { tags["addr:street"] = it }
                a.optString("house_number").takeIf { it.isNotBlank() }?.let { tags["addr:housenumber"] = it }
                (a.optString("suburb").ifBlank { a.optString("town") }).takeIf { it.isNotBlank() }
                    ?.let { tags["addr:district"] = it }
            }
            result += Place(
                id = "${o.optString("osm_type")}/${o.optLong("osm_id")}",
                category = category,
                name = names["name:tr"] ?: names["name"] ?: o.optString("name").takeIf { it.isNotBlank() },
                lat = lat,
                lon = lon,
                distanceMeters = dist,
                tags = tags,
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

    private fun JSONObject?.toMap(): Map<String, String> {
        if (this == null) return emptyMap()
        val map = HashMap<String, String>()
        for (k in keys()) optString(k).takeIf { it.isNotBlank() }?.let { map[k] = it }
        return map
    }
}
