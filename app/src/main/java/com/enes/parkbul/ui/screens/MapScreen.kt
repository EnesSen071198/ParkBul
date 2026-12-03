package com.enes.parkbul.ui.screens

import android.graphics.Color as AColor
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.enes.parkbul.ParkUiState
import com.enes.parkbul.R
import com.enes.parkbul.data.LatLon
import com.enes.parkbul.data.Park
import com.enes.parkbul.data.formatWalk
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

private fun LatLon.toGeo() = GeoPoint(lat, lon)

/** Yarıçapa göre uygun yakınlaştırma seviyesi. */
private fun zoomFor(radiusKm: Int): Double = when {
    radiusKm <= 1 -> 15.0
    radiusKm <= 2 -> 14.0
    radiusKm <= 5 -> 13.0
    else -> 12.0
}

@Composable
fun MapScreen(
    state: ParkUiState,
    onSelect: (String?) -> Unit,
    onDirections: (Park) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            controller.setZoom(14.0)
        }
    }

    // Harita yaşam döngüsü (lifecycle): ekran arka plana geçince karo indirmeyi durdur.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // Seçili park değişince haritayı ona kaydır; seçim yoksa kullanıcının konumuna.
    LaunchedEffect(state.selectedParkId, state.userLocation, state.radiusKm) {
        val target = state.selectedPark?.let { GeoPoint(it.lat, it.lon) } ?: state.userLocation?.toGeo()
        if (target != null) {
            mapView.controller.setZoom(if (state.selectedPark != null) 16.0 else zoomFor(state.radiusKm))
            mapView.controller.animateTo(target)
        }
    }

    Box(modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { map -> renderOverlays(map, state, onSelect) },
        )

        SmallFloatingActionButton(
            onClick = {
                onSelect(null)
                state.userLocation?.let {
                    mapView.controller.setZoom(zoomFor(state.radiusKm))
                    mapView.controller.animateTo(it.toGeo())
                }
            },
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
        ) {
            Icon(Icons.Filled.MyLocation, contentDescription = "Konumuma dön")
        }

        state.selectedPark?.let { park ->
            ElevatedCard(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                park.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                formatWalk(park.walkingMinutes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DistanceBadge(park.distanceMeters)
                        IconButton(onClick = { onSelect(null) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Kapat")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(onClick = { onDirections(park) }) {
                            Icon(Icons.Filled.Navigation, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Yol tarifi al")
                        }
                    }
                }
            }
        }
    }
}

/** Haritadaki işaretçileri (marker) ve yarıçap dairesini yeniden çizer. */
private fun renderOverlays(map: MapView, state: ParkUiState, onSelect: (String?) -> Unit) {
    val ctx = map.context
    map.overlays.clear()

    state.userLocation?.let { me ->
        // Arama yarıçapı dairesi
        val circle = Polygon(map).apply {
            setPoints(Polygon.pointsAsCircle(me.toGeo(), state.radiusKm * 1000.0))
            fillPaint.color = AColor.argb(28, 46, 125, 50)
            outlinePaint.color = AColor.argb(120, 46, 125, 50)
            outlinePaint.strokeWidth = 3f
            setOnClickListener { _, _, _ -> false }
        }
        map.overlays.add(circle)
    }

    val pin = ContextCompat.getDrawable(ctx, R.drawable.ic_park_pin)
    val pinSelected = ContextCompat.getDrawable(ctx, R.drawable.ic_park_pin_selected)

    state.visibleParks.forEach { park ->
        val selected = park.id == state.selectedParkId
        val marker = Marker(map).apply {
            position = GeoPoint(park.lat, park.lon)
            title = park.displayName
            icon = if (selected) pinSelected else pin
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            setOnMarkerClickListener { _, _ ->
                onSelect(park.id)
                true
            }
        }
        map.overlays.add(marker)
    }

    state.userLocation?.let { me ->
        val density = ctx.resources.displayMetrics.density
        val dot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(AColor.parseColor("#1E88E5"))
            setStroke((3 * density).toInt(), AColor.WHITE)
            setSize((20 * density).toInt(), (20 * density).toInt())
        }
        val meMarker = Marker(map).apply {
            position = me.toGeo()
            title = "Buradasın"
            icon = dot
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setOnMarkerClickListener { _, _ -> true }
        }
        map.overlays.add(meMarker)
    }

    map.invalidate()
}
