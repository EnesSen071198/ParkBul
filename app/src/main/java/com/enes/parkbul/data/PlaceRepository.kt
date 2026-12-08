package com.enes.parkbul.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    /** Son sonuçlar: aynı kategori + yarıçap + yakın konum için ağa tekrar gitme (5 dk). */
    private data class CacheKey(val category: Category, val radius: Int, val lat: Double, val lon: Double)
    private class CacheEntry(val places: List<Place>, val time: Long)
    private val cache = LinkedHashMap<CacheKey, CacheEntry>()

    private fun key(category: Category, c: LatLon, r: Int) =
        // ~300 m'lik ızgaraya yuvarla: küçük GPS oynamaları önbelleği bozmasın.
        CacheKey(category, r, Math.round(c.lat * 300) / 300.0, Math.round(c.lon * 300) / 300.0)

    /**
     * [onPartial] ile ara sonuçlar hemen ekrana basılır (önce en yakın halka).
     * Çağıran iptal edilirse (kategori değişti) tüm ağ bağlantıları da kapatılır.
     */
    suspend fun fetchNearby(
        category: Category,
        center: LatLon,
        radiusMeters: Int,
        force: Boolean = false,
        onPartial: (List<Place>) -> Unit = {},
    ): List<Place> = coroutineScope {
        val k = key(category, center, radiusMeters)
        val cached = cache[k]?.takeIf { !force && System.currentTimeMillis() - it.time < 5 * 60_000 }
        if (cached != null) {
            return@coroutineScope cached.places.map { p -> p.withDistanceFrom(center) }.sortedBy { p -> p.distanceMeters }
        }

        var shown = false
        val nominatim = async { runCatchingNonCancel { fromNominatim(category, center, radiusMeters) } }
        // Nominatim Overpass'tan önce dönerse onu hemen göster.
        val early = launch {
            val list = nominatim.await().getOrNull()
            if (!list.isNullOrEmpty() && !shown) {
                shown = true
                onPartial(list.take(MAX_RESULTS))
            }
        }

        var overpass: List<Place>? = null
        val rings = RINGS_M.filter { it < radiusMeters } + radiusMeters
        for (r in rings) {
            val wait = if (r > 10_000) 20_000L else 12_000L
            val res = withTimeoutOrNull(wait) { fromOverpass(category, center, r) } ?: break
            overpass = res
            if (res.isNotEmpty()) {
                shown = true
                onPartial(res.take(MAX_RESULTS))
            }
            if (res.size >= ENOUGH) break
        }

        val op = overpass
        val result: List<Place> = if (!op.isNullOrEmpty()) {
            early.cancel()
            nominatim.cancel()
            op.take(MAX_RESULTS)
        } else {
            val fallback = nominatim.await()
            fallback.getOrNull()?.take(MAX_RESULTS)
                ?: op
                ?: throw (fallback.exceptionOrNull() ?: IOException("Veri alınamadı"))
        }
        cache[k] = CacheEntry(result, System.currentTimeMillis())
        if (cache.size > 30) cache.remove(cache.keys.first())
        result
    }

    /**
     * Ana ekran: tek Overpass sorgusuyla tüm kategorilerde en yakın yeri bulur.
     * Önce 1,5 km, bir kategori boş kalırsa 5 km. Sonuç: kategori → en yakın isimli yer (yoksa null).
     */
    suspend fun fetchNearest(center: LatLon): Map<Category, Place?> {
        val cats = Category.searchable
        val found = HashMap<Category, Place?>()
        for (r in listOf(1_500, 5_000)) {
            val missing = cats.filter { found[it] == null }
            if (missing.isEmpty()) break
            val around = "(around:$r,${center.lat},${center.lon})"
            val body = missing.flatMap { c ->
                val name = if (c == Category.PARK && r > 2_000) """["name"]""" else ""
                c.osm.map { f -> "nwr$f$name$around;" }
            }.joinToString("\n")
            val query = "[out:json][timeout:20];\n(\n$body\n);\nout center tags;"
            var text: String? = null
            for (endpoint in overpassEndpoints) {
                text = runCatchingNonCancel {
                    http(endpoint, post = "data=" + URLEncoder.encode(query, "UTF-8"), timeoutMs = 15_000)
                }.getOrNull()?.takeIf { it.trimStart().startsWith("{") }
                if (text != null) break
            }
            if (text == null) {
                if (found.isEmpty()) throw IOException("Sunucuya ulaşılamadı")
                break
            }
            val all = parseOverpass(text, Category.PARK, center).filter { it.hasName }
            for (c in missing) {
                found[c] = all.firstOrNull { c.matches(it.tags) }?.copy(category = c)
            }
        }
        return cats.associateWith { found[it] }
    }

    /** runCatching gibi, ama iptali (CancellationException) yutmaz. */
    private inline fun <T> runCatchingNonCancel(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // ---------------- Overpass ----------------

    private suspend fun fromOverpass(category: Category, c: LatLon, r: Int): List<Place>? {
        // Parklarda 5 km üstünde yüzlerce küçük isimsiz yeşil alan gelir: sadece isimlileri iste.
        val nameFilter = if (category == Category.PARK && r > 5_000) """["name"]""" else ""
        val around = "(around:$r,${c.lat},${c.lon})"
        val body = category.osm.joinToString("\n") { "nwr$it$nameFilter$around;" }
        val serverTimeout = if (r > 10_000) 25 else 15
        val query = "[out:json][timeout:$serverTimeout];\n(\n$body\n);\nout center tags;"
        val httpTimeout = if (r > 10_000) 18_000 else 10_000
        for (endpoint in overpassEndpoints) {
            val text = runCatchingNonCancel {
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

    private suspend fun fromNominatim(category: Category, c: LatLon, r: Int): List<Place> {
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

    /** İptal edilebilir HTTP isteği: coroutine iptal olunca bağlantı hemen kapatılır. */
    private suspend fun http(url: String, post: String?, timeoutMs: Int): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        val handle = coroutineContext.job.invokeOnCompletion { conn.disconnect() }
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
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            handle.dispose()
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
