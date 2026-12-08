package com.enes.parkbul.data

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Kullanıcının konumu (enlem / boylam). */
data class LatLon(val lat: Double, val lon: Double)

/** OpenStreetMap'ten gelen tek bir yer (park, kafe, eczane...). */
data class Place(
    val id: String,
    val category: Category,
    val name: String?,
    val lat: Double,
    val lon: Double,
    val distanceMeters: Double,
    val tags: Map<String, String> = emptyMap(),
) {
    val displayName: String get() = name ?: "İsimsiz ${category.label.lowercase(TR)}"
    val hasName: Boolean get() = !name.isNullOrBlank()

    fun tag(key: String): String? = tags[key]?.takeIf { it.isNotBlank() }

    val openingHours: String? get() = tag("opening_hours")
    val phone: String? get() = tag("phone") ?: tag("contact:phone")
    val website: String? get() = tag("website") ?: tag("contact:website")

    /** Açık mı? Saat bilgisi yoksa ya da anlaşılamıyorsa null. */
    val openNow: Boolean? get() = openingHours?.let { OpeningHours.isOpenNow(it) }

    /** Okunur adres: "Atatürk Cd. 12, Karesi". */
    val address: String?
        get() {
            val street = listOfNotNull(tag("addr:street"), tag("addr:housenumber")).joinToString(" ")
            return listOfNotNull(street.ifBlank { null }, tag("addr:district") ?: tag("addr:suburb"), tag("addr:city"))
                .distinct().joinToString(", ").ifBlank { null }
        }

    /** 3 km'ye kadar yürüme önerilir, daha uzağı araçla. */
    val isWalkable: Boolean get() = distanceMeters <= 3_000

    /** Tahmini süre: yürüme ~80 m/dk, araç (şehir içi + yol) ~45 km/sa ve %30 yol payı. */
    val travelMinutes: Int
        get() = if (isWalkable) (distanceMeters / 80.0).toInt().coerceAtLeast(1)
        else (distanceMeters * 1.3 / 750.0).toInt().coerceAtLeast(1)

    fun withDistanceFrom(from: LatLon) = copy(distanceMeters = haversineMeters(from, LatLon(lat, lon)))
}

internal val TR = Locale("tr", "TR")

fun formatDistance(meters: Double): String = when {
    meters < 1000 -> "${meters.toInt()} m"
    meters < 10_000 -> String.format(TR, "%.1f km", meters / 1000.0)
    else -> "${(meters / 1000.0).toInt()} km"
}

fun formatTravel(place: Place): String {
    val m = place.travelMinutes
    val time = if (m < 60) "~$m dk" else "~${m / 60} sa ${m % 60} dk"
    return time + if (place.isWalkable) " yürüme" else " araçla"
}

/** İki nokta arasındaki kuş uçuşu mesafe (Haversine formülü), metre cinsinden. */
fun haversineMeters(a: LatLon, b: LatLon): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val h = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(h))
}
