package com.enes.parkbul.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.enes.parkbul.LoadError
import com.enes.parkbul.ParkUiState
import com.enes.parkbul.RADIUS_OPTIONS_KM
import com.enes.parkbul.data.Park
import com.enes.parkbul.data.formatDistance
import com.enes.parkbul.data.formatTravel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: ParkUiState,
    onRefresh: () -> Unit,
    onEnableLocation: () -> Unit,
    onQueryChange: (String) -> Unit,
    onRadiusChange: (Int) -> Unit,
    onToggleOnlyNamed: () -> Unit,
    onShowOnMap: (Park) -> Unit,
    onOpenAllInMaps: () -> Unit,
    onDirections: (Park) -> Unit,
    modifier: Modifier = Modifier,
) {
    val parks = state.visibleParks
    val featured = parks.firstOrNull()?.takeIf { state.query.isBlank() }
    val rest = if (featured != null) parks.drop(1) else parks

    PullToRefreshBox(
        isRefreshing = state.isLoading && state.parks.isNotEmpty(),
        onRefresh = onRefresh,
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
            item(key = "header") { Header(state, parks.size, onRefresh, onOpenAllInMaps, onQueryChange) }
            item(key = "filters") { Filters(state, onRadiusChange, onToggleOnlyNamed) }

            when {
                state.isLoading && state.parks.isEmpty() -> items(5) {
                    SkeletonCard(Modifier.padding(horizontal = 16.dp))
                }
                state.error != null && state.parks.isEmpty() -> item { ErrorBlock(state.error, onRefresh, onEnableLocation) }
                parks.isEmpty() && !state.isLoading -> item {
                    StateMessage(
                        Icons.Filled.SearchOff,
                        "Park bulunamadı",
                        if (state.query.isNotBlank()) "\"${state.query}\" aramasıyla eşleşen park yok."
                        else "${state.radiusKm} km içinde kayıtlı park yok. Mesafeyi artırmayı dene.",
                        action = if (state.radiusKm < RADIUS_OPTIONS_KM.last()) "Mesafeyi artır" else null,
                        onAction = {
                            RADIUS_OPTIONS_KM.firstOrNull { it > state.radiusKm }?.let(onRadiusChange)
                        },
                    )
                }
                else -> {
                    if (featured != null) {
                        item(key = "featured") {
                            FeaturedCard(featured, onShowOnMap = { onShowOnMap(featured) }, onDirections = { onDirections(featured) })
                        }
                    }
                    if (rest.isNotEmpty()) {
                        item(key = "title") {
                            Text(
                                if (featured != null) "Diğer parklar" else "Sonuçlar",
                                modifier = Modifier.padding(start = 20.dp, top = 8.dp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    items(rest, key = { it.id }) { park ->
                        ParkRow(park, onClick = { onShowOnMap(park) }, onDirections = { onDirections(park) })
                    }
                }
            }
        }
        // Liste yukarı kaydırılınca durum çubuğunun (saat, pil) altında yazı görünmesin.
        val statusBarPx = WindowInsets.statusBars.getTop(LocalDensity.current)
        val scrolledPastHeader by remember {
            derivedStateOf {
                // Yeşil başlık durum çubuğunun altından tamamen çıktıysa arka plan şeridini göster.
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

@Composable
private fun Header(
    state: ParkUiState,
    count: Int,
    onRefresh: () -> Unit,
    onOpenAllInMaps: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    // Sabit koyu yeşil tonlar: açık ve koyu temada beyaz yazı okunur kalır.
    val gradient = Brush.linearGradient(listOf(Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF43A047)))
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
                Surface(color = Color.White.copy(alpha = 0.18f), contentColor = Color.White, shape = CircleShape) {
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
                IconButton(onClick = onOpenAllInMaps, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)) {
                    Icon(Icons.Filled.Map, contentDescription = "Tüm parkları Google Haritalar'da aç")
                }
                IconButton(onClick = onRefresh, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Yenile")
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Yakınındaki", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f))
            Text(
                "Yeşil alanlar",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (state.isLoading && state.parks.isEmpty()) "Parklar aranıyor…"
                else "$count park · ${state.radiusKm} km içinde",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(16.dp))
            TextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .shadow(6.dp, RoundedCornerShape(20.dp)),
                placeholder = { Text("Park adı ara") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Filled.Clear, "Temizle") }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Filters(state: ParkUiState, onRadiusChange: (Int) -> Unit, onToggleOnlyNamed: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    onClick = { onRadiusChange(km) },
                    shape = SegmentedButtonDefaults.itemShape(index, RADIUS_OPTIONS_KM.size),
                    icon = {},
                    label = { Text("$km", maxLines = 1) },
                )
            }
        }
        FilterChip(
            selected = !state.onlyNamed,
            onClick = onToggleOnlyNamed,
            label = { Text("İsimsiz alanları da göster") },
        )
    }
}

@Composable
private fun FeaturedCard(park: Park, onShowOnMap: () -> Unit, onDirections: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(scheme.primaryContainer, scheme.secondaryContainer)))
            .clickable(onClick = onShowOnMap)
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Star, null, Modifier.size(16.dp), scheme.tertiary)
                Spacer(Modifier.width(6.dp))
                Text(
                    "EN YAKIN PARK",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ParkAvatar(size = 64.dp, container = scheme.primary, content = scheme.onPrimary)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        park.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        formatDistance(park.distanceMeters) + " · " + formatTravel(park),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
            park.openingHours?.let {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Schedule, null, Modifier.size(16.dp), scheme.onPrimaryContainer)
                    Spacer(Modifier.width(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onPrimaryContainer, maxLines = 1)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onDirections, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Filled.Navigation, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Yol tarifi")
                }
                OutlinedButton(onClick = onShowOnMap, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Filled.Map, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Haritada aç")
                }
            }
        }
    }
}

@Composable
private fun ParkRow(park: Park, onClick: () -> Unit, onDirections: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ParkAvatar()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                park.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            WalkInfo(park)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            DistancePill(park.distanceMeters)
            Spacer(Modifier.height(6.dp))
            FilledTonalIconButton(onClick = onDirections, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Navigation, contentDescription = "Yol tarifi", modifier = Modifier.size(18.dp))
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
            "Yakınındaki parkları bulabilmek için telefonun konum servisini (GPS) açman gerekiyor.",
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
            "Parklar yüklenemedi",
            "Park sunucularına ulaşılamadı. İnternet bağlantını kontrol edip tekrar dene.",
            "Tekrar dene",
            onRetry,
        )
    }
}
