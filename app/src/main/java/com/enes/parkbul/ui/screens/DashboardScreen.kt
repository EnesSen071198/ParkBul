package com.enes.parkbul.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.enes.parkbul.LoadError
import com.enes.parkbul.UiState
import com.enes.parkbul.data.Category
import com.enes.parkbul.data.Place
import com.enes.parkbul.data.formatDistance
import com.enes.parkbul.data.formatTravel
import java.util.Locale

class DashboardActions(
    val onRefresh: () -> Unit,
    val onEnableLocation: () -> Unit,
    val onOpenCategory: (Category) -> Unit,
    val onOpenPlace: (Place) -> Unit,
    val onDirections: (Place) -> Unit,
    val onOpenMap: () -> Unit,
    val onSearch: () -> Unit,
)

private val TR = Locale("tr", "TR")

/** Ana ekran: her kategoride en yakın yeri tek bakışta gösteren kart ızgarası. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(state: UiState, actions: DashboardActions) {
    PullToRefreshBox(
        isRefreshing = false,
        onRefresh = actions.onRefresh,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        val gridState = rememberLazyGridState()
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                bottom = 24.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { DashboardHeader(state, actions.onRefresh, actions.onSearch) }
            item(span = { GridItemSpan(maxLineSpan) }, key = "map-banner") { MapBanner(actions.onOpenMap) }
            item(span = { GridItemSpan(maxLineSpan) }, key = "nearest-title") { SectionTitle("En yakınındakiler") }

            val error = state.error
            if (error != null && state.nearest.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    when (error) {
                        LoadError.LOCATION_OFF -> StateMessage(
                            Icons.Filled.LocationOff, "Konum kapalı",
                            "Yakınındaki yerleri bulmak için telefonun konum servisini (GPS) aç.",
                            "Konumu aç", actions.onEnableLocation,
                        )
                        LoadError.LOCATION_UNAVAILABLE -> StateMessage(
                            Icons.Filled.LocationOff, "Konum bulunamadı",
                            "GPS sinyali alınamadı. Wi-Fi'yi açıp tekrar dene.",
                            "Tekrar dene", actions.onRefresh,
                        )
                        LoadError.NETWORK -> StateMessage(
                            Icons.Filled.CloudOff, "Bağlantı sorunu",
                            "Sunuculara ulaşılamadı. İnternetini kontrol edip tekrar dene.",
                            "Tekrar dene", actions.onRefresh,
                        )
                    }
                }
            }
            if (state.nearestError && state.nearest.values.all { it == null } && error == null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    StateMessage(
                        Icons.Filled.CloudOff, "Yakındaki yerler yüklenemedi",
                        "Harita sunucusu şu an yoğun. Biraz sonra tekrar dene ya da bir kategoriye dokun.",
                        "Tekrar dene", actions.onRefresh,
                    )
                }
            }

            items(Category.featuredList, key = { it.name }, span = { GridItemSpan(2) }) { c ->
                NearestTile(
                    category = c,
                    place = state.nearest[c],
                    loading = state.nearestLoading && c !in state.nearest,
                    loaded = c in state.nearest,
                    failed = !state.nearestLoading && c !in state.nearest,
                    onClick = { actions.onOpenCategory(c) },
                    onDirections = actions.onDirections,
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "favorites") {
                FavoritesTile(state.favorites.size) { actions.onOpenCategory(Category.FAVORITES) }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "all-title") { SectionTitle("Tüm kategoriler") }
            categoryGroups("", actions.onOpenCategory)
            item(span = { GridItemSpan(maxLineSpan) }, key = "credit") {
                Text(
                    "Veri: © OpenStreetMap katkıcıları · Hava: Open-Meteo",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                )
            }
        }
        // Başlık kaydırılıp gidince durum çubuğunun altına zemin rengi koy (yazılar saate binmesin).
        val scrolled by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
        if (scrolled) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.background),
            )
        }
    }
}

@Composable
private fun DashboardHeader(state: UiState, onRefresh: () -> Unit, onSearch: () -> Unit) {
    val white = Color.White
    Box(
        Modifier
            // Izgaranın yan boşluklarını taşarak kenardan kenara uzan.
            .layout { measurable, constraints ->
                val extra = 32.dp.roundToPx()
                val w = constraints.maxWidth + extra
                val p = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                layout(constraints.maxWidth, p.height) { p.place(-extra / 2, 0) }
            }
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF004D40), Color(0xFF00695C), Color(0xFF26A69A))))
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = white.copy(alpha = 0.18f), contentColor = white, shape = CircleShape) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Place, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            state.placeName ?: if (state.userLocation != null) "Konumun" else "Konum alınıyor…",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onRefresh, colors = IconButtonDefaults.iconButtonColors(contentColor = white)) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Yenile")
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Nearo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = white.copy(alpha = 0.85f))
            Text(
                "Yakınında ne var?",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = white,
            )
            Spacer(Modifier.height(14.dp))
            Surface(
                onClick = onSearch,
                modifier = Modifier.padding(end = 12.dp).fillMaxWidth().height(52.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
            ) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Kırtasiye, fırın, otopark ara…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            state.weather?.let { w ->
                Spacer(Modifier.height(12.dp))
                Surface(color = white.copy(alpha = 0.16f), contentColor = white, shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(w.emoji, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("${w.tempC}°C · ${w.description}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(w.tip(Category.PARK), style = MaterialTheme.typography.bodySmall, color = white.copy(alpha = 0.85f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NearestTile(
    category: Category,
    place: Place?,
    loading: Boolean,
    loaded: Boolean,
    failed: Boolean,
    onClick: () -> Unit,
    onDirections: (Place) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 168.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(category.dark),
                contentAlignment = Alignment.Center,
            ) { Icon(category.icon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, "Tümünü gör", Modifier.size(18.dp), scheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "EN YAKIN ${category.label.uppercase(TR)}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isSystemInDarkTheme()) category.light else category.dark,
        )
        Spacer(Modifier.height(2.dp))
        when {
            place != null -> {
                Text(
                    place.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = 40.dp),
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            formatDistance(place.distanceMeters),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Text(
                            formatTravel(place),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    FilledIconButton(
                        onClick = { onDirections(place) },
                        modifier = Modifier.size(38.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = category.dark, contentColor = Color.White),
                    ) { Icon(Icons.Filled.Navigation, "Yol tarifi", Modifier.size(18.dp)) }
                }
            }
            failed -> Text(
                "Şu an yüklenemedi. Listeyi açmak için dokun.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            loading || !loaded -> {
                SkeletonLine(0.9f)
                Spacer(Modifier.height(6.dp))
                SkeletonLine(0.5f)
            }
            else -> Text(
                "3 km içinde bulunamadı. Daha geniş aramak için dokun.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SkeletonLine(fraction: Float) {
    Box(
        Modifier
            .fillMaxWidth(fraction)
            .height(14.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

@Composable
private fun FavoritesTile(count: Int, onClick: () -> Unit) {
    val c = Category.FAVORITES
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(c.dark),
            contentAlignment = Alignment.Center,
        ) { Icon(c.icon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Favorilerin", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (count == 0) "Kalbe dokunarak yer kaydet" else "$count kayıtlı yer",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}

/** "Haritada keşfet" kartı: Harita sekmesine geçer. */
@Composable
private fun MapBanner(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(scheme.primaryContainer, scheme.tertiaryContainer)))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Map, null, tint = scheme.onPrimary) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Haritada keşfet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = scheme.onPrimaryContainer)
            Text(
                "Çevrendeki yerleri haritada gör, kategoriye göre filtrele",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = scheme.onPrimaryContainer)
    }
}
