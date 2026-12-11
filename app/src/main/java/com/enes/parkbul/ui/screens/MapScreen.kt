package com.enes.parkbul.ui.screens

import android.graphics.RectF
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.enes.parkbul.UiState
import com.enes.parkbul.data.Category
import com.enes.parkbul.data.LatLon
import com.enes.parkbul.data.Place
import com.enes.parkbul.data.formatDistance
import com.enes.parkbul.data.formatTravel
import com.enes.parkbul.data.haversineMeters
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

class MapActions(
    val onCategory: (Category) -> Unit,
    val onSelect: (String?) -> Unit,
    val onSearchArea: (LatLon, Int) -> Unit,
    val onOpen: (Place) -> Unit,
    val onDirections: (Place) -> Unit,
    val onAllCategories: () -> Unit,
)

/** Ücretsiz, anahtarsız vektör harita (OpenStreetMap verisi). */
private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val SRC_PLACES = "nearo-places"
private const val SRC_ME = "nearo-me"
private const val LAYER_PLACES = "nearo-places-circle"

/** Varsayılan kamera (konum gelmeden önce): Türkiye ortası. */
private val FALLBACK = LatLon(39.0, 35.0)

/**
 * Google Haritalar benzeri harita ekranı: üstte kategori çipleri, haritada renkli işaretler,
 * altta kaydırılabilir yer kartları. Haritayı kaydırınca "Bu alanda ara" düğmesi çıkar.
 */
@Composable
fun MapScreen(state: UiState, actions: MapActions, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val current by rememberUpdatedState(actions)

    val mapView = remember {
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true))
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var movedAway by remember { mutableStateOf(false) }
    val startCenter = state.mapCenter ?: state.userLocation ?: FALLBACK
    // Kamera gerçek bir konuma (kullanıcı ya da arama merkezi) yerleştirildi mi?
    var cameraSet by remember { mutableStateOf(startCenter != FALLBACK) }

    // MapView yaşam döngüsünü ekranın yaşam döngüsüne bağla.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        var started = false
        var resumed = false
        mapView.onCreate(null)
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> if (!started) { mapView.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> if (!resumed) { mapView.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> if (resumed) { mapView.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> if (started) { mapView.onStop(); started = false }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            m.uiSettings.isCompassEnabled = true
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            m.cameraPosition = CameraPosition.Builder()
                .target(LatLng(startCenter.lat, startCenter.lon))
                .zoom(if (startCenter == FALLBACK) 5.0 else 13.5)
                .build()
            m.setStyle(Style.Builder().fromUri(STYLE_URL)) { s ->
                addLayers(s)
                style = s
            }
            m.addOnMapClickListener { latLng ->
                val p = m.projection.toScreenLocation(latLng)
                val r = with(density) { 22.dp.toPx() }
                val hit = m.queryRenderedFeatures(RectF(p.x - r, p.y - r, p.x + r, p.y + r), LAYER_PLACES)
                    .firstOrNull()?.getStringProperty("id")
                current.onSelect(hit)
                true
            }
            m.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) movedAway = true
            }
            map = m
        }
    }

    // İlk konum geldiğinde kamerayı oraya götür (harita konumdan önce açıldıysa).
    val me = state.userLocation
    val target = state.mapCenter ?: me
    LaunchedEffect(map, target) {
        val m = map ?: return@LaunchedEffect
        if (target != null && !cameraSet) {
            m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(target.lat, target.lon), 13.5))
            cameraSet = true
        }
    }

    // İşaretleri güncelle.
    val places = state.mapVisible
    LaunchedEffect(style, places, state.mapSelectedId) {
        val s = style ?: return@LaunchedEffect
        val features = places.map { p ->
            Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).apply {
                addStringProperty("id", p.id)
                addStringProperty("name", if (p.hasName) p.displayName else "")
                addStringProperty("color", p.category.hex)
                addBooleanProperty("sel", p.id == state.mapSelectedId)
            }
        }
        (s.getSource(SRC_PLACES) as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(features))
    }
    LaunchedEffect(style, me) {
        val s = style ?: return@LaunchedEffect
        val src = s.getSource(SRC_ME) as? GeoJsonSource ?: return@LaunchedEffect
        if (me != null) src.setGeoJson(Point.fromLngLat(me.lon, me.lat))
    }

    // Seçilen yere kamerayı kaydır ve alttaki kartı göster.
    val listState = rememberLazyListState()
    LaunchedEffect(state.mapSelectedId) {
        val sel = state.mapSelected ?: return@LaunchedEffect
        map?.animateCamera(CameraUpdateFactory.newLatLng(LatLng(sel.lat, sel.lon)), 350)
        val i = places.indexOfFirst { it.id == sel.id }
        if (i >= 0) listState.animateScrollToItem(i)
    }

    Box(modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        // ---- Üst: arama çubuğu + kategori çipleri ----
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp)) {
            Surface(
                onClick = actions.onAllCategories,
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(52.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
            ) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "${state.mapCategory.label} · haritada",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Filled.Apps, "Tüm kategoriler", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(10.dp))
            val chips = remember(state.mapCategory) {
                listOf(state.mapCategory) + Category.chipOrder.filter { it != state.mapCategory }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(chips, key = { it.name }) { c ->
                    val selected = c == state.mapCategory
                    FilterChip(
                        selected = selected,
                        onClick = { movedAway = false; actions.onCategory(c) },
                        label = { Text(c.label) },
                        leadingIcon = { Icon(c.icon, null, Modifier.size(18.dp), tint = if (selected) Color.White else c.dark) },
                        shape = CircleShape,
                        elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                        border = if (selected) null else BorderStroke(0.dp, Color.Transparent),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = c.dark,
                            selectedLabelColor = Color.White,
                        ),
                    )
                }
            }
            if (state.mapLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp).clip(CircleShape))
            }
            // "Bu alanda ara": harita elle kaydırılınca çıkar.
            AnimatedVisibility(
                visible = movedAway && !state.mapLoading,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically(),
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            ) {
                Surface(
                    onClick = {
                        val m = map ?: return@Surface
                        val bounds = m.projection.visibleRegion.latLngBounds
                        val c = bounds.center
                        val ne = bounds.northEast
                        val center = LatLon(c.latitude, c.longitude)
                        val radius = haversineMeters(center, LatLon(ne.latitude, ne.longitude)) * 0.8
                        movedAway = false
                        actions.onSearchArea(center, radius.toInt())
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp,
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bu alanda ara", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (state.mapError && places.isEmpty() && !state.mapLoading) {
                MapNote("Sunucu yanıt vermedi. \"Bu alanda ara\" ile tekrar dene.")
            } else if (!state.mapLoading && places.isEmpty() && state.mapCenter != null) {
                MapNote("Bu bölgede ${state.mapCategory.label.lowercase(TRL)} bulunamadı. Haritayı kaydırıp tekrar ara.")
            }
        }

        // ---- Alt: konum düğmesi + yer kartları ----
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 12.dp)) {
            SmallFloatingActionButton(
                onClick = {
                    val loc = state.userLocation ?: return@SmallFloatingActionButton
                    map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(loc.lat, loc.lon), 15.0), 500)
                },
                modifier = Modifier.align(Alignment.End).padding(end = 16.dp, bottom = 12.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
            ) { Icon(Icons.Filled.MyLocation, "Konumuma git") }

            if (places.isNotEmpty()) {
                LazyRow(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(places, key = { _, p -> p.id }) { _, p ->
                        MapPlaceCard(
                            place = p,
                            selected = p.id == state.mapSelectedId,
                            onClick = {
                                if (p.id == state.mapSelectedId) actions.onOpen(p) else actions.onSelect(p.id)
                            },
                            onDirections = { actions.onDirections(p) },
                        )
                    }
                }
            }
        }
    }
}

