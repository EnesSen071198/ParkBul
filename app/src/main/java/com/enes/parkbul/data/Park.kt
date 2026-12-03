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

    /** Ortalama yürüme hızı ~80 m/dk kabulüyle tahmini süre. */
    val walkingMinutes: Int get() = (distanceMeters / 80.0).toInt().coerceAtLeast(1)
}

private val TR = Locale("tr", "TR")

fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.toInt()} m"
    else String.format(TR, "%.1f km", meters / 1000.0)

fun formatWalk(minutes: Int): String =
    if (minutes < 60) "~$minutes dk yürüme"
    else "~${minutes / 60} sa ${minutes % 60} dk yürüme"

/** İki nokta arasındaki kuş uçuşu mesafe (Haversine formülü), metre cinsinden. */
fun haversineMeters(a: LatLon, b: LatLon): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val h = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(h))
}
