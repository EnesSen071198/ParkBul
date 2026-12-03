package com.enes.parkbul.data

import android.annotation.SuppressLint
import android.content.Context
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await

/** FusedLocationProvider ile anlık konumu alır. İzin kontrolü arayüz tarafında yapılır. */
class LocationProvider(context: Context) {

    private val client = LocationServices.getFusedLocationProviderClient(context)

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(): LatLon? {
        val cts = CancellationTokenSource()
        val fresh = runCatching {
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
        }.getOrNull()
        val loc = fresh ?: runCatching { client.lastLocation.await() }.getOrNull()
        return loc?.let { LatLon(it.latitude, it.longitude) }
    }
}
