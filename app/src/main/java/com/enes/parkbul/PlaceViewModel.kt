package com.enes.parkbul

import android.app.Application
import android.location.Geocoder
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.enes.parkbul.data.Category
import com.enes.parkbul.data.FavoritesStore
import com.enes.parkbul.data.Feature
import com.enes.parkbul.data.LatLon
import com.enes.parkbul.data.LocationProvider
import com.enes.parkbul.data.Place
import com.enes.parkbul.data.PlaceRepository
import com.enes.parkbul.data.Weather
import com.enes.parkbul.data.WeatherRepository
import com.enes.parkbul.widget.NearestWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

val RADIUS_OPTIONS_KM = listOf(1, 5, 10, 25, 50)

/** Harita açılınca ilk arama yarıçapı (ana ekran kartlarıyla aynı: önbellekten gelir). */
const val MAP_RADIUS_M = 3_000

/** Kullanıcıya gösterilecek hata türleri. Her birinin kendi çözüm butonu var. */
enum class LoadError { LOCATION_OFF, LOCATION_UNAVAILABLE, NETWORK }

/** Ekranlar: alt menüdeki iki sekme (Keşfet, Harita) ve kategori listesi. */
enum class Screen { HOME, MAP, CATEGORY }

enum class SortMode(val label: String) { DISTANCE("Mesafe"), NAME("İsim (A-Z)") }

data class UiState(
    val screen: Screen = Screen.HOME,
    /** Kategori listesinden geri dönülecek sekme. */
    val returnTo: Screen = Screen.HOME,
    val mapCategory: Category = Category.RESTAURANT,
    val mapPlaces: List<Place> = emptyList(),
    val mapLoading: Boolean = false,
    val mapError: Boolean = false,
    val mapSelectedId: String? = null,
    /** Haritada son aranan bölgenin merkezi; kamera ilk açılışta buraya gider. */
    val mapCenter: LatLon? = null,
    val showCategoryPicker: Boolean = false,
    val nearest: Map<Category, Place?> = emptyMap(),
    val nearestLoading: Boolean = false,
    val nearestError: Boolean = false,
    val category: Category = Category.PARK,
    val isLoading: Boolean = false,
    val error: LoadError? = null,
    val userLocation: LatLon? = null,
    val placeName: String? = null,
    val places: List<Place> = emptyList(),
    val favorites: List<Place> = emptyList(),
    val weather: Weather? = null,
    val radiusKm: Int = 5,
    val query: String = "",
    val onlyNamed: Boolean = true,
    val features: Set<Feature> = emptySet(),
    val sort: SortMode = SortMode.DISTANCE,
    val detailId: String? = null,
) {
    val favoriteIds: Set<String> get() = favorites.mapTo(HashSet()) { it.id }

    private val source: List<Place>
        get() = if (category == Category.FAVORITES) {
            val me = userLocation
            favorites.map { if (me != null) it.withDistanceFrom(me) else it }
        } else places

    val visible: List<Place>
        get() {
            val q = query.trim().lowercase(TR)
            val filtered = source.filter { p ->
                (category == Category.FAVORITES || category.nameOptional || !onlyNamed || p.hasName) &&
                    (q.isEmpty() || p.displayName.lowercase(TR).contains(q)) &&
                    features.all { it.matches(p) }
            }
            return when (sort) {
                SortMode.DISTANCE -> filtered.sortedBy { it.distanceMeters }
                SortMode.NAME -> filtered.sortedBy { it.displayName.lowercase(TR) }
            }
        }

    /** Haritada gösterilecekler: isimsiz olması normal olanlar (otopark vb.) dışında sadece isimliler. */
    val mapVisible: List<Place>
        get() = mapPlaces.filter { mapCategory.nameOptional || it.hasName }

    val mapSelected: Place? get() = mapPlaces.firstOrNull { it.id == mapSelectedId }

    val detail: Place? get() = (places + favorites + nearest.values.filterNotNull() + mapPlaces).firstOrNull { it.id == detailId }?.let { p ->
        userLocation?.let { p.withDistanceFrom(it) } ?: p
    }

    companion object {
        val TR: Locale = Locale("tr", "TR")
    }
}

