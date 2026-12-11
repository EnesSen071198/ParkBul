package com.enes.parkbul.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.CarRepair
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalAtm
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.LocalMovies
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.LocalPostOffice
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Museum
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Wc
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector

/** Kategorilerin "Tüm kategoriler" ekranındaki grupları. */
enum class CategoryGroup(val label: String) {
    FOOD("Yeme & içme"),
    SHOPPING("Alışveriş"),
    HEALTH("Sağlık"),
    TRANSPORT("Ulaşım & araç"),
    SERVICES("Hizmetler"),
    LEISURE("Gezi & eğlence"),
    OTHER(""),
}

/**
 * Uygulamadaki yer kategorileri.
 * [tags]: OpenStreetMap etiketleri; "a|b" birden çok değer demek. Overpass sorgusu ve eşleştirme buradan üretilir.
 * [nominatim]: yedek arama anahtar kelimesi. [dark]/[light]: başlık, rozet ve harita işaret renkleri.
 * [featured]: ana ekranda "en yakın" kartı olan kategoriler. [nameOptional]: isimsiz olması normal (otopark, tuvalet...).
 */
enum class Category(
    val label: String,
    val plural: String,
    val icon: ImageVector,
    val tags: List<Pair<String, String>>,
    val nominatim: String,
    val dark: Color,
    val light: Color,
    val group: CategoryGroup,
    val features: List<Feature> = listOf(Feature.OPEN_NOW),
    val featured: Boolean = false,
    val nameOptional: Boolean = false,
) {
    // ---- Ana ekranda kartı olanlar ----
    PARK("Park", "parklar", Icons.Filled.Park, listOf("leisure" to "park"), "park",
        Color(0xFF1B5E20), Color(0xFF43A047), CategoryGroup.LEISURE, listOf(Feature.WHEELCHAIR), featured = true),
    CAFE("Kafe", "kafeler", Icons.Filled.LocalCafe,
        listOf("amenity" to "cafe|ice_cream", "shop" to "coffee"), "cafe",
        Color(0xFF4E342E), Color(0xFF8D6E63), CategoryGroup.FOOD,
        listOf(Feature.OPEN_NOW, Feature.WIFI, Feature.OUTDOOR, Feature.WHEELCHAIR), featured = true),
    RESTAURANT("Restoran", "restoranlar", Icons.Filled.Restaurant,
        listOf("amenity" to "restaurant|fast_food|food_court"), "restaurant",
        Color(0xFFBF360C), Color(0xFFFF7043), CategoryGroup.FOOD,
        listOf(Feature.OPEN_NOW, Feature.OUTDOOR, Feature.TAKEAWAY, Feature.WHEELCHAIR), featured = true),
    PHARMACY("Eczane", "eczaneler", Icons.Filled.LocalPharmacy,
        listOf("amenity" to "pharmacy", "healthcare" to "pharmacy"), "pharmacy",
        Color(0xFFB71C1C), Color(0xFFE53935), CategoryGroup.HEALTH,
        listOf(Feature.OPEN_NOW, Feature.WHEELCHAIR), featured = true),
    MARKET("Market", "marketler", Icons.Filled.ShoppingCart,
        listOf("shop" to "supermarket|convenience|grocery"), "supermarket",
        Color(0xFF0D47A1), Color(0xFF42A5F5), CategoryGroup.SHOPPING,
        listOf(Feature.OPEN_NOW, Feature.WHEELCHAIR), featured = true),
    FUEL("Benzinlik", "benzinlikler", Icons.Filled.LocalGasStation, listOf("amenity" to "fuel"), "fuel",
        Color(0xFFE65100), Color(0xFFFFA726), CategoryGroup.TRANSPORT, featured = true),
    ATM("ATM / Banka", "ATM ve bankalar", Icons.Filled.LocalAtm, listOf("amenity" to "atm|bank"), "atm",
        Color(0xFF1A237E), Color(0xFF5C6BC0), CategoryGroup.SERVICES, emptyList(), featured = true, nameOptional = true),
    HOSPITAL("Hastane", "hastaneler", Icons.Filled.LocalHospital,
        listOf("amenity" to "hospital|clinic", "healthcare" to "hospital"), "hospital",
        Color(0xFF880E4F), Color(0xFFEC407A), CategoryGroup.HEALTH, listOf(Feature.EMERGENCY), featured = true),

    // ---- Yeme & içme ----
    BAKERY("Fırın", "fırınlar", Icons.Filled.BakeryDining, listOf("shop" to "bakery|pastry|confectionery"), "bakery",
        Color(0xFF8D4B00), Color(0xFFD7913B), CategoryGroup.FOOD),
    BAR("Bar / Pub", "barlar", Icons.Filled.LocalBar, listOf("amenity" to "bar|pub|biergarten"), "bar",
        Color(0xFF4A148C), Color(0xFF9C4DCC), CategoryGroup.FOOD, listOf(Feature.OPEN_NOW, Feature.OUTDOOR)),

    // ---- Alışveriş ----
    STATIONERY("Kırtasiye", "kırtasiyeler", Icons.Filled.Edit, listOf("shop" to "stationery|copyshop"), "stationery",
        Color(0xFF00838F), Color(0xFF26C6DA), CategoryGroup.SHOPPING),
    BOOKS("Kitapçı", "kitapçılar", Icons.Filled.AutoStories, listOf("shop" to "books"), "bookshop",
        Color(0xFF5D4037), Color(0xFFA1887F), CategoryGroup.SHOPPING),
    CLOTHES("Giyim", "giyim mağazaları", Icons.Filled.Checkroom, listOf("shop" to "clothes|shoes|boutique"), "clothes",
        Color(0xFFAD1457), Color(0xFFEC407A), CategoryGroup.SHOPPING),
    ELECTRONICS("Elektronik", "elektronik mağazaları", Icons.Filled.Devices,
        listOf("shop" to "electronics|mobile_phone|computer"), "electronics",
        Color(0xFF283593), Color(0xFF7986CB), CategoryGroup.SHOPPING),
    HARDWARE("Nalbur", "nalburlar", Icons.Filled.Handyman, listOf("shop" to "hardware|doityourself"), "hardware",
        Color(0xFF6D4C41), Color(0xFFBCAAA4), CategoryGroup.SHOPPING),
    FLORIST("Çiçekçi", "çiçekçiler", Icons.Filled.LocalFlorist, listOf("shop" to "florist"), "florist",
        Color(0xFFC2185B), Color(0xFFF48FB1), CategoryGroup.SHOPPING),

    // ---- Sağlık ----
    DENTIST("Diş hekimi", "diş hekimleri", Icons.Filled.MedicalServices,
        listOf("amenity" to "dentist", "healthcare" to "dentist"), "dentist",
        Color(0xFF00695C), Color(0xFF4DB6AC), CategoryGroup.HEALTH),
    VET("Veteriner", "veterinerler", Icons.Filled.Pets, listOf("amenity" to "veterinary"), "veterinary",
        Color(0xFF558B2F), Color(0xFF9CCC65), CategoryGroup.HEALTH),

    // ---- Ulaşım & araç ----
    PARKING("Otopark", "otoparklar", Icons.Filled.LocalParking, listOf("amenity" to "parking"), "parking",
        Color(0xFF1565C0), Color(0xFF64B5F6), CategoryGroup.TRANSPORT, emptyList(), nameOptional = true),
    EV_CHARGING("Şarj istasyonu", "şarj istasyonları", Icons.Filled.EvStation, listOf("amenity" to "charging_station"),
        "charging station", Color(0xFF2E7D32), Color(0xFF66BB6A), CategoryGroup.TRANSPORT, emptyList(), nameOptional = true),
    BUS_STOP("Durak", "duraklar", Icons.Filled.DirectionsBus, listOf("highway" to "bus_stop"), "bus stop",
        Color(0xFF00897B), Color(0xFF4DB6AC), CategoryGroup.TRANSPORT, emptyList(), nameOptional = true),
    TAXI("Taksi", "taksi durakları", Icons.Filled.LocalTaxi, listOf("amenity" to "taxi"), "taxi",
        Color(0xFFF9A825), Color(0xFFFFD54F), CategoryGroup.TRANSPORT, emptyList(), nameOptional = true),
    CAR_REPAIR("Oto servis", "oto servisler", Icons.Filled.CarRepair, listOf("shop" to "car_repair|tyres"), "car repair",
        Color(0xFF37474F), Color(0xFF90A4AE), CategoryGroup.TRANSPORT),

    // ---- Hizmetler ----
    POST("Postane", "postaneler", Icons.Filled.LocalPostOffice, listOf("amenity" to "post_office"), "post office",
        Color(0xFFF57F17), Color(0xFFFFCA28), CategoryGroup.SERVICES),
    HAIRDRESSER("Kuaför / Berber", "kuaförler", Icons.Filled.ContentCut, listOf("shop" to "hairdresser|beauty"),
        "hairdresser", Color(0xFF6A1B9A), Color(0xFFBA68C8), CategoryGroup.SERVICES),
    LAUNDRY("Kuru temizleme", "kuru temizlemeciler", Icons.Filled.LocalLaundryService,
        listOf("shop" to "laundry|dry_cleaning"), "laundry",
        Color(0xFF0277BD), Color(0xFF4FC3F7), CategoryGroup.SERVICES),
    POLICE("Polis", "karakollar", Icons.Filled.LocalPolice, listOf("amenity" to "police"), "police",
        Color(0xFF0D47A1), Color(0xFF5C8DE0), CategoryGroup.SERVICES, emptyList(), nameOptional = true),
    TOILET("Tuvalet", "tuvaletler", Icons.Filled.Wc, listOf("amenity" to "toilets"), "toilets",
        Color(0xFF455A64), Color(0xFF90A4AE), CategoryGroup.SERVICES, listOf(Feature.WHEELCHAIR), nameOptional = true),
    WORSHIP("Cami / İbadet", "camiler", Icons.Filled.Mosque, listOf("amenity" to "place_of_worship"),
        "mosque", Color(0xFF00695C), Color(0xFF26A69A), CategoryGroup.SERVICES, emptyList()),

    // ---- Gezi & eğlence ----
    PLAYGROUND("Oyun parkı", "oyun parkları", Icons.Filled.ChildCare, listOf("leisure" to "playground"), "playground",
        Color(0xFF33691E), Color(0xFF8BC34A), CategoryGroup.LEISURE, emptyList(), nameOptional = true),
    GYM("Spor salonu", "spor salonları", Icons.Filled.FitnessCenter,
        listOf("leisure" to "fitness_centre|sports_centre"), "gym",
        Color(0xFFD84315), Color(0xFFFF8A65), CategoryGroup.LEISURE),
    MUSEUM("Müze", "müzeler", Icons.Filled.Museum, listOf("tourism" to "museum|gallery"), "museum",
        Color(0xFF4E342E), Color(0xFFBCAAA4), CategoryGroup.LEISURE),
    CINEMA("Sinema", "sinemalar", Icons.Filled.LocalMovies, listOf("amenity" to "cinema|theatre"), "cinema",
        Color(0xFF311B92), Color(0xFF7E57C2), CategoryGroup.LEISURE),
    HOTEL("Otel", "oteller", Icons.Filled.Hotel, listOf("tourism" to "hotel|motel|guest_house|hostel"), "hotel",
        Color(0xFF1A237E), Color(0xFF7986CB), CategoryGroup.LEISURE, emptyList()),
    SCHOOL("Okul", "okullar", Icons.Filled.School, listOf("amenity" to "school|kindergarten|university|college"),
        "school", Color(0xFF3E2723), Color(0xFF8D6E63), CategoryGroup.LEISURE, emptyList()),

    FAVORITES("Favoriler", "favoriler", Icons.Filled.Favorite, emptyList(), "",
        Color(0xFFAD1457), Color(0xFFF06292), CategoryGroup.OTHER, emptyList());

    val isSearchable: Boolean get() = this != FAVORITES

    /** Overpass filtre parçaları: ["amenity"="cafe"] ya da ["shop"~"^(a|b)$"]. */
    val osm: List<String>
        get() = tags.map { (k, v) -> if ('|' in v) """["$k"~"^($v)$"]""" else """["$k"="$v"]""" }

    /** Harita işaretleri için #RRGGBB. */
    val hex: String get() = String.format("#%06X", dark.toArgb() and 0xFFFFFF)

    /** OSM etiketlerine bakarak bir yerin bu kategoriye ait olup olmadığını söyler. */
    fun matches(t: Map<String, String>): Boolean =
        tags.any { (k, v) -> t[k]?.let { it in v.split('|') } == true }

    companion object {
        val searchable: List<Category> get() = entries.filter { it.isSearchable }
        val featuredList: List<Category> get() = entries.filter { it.featured }
        /** Harita ve listelerdeki çip sırası: önce en çok kullanılanlar, sonra diğerleri. */
        val chipOrder: List<Category>
            get() = listOf(RESTAURANT, CAFE, MARKET, PHARMACY, BAKERY, STATIONERY, PARKING, FUEL, ATM, PARK, HOSPITAL) +
                searchable.filterNot { it in setOf(RESTAURANT, CAFE, MARKET, PHARMACY, BAKERY, STATIONERY, PARKING, FUEL, ATM, PARK, HOSPITAL) }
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
