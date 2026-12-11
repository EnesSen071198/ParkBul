package com.enes.parkbul

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.enes.parkbul.data.Category
import com.enes.parkbul.data.Place
import com.enes.parkbul.ui.screens.DetailActions
import com.enes.parkbul.ui.screens.DetailSheet
import com.enes.parkbul.ui.screens.CategoryScreen
import com.enes.parkbul.ui.screens.DashboardActions
import com.enes.parkbul.ui.screens.DashboardScreen
import com.enes.parkbul.ui.screens.HomeActions
import androidx.activity.compose.BackHandler
import com.enes.parkbul.ui.screens.PermissionScreen
import com.enes.parkbul.ui.screens.MapActions
import com.enes.parkbul.ui.screens.MapScreen
import com.enes.parkbul.ui.screens.CategoryPickerSheet
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import com.enes.parkbul.ui.theme.NearoTheme
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        org.maplibre.android.MapLibre.getInstance(this)
        val initialCategory = intent.getStringExtra("category")
            ?.let { name -> Category.entries.firstOrNull { it.name == name } }
        // Test/kısayol: --es map CAFE ile harita o kategoriyle açılır.
        val initialMap = intent.getStringExtra("map")
            ?.let { name -> Category.entries.firstOrNull { it.name == name } }
        setContent {
            NearoTheme {
                // Surface, içindeki tüm yazılara temanın yazı rengini (onBackground) verir.
                // Yoksa renk belirtilmeyen yazılar varsayılan siyah kalır ve koyu temada okunmaz.
                Surface(color = MaterialTheme.colorScheme.background) { NearoApp(initialCategory, initialMap) }
            }
        }
    }
}

private val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

private fun hasLocationPermission(context: Context): Boolean = LOCATION_PERMISSIONS.any {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Google Haritalar uygulamasını (yoksa tarayıcıyı) açar. */
private fun openUri(context: Context, uri: String, fallback: String? = null) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
        .onFailure { if (fallback != null) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallback))) } }
}

/** Yol tarifi: 3 km'ye kadar yürüyüş, daha uzaksa araç rotası. */
fun openDirections(context: Context, place: Place) {
    val mode = if (place.isWalkable) "walking" else "driving"
    openUri(context, "https://www.google.com/maps/dir/?api=1&destination=${place.lat},${place.lon}&travelmode=$mode")
}

/** Yeri Google Haritalar'da isimli bir işaretçiyle gösterir. */
fun openInMaps(context: Context, place: Place) {
    val label = Uri.encode(place.displayName)
    openUri(
        context,
        "geo:${place.lat},${place.lon}?q=${place.lat},${place.lon}($label)",
        fallback = "https://www.google.com/maps/search/?api=1&query=${place.lat},${place.lon}",
    )
}

/** Konumun çevresindeki tüm yerleri (seçili kategori) Google Haritalar'da arar. */
fun openAllInMaps(context: Context, lat: Double, lon: Double, query: String) {
    openUri(
        context,
        "geo:$lat,$lon?q=${Uri.encode(query)}",
        fallback = "https://www.google.com/maps/search/${Uri.encode(query)}/@$lat,$lon,14z",
    )
}

private fun sharePlace(context: Context, place: Place) {
    val text = "${place.displayName} (${place.category.label})\n" +
        "https://www.google.com/maps/search/?api=1&query=${place.lat},${place.lon}\n— Nearo ile paylaşıldı"
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, "Paylaş")) }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}