class PlaceViewModel(private val app: Application) : AndroidViewModel(app) {

    private val repository = PlaceRepository()
    private val weatherRepository = WeatherRepository()
    private val locationProvider = LocationProvider(app)
    private val favoritesStore = FavoritesStore(app)

    private val _state = MutableStateFlow(UiState(favorites = favoritesStore.load()))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var nearestJob: Job? = null
    private var mapJob: Job? = null

    /** Konumu yeniden alır ve seçili kategorideki yerleri yükler. */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            if (!locationProvider.isLocationEnabled()) {
                _state.update { it.copy(isLoading = false, error = LoadError.LOCATION_OFF) }
                return@launch
            }
            val location = locationProvider.currentLocation()
            if (location == null) {
                _state.update { it.copy(isLoading = false, error = LoadError.LOCATION_UNAVAILABLE) }
                return@launch
            }
            launch { resolvePlaceName(location) }
            launch { _state.update { it.copy(weather = weatherRepository.current(location) ?: it.weather) } }
            loadNearest(location)
            if (_state.value.screen == Screen.MAP && _state.value.mapPlaces.isEmpty()) searchMap(location, MAP_RADIUS_M)
            if (_state.value.screen == Screen.CATEGORY) load(location, force = true)
            else _state.update { it.copy(isLoading = false, userLocation = location) }
        }
    }

    /** Ana ekrandaki "en yakın" kartlarını yükler (tek sorgu, kategori geçişinden bağımsız). */
    private fun loadNearest(location: LatLon) {
        nearestJob?.cancel()
        nearestJob = viewModelScope.launch {
            _state.update { it.copy(nearestLoading = true, nearestError = false, userLocation = location) }
            _state.update { it.copy(nearest = emptyMap()) }
            repository.fetchNearest(location) { c, place ->
                _state.update { it.copy(nearest = it.nearest + (c to place)) }
                if (c == Category.PARK && place != null) NearestWidget.saveAndUpdate(app, place)
            }
            _state.update { it.copy(nearestLoading = false, nearestError = it.nearest.isEmpty()) }
        }
    }

    /** Ana ekrandan bir kategoriye geç. */
    fun openCategory(c: Category) {
        val same = c == _state.value.category && _state.value.places.isNotEmpty()
        _state.update {
            it.copy(
                screen = Screen.CATEGORY,
                returnTo = if (it.screen == Screen.CATEGORY) it.returnTo else it.screen,
                showCategoryPicker = false,
            )
        }
        if (same) return
        _state.update { it.copy(category = c, places = emptyList(), features = emptySet(), query = "", error = null) }
        reloadWithCurrentLocation()
    }

    fun backToDashboard() {
        _state.update { it.copy(screen = if (it.screen == Screen.CATEGORY) it.returnTo else Screen.HOME, detailId = null) }
    }

    fun showTab(s: Screen) {
        _state.update { it.copy(screen = s, showCategoryPicker = false) }
        if (s == Screen.MAP && _state.value.mapPlaces.isEmpty()) {
            _state.value.userLocation?.let { searchMap(it, MAP_RADIUS_M) }
        }
    }

    fun showCategoryPicker(show: Boolean) = _state.update { it.copy(showCategoryPicker = show) }

    // ---------------- Harita ----------------

    /** Haritayı açar; [c] verilirse o kategori seçilir (listedeki "Haritada gör" düğmesi). */
    fun openMap(c: Category? = null) {
        val changed = c != null && c.isSearchable && c != _state.value.mapCategory
        if (changed) _state.update { it.copy(mapCategory = c!!, mapPlaces = emptyList(), mapSelectedId = null) }
        _state.update { it.copy(screen = Screen.MAP, showCategoryPicker = false) }
        if (changed || _state.value.mapPlaces.isEmpty()) {
            val center = _state.value.mapCenter ?: _state.value.userLocation ?: return
            searchMap(center, MAP_RADIUS_M)
        }
    }

    fun setMapCategory(c: Category) {
        if (c == _state.value.mapCategory && _state.value.mapPlaces.isNotEmpty()) return
        _state.update { it.copy(mapCategory = c, mapPlaces = emptyList(), mapSelectedId = null) }
        val center = _state.value.mapCenter ?: _state.value.userLocation ?: return
        searchMap(center, MAP_RADIUS_M)
    }

    fun selectMapPlace(id: String?) = _state.update { it.copy(mapSelectedId = id) }

    /** Verilen bölgede (harita merkezi + görünen alan yarıçapı) seçili kategoriyi arar. */
    fun searchMap(center: LatLon, radiusMeters: Int) {
        mapJob?.cancel()
        val category = _state.value.mapCategory
        mapJob = viewModelScope.launch {
            _state.update { it.copy(mapLoading = true, mapError = false, mapCenter = center, mapSelectedId = null) }
            val me = _state.value.userLocation ?: center
            try {
                val list = repository.fetchNearby(category, center, radiusMeters.coerceIn(500, 15_000)) { partial ->
                    _state.update { it.copy(mapPlaces = partial.map { p -> p.withDistanceFrom(me) }) }
                }
                _state.update { it.copy(mapLoading = false, mapPlaces = list.map { p -> p.withDistanceFrom(me) }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(mapLoading = false, mapError = true) }
            }
        }
    }

    fun setCategory(c: Category) {
        if (c == _state.value.category) return
        _state.update {
            it.copy(category = c, places = emptyList(), features = emptySet(), query = "", error = null)
        }
        reloadWithCurrentLocation()
    }

    fun setRadius(km: Int) {
        if (km == _state.value.radiusKm) return
        _state.update { it.copy(radiusKm = km) }
        reloadWithCurrentLocation()
    }

    private fun reloadWithCurrentLocation() {
        val location = _state.value.userLocation ?: return refresh()
        loadJob?.cancel()
        loadJob = viewModelScope.launch { load(location) }
    }

    fun setQuery(q: String) = _state.update { it.copy(query = q) }
    fun toggleOnlyNamed() = _state.update { it.copy(onlyNamed = !it.onlyNamed) }
    fun toggleFeature(f: Feature) = _state.update {
        it.copy(features = if (f in it.features) it.features - f else it.features + f)
    }
    fun setSort(s: SortMode) = _state.update { it.copy(sort = s) }
    fun openDetail(id: String?) = _state.update { it.copy(detailId = id) }

    fun toggleFavorite(place: Place) {
        val favs = _state.value.favorites
        val updated = if (favs.any { it.id == place.id }) favs.filterNot { it.id == place.id }
        else favs + place.copy(distanceMeters = 0.0)
        favoritesStore.save(updated)
        _state.update { it.copy(favorites = updated) }
    }

    private suspend fun load(location: LatLon, force: Boolean = false) {
        val category = _state.value.category
        _state.update { it.copy(userLocation = location, error = null) }
        if (!category.isSearchable) {
            _state.update { it.copy(isLoading = false) }
            return
        }
        _state.update { it.copy(isLoading = true) }
        try {
            val places = repository.fetchNearby(category, location, _state.value.radiusKm * 1000, force) { partial ->
                // Yakın halkadaki sonuçlar gelir gelmez göster; arama arka planda genişlemeye devam eder.
                _state.update { it.copy(places = partial) }
            }
            _state.update { it.copy(isLoading = false, places = places) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = LoadError.NETWORK) }
        }
    }

    /** "Karesi, Balıkesir" gibi okunur konum adı (Geocoder). Başarısız olursa sessizce geçer. */
    @Suppress("DEPRECATION")
    private suspend fun resolvePlaceName(location: LatLon) {
        val name = withContext(Dispatchers.IO) {
            runCatching {
                if (!Geocoder.isPresent()) return@runCatching null
                val a = Geocoder(app, UiState.TR)
                    .getFromLocation(location.lat, location.lon, 1)
                    ?.firstOrNull() ?: return@runCatching null
                listOfNotNull(a.subLocality ?: a.subAdminArea, a.adminArea)
                    .distinct()
                    .joinToString(", ")
                    .ifBlank { null }
            }.getOrNull()
        }
        _state.update { it.copy(placeName = name) }
    }
}
