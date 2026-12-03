package com.enes.parkbul.ui.screens

import android.graphics.Color as AColor
import android.graphics.drawable.GradientDrawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.enes.parkbul.ParkUiState
import com.enes.parkbul.R
import com.enes.parkbul.RADIUS_OPTIONS_KM
import com.enes.parkbul.data.LatLon
import com.enes.parkbul.data.Park
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import kotlin.math.abs

private fun LatLon.toGeo() = GeoPoint(lat, lon)

/** CARTO harita karoları: OSM verisi, sade ve modern görünüm, API anahtarı gerekmez. */
private fun cartoTiles(dark: Boolean): XYTileSource {
    val style = if (dark) "dark_all" else "rastertiles/voyager"
    return XYTileSource(
        if (dark) "CartoDark" else "CartoVoyager", 0, 20, 256, ".png",
        arrayOf("a", "b", "c", "d").map { "https://$it.basemaps.cartocdn.com/$style/" }.toTypedArray(),
        "© OpenStreetMap katkıcıları © CARTO",
    )
}

/** Yarıçapa göre uygun yakınlaştırma seviyesi. */
private fun zoomFor(radiusKm: Int): Double = when {
    radiusKm <= 1 -> 15.0
    radiusKm <= 2 -> 14.0
    radiusKm <= 5 -> 13.0
    else -> 12.0
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MapScreen(
    state: ParkUiState,
    onSelect: (String?) -> Unit,
    onRadiusChange: (Int) -> Unit,
    onDirections: (Park) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dark = isSystemInDarkTheme()
    val parks = state.visibleParks
    val currentParks by rememberUpdatedState(parks)
    val currentSelected by rememberUpdatedState(state.selectedParkId)

    val mapView = remember {
        MapView(context).apply {
            setTileSource(cartoTiles(dark))
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            isVerticalMapRepetitionEnabled = false
            controller.setZoom(14.0)
            state.userLocation?.let { controller.setCenter(it.toGeo()) }
        }
    }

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

    // Kamera: seçili park varsa ona, yoksa kullanıcının konumuna.
    LaunchedEffect(state.selectedParkId) {
        state.selectedPark?.let {
            if (mapView.zoomLevelDouble < 15.0) mapView.controller.setZoom(15.5)
            mapView.controller.animateTo(GeoPoint(it.lat, it.lon))
        }
    }
    LaunchedEffect(state.userLocation, state.radiusKm) {
        if (state.selectedPark == null) {
            state.userLocation?.let {
                mapView.controller.setZoom(zoomFor(state.radiusKm))
                mapView.controller.animateTo(it.toGeo())
            }
        }
    }

    // Alt kaydırmalı kartlar (carousel) ↔ harita senkronu.
    val listState = rememberLazyListState()
    LaunchedEffect(state.selectedParkId, parks.size) {
        val index = parks.indexOfFirst { it.id == state.selectedParkId }
        if (index >= 0) {
            // Kartı ekranın ortasına getir (snap davranışıyla aynı hizada).
            val info = listState.layoutInfo
            val itemSize = info.visibleItemsInfo.firstOrNull()?.size ?: 0
            val viewport = info.viewportEndOffset - info.viewportStartOffset
            listState.animateScrollToItem(index, -((viewport - itemSize) / 2))
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .drop(1) // ilk değer (kaydırma yok) seçim yapmasın
            .filter { !it }
            .collect {
                val info = listState.layoutInfo
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
                val closest = info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }
                val park = closest?.let { currentParks.getOrNull(it.index) }
                if (park != null && park.id != currentSelected) onSelect(park.id)
            }
    }

    Box(modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { map -> renderOverlays(map, state, onSelect) },
        )

        // Üst bilgi kartı + yarıçap seçimi
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        state.placeName ?: "Yakınındaki parklar",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (state.isLoading) "Parklar aranıyor…" else "${parks.size} park · ${state.radiusKm} km içinde",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RADIUS_OPTIONS_KM.forEach { km ->
                            FilterChip(
                                selected = state.radiusKm == km,
                                onClick = { onRadiusChange(km) },
                                label = { Text("$km km", fontSize = 13.sp) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }
                    if (state.isLoading) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
        }

        // Alt kısım: konumuma dön + park kartları
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            FloatingActionButton(
                onClick = {
                    onSelect(null)
                    state.userLocation?.let {
                        mapView.controller.setZoom(zoomFor(state.radiusKm))
                        mapView.controller.animateTo(it.toGeo())
                    }
                },
                modifier = Modifier.align(Alignment.End).padding(end = 16.dp, bottom = 12.dp),
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = "Konumuma dön")
            }
            if (parks.isNotEmpty()) {
                LazyRow(
                    state = listState,
                    flingBehavior = rememberSnapFlingBehavior(listState),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(parks, key = { _, p -> p.id }) { _, park ->
                        CarouselCard(
                            park = park,
                            selected = park.id == state.selectedParkId,
                            onClick = { onSelect(park.id) },
                            onDirections = { onDirections(park) },
                        )
                    }
                }
            }
            Text(
                "© OpenStreetMap © CARTO",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 6.dp),
            )
        }
    }
}

@Composable
private fun CarouselCard(park: Park, selected: Boolean, onClick: () -> Unit, onDirections: () -> Unit) {
    Surface(
        modifier = Modifier.width(300.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ParkAvatar(size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        park.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    WalkInfo(park)
                }
                DistancePill(park.distanceMeters)
            }
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = onDirections, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Filled.Navigation, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Yol tarifi al")
            }
        }
    }
}

/** Haritadaki işaretçileri (marker) ve yarıçap dairesini yeniden çizer. */
private fun renderOverlays(map: MapView, state: ParkUiState, onSelect: (String?) -> Unit) {
    val ctx = map.context
    map.overlays.clear()

    state.userLocation?.let { me ->
        val circle = Polygon(map).apply {
            setPoints(Polygon.pointsAsCircle(me.toGeo(), state.radiusKm * 1000.0))
            fillPaint.color = AColor.argb(24, 46, 125, 50)
            outlinePaint.color = AColor.argb(140, 46, 125, 50)
            outlinePaint.strokeWidth = 4f
            setOnClickListener { _, _, _ -> false }
        }
        map.overlays.add(circle)
    }

    val pin = ContextCompat.getDrawable(ctx, R.drawable.ic_park_pin)
    val pinSelected = ContextCompat.getDrawable(ctx, R.drawable.ic_park_pin_selected)

    // Seçili park en üstte çizilsin diye sona ekleniyor.
    state.visibleParks.sortedBy { it.id == state.selectedParkId }.forEach { park ->
        val selected = park.id == state.selectedParkId
        map.overlays.add(Marker(map).apply {
            position = GeoPoint(park.lat, park.lon)
            title = park.displayName
            icon = if (selected) pinSelected else pin
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            setOnMarkerClickListener { _, _ ->
                onSelect(park.id)
                true
            }
        })
    }

    state.userLocation?.let { me ->
        val density = ctx.resources.displayMetrics.density
        val dot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(AColor.parseColor("#1E88E5"))
            setStroke((3 * density).toInt(), AColor.WHITE)
            setSize((22 * density).toInt(), (22 * density).toInt())
        }
        map.overlays.add(Marker(map).apply {
            position = me.toGeo()
            title = "Buradasın"
            icon = dot
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setOnMarkerClickListener { _, _ -> true }
        })
    }

    map.invalidate()
}