@Composable
fun NearoApp(initialCategory: Category? = null, initialMap: Category? = null, vm: PlaceViewModel = viewModel()) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(hasLocationPermission(context)) }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        granted = result.values.any { it }
        if (!granted) {
            val activity = context.findActivity()
            // "Bir daha sorma" seçildiyse sistem penceresi artık açılmaz: ayarlara yönlendir.
            permanentlyDenied = activity != null && LOCATION_PERMISSIONS.none {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
            }
        }
    }

    // GPS kapalıysa: Google'ın "Konumu aç" penceresi; o yoksa sistem konum ayarları.
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { vm.refresh() }

    val enableLocation: () -> Unit = {
        val request = LocationSettingsRequest.Builder()
            .addLocationRequest(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L).build())
            .setAlwaysShow(true)
            .build()
        runCatching {
            LocationServices.getSettingsClient(context).checkLocationSettings(request)
                .addOnSuccessListener { vm.refresh() }
                .addOnFailureListener { e ->
                    if (e is ResolvableApiException) {
                        settingsLauncher.launch(IntentSenderRequest.Builder(e.resolution).build())
                    } else {
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    }
                }
        }.onFailure { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
    }

    // Kullanıcı ayarlardan döndüğünde (izin ya da GPS açıldıysa) otomatik yenile.
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentState by rememberUpdatedState(state)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = hasLocationPermission(context)
                if (nowGranted && !granted) granted = true
                if (nowGranted && currentState.error == LoadError.LOCATION_OFF) vm.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        initialCategory?.let(vm::openCategory)
        initialMap?.let { vm.openMap(it) }
    }

    LaunchedEffect(granted) {
        if (granted && state.userLocation == null) vm.refresh()
    }

    if (!granted) {
        PermissionScreen(
            permanentlyDenied = permanentlyDenied,
            onRequest = {
                if (permanentlyDenied) openAppSettings(context) else permissionLauncher.launch(LOCATION_PERMISSIONS)
            },
        )
        return
    }

    BackHandler(enabled = state.screen != Screen.HOME) { vm.backToDashboard() }

    val homeActions = DashboardActions(
        onRefresh = vm::refresh,
        onEnableLocation = enableLocation,
        onOpenCategory = vm::openCategory,
        onOpenPlace = { vm.openDetail(it.id) },
        onDirections = { openDirections(context, it) },
        onOpenMap = { vm.openMap() },
        onSearch = { vm.showCategoryPicker(true) },
    )

    if (state.screen == Screen.CATEGORY) {
        CategoryScreen(
            state = state,
            actions = HomeActions(
                onBack = vm::backToDashboard,
                onRefresh = vm::refresh,
                onEnableLocation = enableLocation,
                onCategory = vm::setCategory,
                onQueryChange = vm::setQuery,
                onRadiusChange = vm::setRadius,
                onToggleOnlyNamed = vm::toggleOnlyNamed,
                onToggleFeature = vm::toggleFeature,
                onSort = vm::setSort,
                onOpen = { vm.openDetail(it.id) },
                onShowOnMap = { openInMaps(context, it) },
                onOpenAllInMaps = { vm.openMap(state.category) },
                onDirections = { openDirections(context, it) },
                onToggleFavorite = vm::toggleFavorite,
            ),
        )
    } else {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                if (state.screen == Screen.MAP) MapScreen(
                    state = state,
                    actions = MapActions(
                        onCategory = vm::setMapCategory,
                        onSelect = vm::selectMapPlace,
                        onSearchArea = vm::searchMap,
                        onOpen = { vm.openDetail(it.id) },
                        onDirections = { openDirections(context, it) },
                        onAllCategories = { vm.showCategoryPicker(true) },
                    ),
                ) else DashboardScreen(state = state, actions = homeActions)
            }
            NavigationBar {
                NavigationBarItem(
                    selected = state.screen == Screen.HOME,
                    onClick = { vm.showTab(Screen.HOME) },
                    icon = { Icon(Icons.Filled.Explore, null) },
                    label = { Text("Keşfet") },
                )
                NavigationBarItem(
                    selected = state.screen == Screen.MAP,
                    onClick = { vm.showTab(Screen.MAP) },
                    icon = { Icon(Icons.Filled.Map, null) },
                    label = { Text("Harita") },
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { vm.openCategory(Category.FAVORITES) },
                    icon = { Icon(Icons.Filled.FavoriteBorder, null) },
                    label = { Text("Favoriler") },
                )
            }
        }
    }

    if (state.showCategoryPicker) {
        CategoryPickerSheet(
            onPick = { c -> if (state.screen == Screen.MAP) vm.openMap(c) else vm.openCategory(c) },
            onDismiss = { vm.showCategoryPicker(false) },
        )
    }

    state.detail?.let { place ->
        DetailSheet(
            place = place,
            isFavorite = place.id in state.favoriteIds,
            actions = DetailActions(
                onDismiss = { vm.openDetail(null) },
                onDirections = { openDirections(context, it) },
                onShowOnMap = { openInMaps(context, it) },
                onCall = { phone -> openUri(context, "tel:" + phone.filter { ch -> ch.isDigit() || ch == '+' }) },
                onWeb = { url -> openUri(context, if (url.startsWith("http")) url else "https://$url") },
                onShare = { sharePlace(context, it) },
                onToggleFavorite = vm::toggleFavorite,
            ),
        )
    }
}