private val TRL = java.util.Locale("tr", "TR")

@Composable
private fun MapNote(text: String) {
    Surface(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MapPlaceCard(place: Place, selected: Boolean, onClick: () -> Unit, onDirections: () -> Unit) {
    val c = place.category
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .width(292.dp)
            .shadow(if (selected) 10.dp else 4.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(scheme.surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(c.dark),
            contentAlignment = Alignment.Center,
        ) { Icon(c.icon, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                place.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${formatDistance(place.distanceMeters)} · ${formatTravel(place)}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OpenBadge(place)
                place.address?.let {
                    if (place.openNow != null) Spacer(Modifier.width(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        FilledIconButton(
            onClick = onDirections,
            modifier = Modifier.size(40.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = c.dark, contentColor = Color.White),
        ) { Icon(Icons.Filled.Navigation, "Yol tarifi", Modifier.size(20.dp)) }
    }
}

/** Haritaya kendi katmanlarımızı ekler: konum noktası, renkli yer işaretleri, isim etiketleri. */
private fun addLayers(s: Style) {
    s.addSource(GeoJsonSource(SRC_ME))
    s.addSource(GeoJsonSource(SRC_PLACES))

    s.addLayer(
        CircleLayer("nearo-me-halo", SRC_ME).withProperties(
            PropertyFactory.circleRadius(16f),
            PropertyFactory.circleColor("#1A73E8"),
            PropertyFactory.circleOpacity(0.18f),
        )
    )
    s.addLayer(
        CircleLayer("nearo-me-dot", SRC_ME).withProperties(
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleColor("#1A73E8"),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(2.5f),
        )
    )
    val selected = Expression.eq(Expression.get("sel"), true)
    s.addLayer(
        CircleLayer(LAYER_PLACES, SRC_PLACES).withProperties(
            PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleRadius(
                Expression.switchCase(selected, Expression.literal(12f), Expression.literal(8f))
            ),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(
                Expression.switchCase(selected, Expression.literal(3.5f), Expression.literal(2f))
            ),
            PropertyFactory.circleSortKey(Expression.switchCase(selected, Expression.literal(1f), Expression.literal(0f))),
        )
    )
    s.addLayer(
        SymbolLayer("nearo-places-label", SRC_PLACES).withProperties(
            PropertyFactory.textField(Expression.get("name")),
            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
            PropertyFactory.textSize(12f),
            PropertyFactory.textAnchor("top"),
            PropertyFactory.textOffset(arrayOf(0f, 1.1f)),
            PropertyFactory.textColor("#202124"),
            PropertyFactory.textHaloColor("#FFFFFF"),
            PropertyFactory.textHaloWidth(1.5f),
            PropertyFactory.textMaxWidth(9f),
        ).apply { minZoom = 14.5f }
    )
}
