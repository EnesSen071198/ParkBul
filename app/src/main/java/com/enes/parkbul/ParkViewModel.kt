package com.enes.parkbul

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.enes.parkbul.data.LatLon
import com.enes.parkbul.data.LocationProvider
import com.enes.parkbul.data.Park
import com.enes.parkbul.data.ParkRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

val RADIUS_OPTIONS_KM = listOf(1, 2, 5, 10)

data class ParkUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val userLocation: LatLon? = null,
    val parks: List<Park> = emptyList(),
    val radiusKm: Int = 2,
    val query: String = "",
    val onlyNamed: Boolean = false,
    val selectedParkId: String? = null,
) {
    private val tr = Locale("tr", "TR")

    val visibleParks: List<Park>
        get() {
            val q = query.trim().lowercase(tr)
            return parks.filter { p ->
                (!onlyNamed || p.hasName) &&
                    (q.isEmpty() || p.displayName.lowercase(tr).contains(q))
            }
        }

    val selectedPark: Park? get() = parks.firstOrNull { it.id == selectedParkId }
}

class ParkViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = ParkRepository()
    private val locationProvider = LocationProvider(app)

    private val _state = MutableStateFlow(ParkUiState())
    val state: StateFlow<ParkUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    /** Konumu yeniden alır ve parkları yükler. */
    fun refresh() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            val location = locationProvider.currentLocation()
            if (location == null) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = "Konum alınamadı. Telefonda konum servisinin (GPS) açık olduğundan emin ol.",
                    )
                }
                return@launch
            }
            loadParks(location)
        }
    }

    fun setRadius(km: Int) {
        if (km == _state.value.radiusKm) return
        _state.update { it.copy(radiusKm = km) }
        val location: LatLon? = _state.value.userLocation
        if (location == null) {
            refresh()
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch { loadParks(location) }
    }

    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    fun toggleOnlyNamed() = _state.update { it.copy(onlyNamed = !it.onlyNamed) }

    fun select(parkId: String?) = _state.update { it.copy(selectedParkId = parkId) }

    private suspend fun loadParks(location: LatLon) {
        _state.update { it.copy(isLoading = true, error = null, userLocation = location) }
        try {
            val parks = repository.fetchNearbyParks(location, _state.value.radiusKm * 1000)
            _state.update { it.copy(isLoading = false, parks = parks) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    isLoading = false,
                    error = "Parklar yüklenemedi. İnternet bağlantını kontrol edip tekrar dene.",
                )
            }
        }
    }
}
