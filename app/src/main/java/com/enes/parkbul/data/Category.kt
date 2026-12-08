package com.enes.parkbul.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalAtm
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Uygulamadaki yer kategorileri.
 * [osm]: OpenStreetMap etiket filtreleri (Overpass sözdizimi), [nominatim]: yedek arama anahtar kelimesi.
 * [dark]/[light]: başlık gradyanı ve rozet renkleri.
 */
enum class Category(
    val label: String,
    val plural: String,
    val icon: ImageVector,
    val osm: List<String>,
    val nominatim: String,
    val dark: Color,
    val light: Color,
    val features: List<Feature>,
) {
    PARK("Park", "parklar", Icons.Filled.Park,
        listOf("""["leisure"="park"]"""), "park",
        Color(0xFF1B5E20), Color(0xFF43A047),
        listOf(Feature.WHEELCHAIR)),
    CAFE("Kafe", "kafeler", Icons.Filled.LocalCafe,
        listOf("""["amenity"="cafe"]""", """["shop"="coffee"]""", """["amenity"="ice_cream"]"""), "cafe",
        Color(0xFF4E342E), Color(0xFF8D6E63),
        listOf(Feature.OPEN_NOW, Feature.WIFI, Feature.OUTDOOR, Feature.WHEELCHAIR)),
    RESTAURANT("Restoran", "restoranlar", Icons.Filled.Restaurant,
        listOf("""["amenity"~"^(restaurant|fast_food|food_court)$"]"""), "restaurant",
        Color(0xFFBF360C), Color(0xFFFF7043),
        listOf(Feature.OPEN_NOW, Feature.OUTDOOR, Feature.TAKEAWAY, Feature.WHEELCHAIR)),
    PHARMACY("Eczane", "eczaneler", Icons.Filled.LocalPharmacy,
        listOf("""["amenity"="pharmacy"]""", """["healthcare"="pharmacy"]"""), "pharmacy",
        Color(0xFFB71C1C), Color(0xFFE53935),
        listOf(Feature.OPEN_NOW, Feature.WHEELCHAIR)),
    MARKET("Market", "marketler", Icons.Filled.ShoppingCart,
        listOf("""["shop"~"^(supermarket|convenience|grocery)$"]"""), "supermarket",
        Color(0xFF0D47A1), Color(0xFF42A5F5),
        listOf(Feature.OPEN_NOW, Feature.WHEELCHAIR)),
    FUEL("Benzinlik", "benzinlikler", Icons.Filled.LocalGasStation,
        listOf("""["amenity"="fuel"]"""), "fuel",
        Color(0xFFE65100), Color(0xFFFFA726),
        listOf(Feature.OPEN_NOW)),
    ATM("ATM", "ATM'ler", Icons.Filled.LocalAtm,
        listOf("""["amenity"~"^(atm|bank)$"]"""), "atm",
        Color(0xFF1A237E), Color(0xFF5C6BC0),
        emptyList()),
    HOSPITAL("Hastane", "hastaneler", Icons.Filled.LocalHospital,
        listOf("""["amenity"~"^(hospital|clinic)$"]""", """["healthcare"="hospital"]"""), "hospital",
        Color(0xFF880E4F), Color(0xFFEC407A),
        listOf(Feature.EMERGENCY)),
    FAVORITES("Favoriler", "favoriler", Icons.Filled.Favorite,
        emptyList(), "",
        Color(0xFFAD1457), Color(0xFFF06292),
        emptyList());

    val isSearchable: Boolean get() = this != FAVORITES

    /** OSM etiketlerine bakarak bir yerin bu kategoriye ait olup olmadığını söyler (ana ekran için). */
    fun matches(t: Map<String, String>): Boolean {
        val amenity = t["amenity"]
        val shop = t["shop"]
        return when (this) {
            PARK -> t["leisure"] == "park"
            CAFE -> amenity == "cafe" || amenity == "ice_cream" || shop == "coffee"
            RESTAURANT -> amenity in setOf("restaurant", "fast_food", "food_court")
            PHARMACY -> amenity == "pharmacy" || t["healthcare"] == "pharmacy"
            MARKET -> shop in setOf("supermarket", "convenience", "grocery")
            FUEL -> amenity == "fuel"
            ATM -> amenity == "atm" || amenity == "bank"
            HOSPITAL -> amenity == "hospital" || amenity == "clinic" || t["healthcare"] == "hospital"
            FAVORITES -> false
        }
    }

    companion object {
        val searchable: List<Category> get() = entries.filter { it.isSearchable }
    }
}

/** Kategoriye özel filtre çipleri. */
enum class Feature(val label: String) {
    OPEN_NOW("Şu an açık"),
    WIFI("Wi-Fi"),
    OUTDOOR("Dış mekan"),
    TAKEAWAY("Paket servis"),
    WHEELCHAIR("Engelli erişimi"),
    EMERGENCY("Acil servis");

    fun matches(p: Place): Boolean = when (this) {
        OPEN_NOW -> p.openNow == true
        WIFI -> p.tag("internet_access") in setOf("wlan", "yes", "wifi")
        OUTDOOR -> p.tag("outdoor_seating") == "yes"
        TAKEAWAY -> p.tag("takeaway") in setOf("yes", "only")
        WHEELCHAIR -> p.tag("wheelchair") in setOf("yes", "limited")
        EMERGENCY -> p.tag("emergency") == "yes"
    }
}
