package com.enes.parkbul.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.enes.parkbul.LoadError
import com.enes.parkbul.RADIUS_OPTIONS_KM
import com.enes.parkbul.SortMode
import com.enes.parkbul.UiState
import com.enes.parkbul.data.Category
import com.enes.parkbul.data.Feature
import com.enes.parkbul.data.Place
import com.enes.parkbul.data.Weather
import com.enes.parkbul.data.formatDistance
import com.enes.parkbul.data.formatTravel
import java.util.Locale

/** Ekrandaki tüm kullanıcı eylemleri. */
class HomeActions(
    val onRefresh: () -> Unit,
    val onEnableLocation: () -> Unit,
    val onCategory: (Category) -> Unit,
    val onQueryChange: (String) -> Unit,
    val onRadiusChange: (Int) -> Unit,
    val onToggleOnlyNamed: () -> Unit,
    val onToggleFeature: (Feature) -> Unit,
    val onSort: (SortMode) -> Unit,
    val onOpen: (Place) -> Unit,
    val onShowOnMap: (Place) -> Unit,
    val onOpenAllInMaps: () -> Unit,
    val onDirections: (Place) -> Unit,
    val onToggleFavorite: (Place) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(state: UiState, actions: HomeActions, modifier: Modifier = Modifier) {
    val category = state.category
    val places = state.visible
    val favoriteIds = state.favoriteIds
    val featured = places.firstOrNull()
        ?.takeIf { state.query.isBlank() && state.sort == SortMode.DISTANCE && category != Category.FAVORITES }
    val rest = if (featured != null) places.drop(1) else places

    PullToRefreshBox(
        isRefreshing = state.isLoading && state.places.isNotEmpty(),
        onRefresh = actions.onRefresh,
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") { Header(state, places.size, actions) }
            item(key = "categories") { CategoryRow(category, actions.onCategory) }
            state.weather?.let { w -> item(key = "weather") { WeatherCard(w, category) } }
            item(key = "filters") { Filters(state, actions) }

            when {
                category == Category.FAVORITES && state.favorites.isEmpty() -> item {
                    StateMessage(
                        Icons.Filled.FavoriteBorder,
                        "Henüz favorin yok",
                        "Bir yerin yanındaki kalbe dokunarak favorilere ekleyebilirsin.",
                    )
                }
                state.isLoading && state.places.isEmpty() && category.isSearchable -> items(5) {
                    SkeletonCard(Modifier.padding(horizontal = 16.dp))
                }
                state.error != null && state.places.isEmpty() && category.isSearchable -> item {
                    ErrorBlock(state.error, actions.onRefresh, actions.onEnableLocation)
                }
                places.isEmpty() && !state.isLoading -> item {
                    StateMessage(
                        Icons.Filled.SearchOff,
                        "Sonuç bulunamadı",
                        when {
                            state.query.isNotBlank() -> "\"${state.query}\" aramasıyla eşleşen yer yok."
                            state.features.isNotEmpty() -> "Seçili filtrelere uyan yer yok. Bazı filtreleri kaldırmayı dene."
                            else -> "${state.radiusKm} km içinde kayıtlı ${category.label.lowercase(TR)} yok. Mesafeyi artırmayı dene."
                        },
                        action = if (state.radiusKm < RADIUS_OPTIONS_KM.last() && state.features.isEmpty()) "Mesafeyi artır" else null,
                        onAction = { RADIUS_OPTIONS_KM.firstOrNull { it > state.radiusKm }?.let(actions.onRadiusChange) },
                    )
                }
                else -> {
                    if (featured != null) {
                        item(key = "featured") { FeaturedCard(featured, actions) }
                    }
                    if (rest.isNotEmpty()) {
                        item(key = "title") {
                            Text(
                                if (featured != null) "Diğer ${category.plural}" else "Sonuçlar",
                                modifier = Modifier.padding(start = 20.dp, top = 8.dp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                    items(rest, key = { it.id }) { place ->
                        PlaceRow(
                            place = place,
                            isFavorite = place.id in favoriteIds,
                            onClick = { actions.onOpen(place) },
                            onToggleFavorite = { actions.onToggleFavorite(place) },
                        )
                    }
                }
            }
        }

        // Renkli başlık durum çubuğunun altından tamamen çıktıysa arka plan şeridini göster.
        val statusBarPx = WindowInsets.statusBars.getTop(LocalDensity.current)
        val scrolledPastHeader by remember {
            derivedStateOf {
                val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                listState.firstVisibleItemIndex > 0 ||
                    (first != null && first.size - listState.firstVisibleItemScrollOffset < statusBarPx)
            }
        }
        if (scrolledPastHeader) {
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

private val TR = Locale("tr", "TR")

@Composable
private fun Header(state: UiState, count: Int, actions: HomeActions) {
    val c = state.category
    val gradient = Brush.linearGradient(listOf(c.dark, c.dark, c.light))
    val white = Color.White
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(gradient)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 20.dp),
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
                val iconColors = IconButtonDefaults.iconButtonColors(contentColor = white)
                if (c.isSearchable) {
                    IconButton(onClick = actions.onOpenAllInMaps, colors = iconColors) {
                        Icon(Icons.Filled.Map, contentDescription = "Google Haritalar'da göster")
                    }
                }
                IconButton(onClick = actions.onRefresh, colors = iconColors) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Yenile")
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Nearo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = white.copy(alpha = 0.85f),
            )
            Text(
                if (c == Category.FAVORITES) "Favori yerlerin" else "En yakın ${c.plural}",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = white,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    state.isLoading && state.places.isEmpty() && c.isSearchable -> "Aranıyor…"
                    c == Category.FAVORITES -> "$count kayıtlı yer"
                    else -> "$count sonuç · ${state.radiusKm} km içinde"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = white.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(16.dp))
            TextField(
                value = state.query,
                onValueChange = actions.onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .shadow(6.dp, RoundedCornerShape(20.dp)),
                placeholder = { Text("İsimle ara") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { actions.onQueryChange("") }) { Icon(Icons.Filled.Clear, "Temizle") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
    }
}

@Composable
private fun CategoryRow(selected: Category, onSelect: (Category) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(Category.entries.toList(), key = { it.name }) { c ->
            FilterChip(
                selected = c == selected,
                onClick = { onSelect(c) },
                label = { Text(c.label) },
                leadingIcon = { Icon(c.icon, null, Modifier.size(18.dp)) },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = c.dark,
                    selectedLabelColor = Color.White,
                    selectedLeadingIconColor = Color.White,
                ),
            )
        }
    }
}

@Composable
private fun WeatherCard(w: Weather, category: Category) {
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(w.emoji, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${w.tempC}°C · ${w.description}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(w.tip(category), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "💨 ${w.windKmh} km/sa",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Filters(state: UiState, actions: HomeActions) {
    val c = state.category
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (c.isSearchable) {
            Text(
                "Arama mesafesi (km)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                RADIUS_OPTIONS_KM.forEachIndexed { index, km ->
                    SegmentedButton(
                        selected = state.radiusKm == km,
                        onClick = { actions.onRadiusChange(km) },
                        shape = SegmentedButtonDefaults.itemShape(index, RADIUS_OPTIONS_KM.size),
                        icon = {},
                        label = { Text("$km", maxLines = 1) },
                    )
                }
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val next = if (state.sort == SortMode.DISTANCE) SortMode.NAME else SortMode.DISTANCE
            FilterChip(
                selected = state.sort != SortMode.DISTANCE,
                onClick = { actions.onSort(next) },
                label = { Text("Sırala: ${state.sort.label}") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, null, Modifier.size(18.dp)) },
            )
            c.features.forEach { f ->
                FilterChip(
                    selected = f in state.features,
                    onClick = { actions.onToggleFeature(f) },
                    label = { Text(f.label) },
                )
            }
            if (c.isSearchable) {
                FilterChip(
                    selected = !state.onlyNamed,
                    onClick = actions.onToggleOnlyNamed,
                    label = { Text("İsimsizleri de göster") },
                )
            }
        }
    }
}

@Composable
fun OpenBadge(place: Place) {
    val open = place.openNow ?: return
    val (text, color) = if (open) "Açık" to Color(0xFF2E7D32) else "Kapalı" to Color(0xFFC62828)
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        modifier = Modifier.clip(CircleShape).background(color).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun FeaturedCard(place: Place, actions: HomeActions) {
    val scheme = MaterialTheme.colorScheme
    val c = place.category
    Box(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(scheme.primaryContainer, scheme.secondaryContainer)))
            .clickable { actions.onOpen(place) }
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Star, null, Modifier.size(16.dp), scheme.tertiary)
                Spacer(Modifier.width(6.dp))
                Text(
                    "EN YAKIN ${c.label.uppercase(TR)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onPrimaryContainer,
                )
                Spacer(Modifier.weight(1f))
                OpenBadge(place)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryAvatar(c, size = 64.dp, container = c.dark, content = Color.White)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        place.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        formatDistance(place.distanceMeters) + " · " + formatTravel(place),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { actions.onDirections(place) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.dark, contentColor = Color.White),
                ) {
                    Icon(Icons.Filled.Navigation, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Yol tarifi")
                }
                OutlinedButton(
                    onClick = { actions.onShowOnMap(place) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Filled.Map, null, Modifier.size(18.dp), tint = scheme.onPrimaryContainer)
                    Spacer(Modifier.width(6.dp))
                    Text("Haritada aç", color = scheme.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
private fun PlaceRow(place: Place, isFavorite: Boolean, onClick: () -> Unit, onToggleFavorite: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryAvatar(place.category)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                place.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                WalkInfo(place)
                if (place.openNow != null) {
                    Spacer(Modifier.width(8.dp))
                    OpenBadge(place)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            DistancePill(place.distanceMeters)
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(40.dp)) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (isFavorite) "Favorilerden çıkar" else "Favorilere ekle",
                    tint = if (isFavorite) Color(0xFFE91E63) else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ErrorBlock(error: LoadError, onRetry: () -> Unit, onEnableLocation: () -> Unit) {
    when (error) {
        LoadError.LOCATION_OFF -> StateMessage(
            Icons.Filled.LocationOff,
            "Konum kapalı",
            "Yakınındaki yerleri bulabilmek için telefonun konum servisini (GPS) açman gerekiyor.",
            "Konumu aç",
            onEnableLocation,
        )
        LoadError.LOCATION_UNAVAILABLE -> StateMessage(
            Icons.Filled.LocationOff,
            "Konum bulunamadı",
            "GPS sinyali alınamadı. Açık alana çıkıp ya da Wi-Fi'yi açıp tekrar dene.",
            "Tekrar dene",
            onRetry,
        )
        LoadError.NETWORK -> StateMessage(
            Icons.Filled.CloudOff,
            "Yerler yüklenemedi",
            "Sunuculara ulaşılamadı. İnternet bağlantını kontrol edip tekrar dene.",
            "Tekrar dene",
            onRetry,
        )
    }
}
