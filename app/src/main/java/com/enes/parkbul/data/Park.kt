package com.enes.parkbul.data

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Kullanıcının konumu (enlem / boylam). */
data class LatLon(val lat: Double, val lon: Double)

/** OpenStreetMap'ten gelen tek bir park kaydı. */
data class Park(
    val id: String,
    val name: String?,
    val lat: Double,
    val lon: Double,
    val distanceMeters: Double,
    val openingHours: String? = null,
    val website: String? = null,
) {
    val displayName: String get() = name ?: "İsimsiz park"
    val hasName: Boolean get() = !name.isNullOrBlank()

    /** 3 km'ye kadar yürüme önerilir, daha uzağı araçla. */
    val isWalkable: Boolean get() = distanceMeters <= 3_000

    /** Tahmini süre: yürüme ~80 m/dk, araç (şehir içi + yol) ~45 km/sa ve %30 yol payı. */
    val travelMinutes: Int
        get() = if (isWalkable) (distanceMeters / 80.0).toInt().coerceAtLeast(1)
        else (distanceMeters * 1.3 / 750.0).toInt().coerceAtLeast(1)
}

private val TR = Locale("tr", "TR")

fun formatDistance(meters: Double): String = when {
    meters < 1000 -> "${meters.toInt()} m"
    meters < 10_000 -> String.format(TR, "%.1f km", meters / 1000.0)
    else -> "${(meters / 1000.0).toInt()} km"
}

fun formatTravel(park: Park): String {
    val m = park.travelMinutes
    val time = if (m < 60) "~$m dk" else "~${m / 60} sa ${m % 60} dk"
    return time + if (park.isWalkable) " yürüme" else " araçla"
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
