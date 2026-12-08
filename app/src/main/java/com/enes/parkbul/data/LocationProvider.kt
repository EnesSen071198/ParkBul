package com.enes.parkbul.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Konumu birden fazla yoldan almaya çalışır:
 * 1) Google Play Services (FusedLocationProvider), yüksek doğruluk, 15 sn sınır
 * 2) Android'in kendi LocationManager'ı (Play Services olmayan telefonlar, örn. Huawei)
 * 3) Son bilinen konum
 */
class LocationProvider(private val context: Context) {

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val hasPlayServices: Boolean by lazy {
        GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }

    fun isLocationEnabled(): Boolean = LocationManagerCompat.isLocationEnabled(locationManager)

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): LatLon? {
        val loc = (if (hasPlayServices) fusedCurrent() else null)
            ?: platformCurrent()
            ?: lastKnown()
        return loc?.let { LatLon(it.latitude, it.longitude) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fusedCurrent(): Location? {
        val client = LocationServices.getFusedLocationProviderClient(context)
        // Son 3 dakikada alınmış bir konum varsa GPS'i beklemeden onu kullan (bina içinde GPS dakikalar sürebilir).
        val recent = runCatching { client.lastLocation.await() }.getOrNull()
        if (recent != null && System.currentTimeMillis() - recent.time < 3 * 60_000L) return recent
        val cts = CancellationTokenSource()
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setMaxUpdateAgeMillis(2 * 60_000L)
            .setDurationMillis(10_000L)
            .build()
        val fresh = withTimeoutOrNull(11_000L) {
            runCatching { client.getCurrentLocation(request, cts.token).await() }.getOrNull()
        }
        if (fresh == null) cts.cancel()
        return fresh ?: recent
    }

    @SuppressLint("MissingPermission")
    private suspend fun platformCurrent(): Location? {
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }
        for (provider in providers) {
            val loc = withTimeoutOrNull(12_000L) {
                suspendCancellableCoroutine { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    LocationManagerCompat.getCurrentLocation(
                        locationManager, provider, signal,
                        ContextCompat.getMainExecutor(context),
                    ) { location -> if (cont.isActive) cont.resume(location) }
                }
            }
            if (loc != null) return loc
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): Location? =
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
}
