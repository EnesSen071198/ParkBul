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
import com.enes.parkbul.data.Park
import com.enes.parkbul.ui.screens.HomeScreen
import com.enes.parkbul.ui.screens.PermissionScreen
import com.enes.parkbul.ui.theme.ParkBulTheme
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ParkBulTheme {
                // Surface, içindeki tüm yazılara temanın yazı rengini (onBackground) verir.
                // Yoksa renk belirtilmeyen yazılar varsayılan siyah kalır ve koyu temada okunmaz.
                Surface(color = MaterialTheme.colorScheme.background) { ParkBulApp() }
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

/** Parka yol tarifi: 3 km'ye kadar yürüyüş, daha uzaksa araç rotası. */
fun openDirections(context: Context, park: Park) {
    val mode = if (park.isWalkable) "walking" else "driving"
    openUri(context, "https://www.google.com/maps/dir/?api=1&destination=${park.lat},${park.lon}&travelmode=$mode")
}

/** Parkı Google Haritalar'da isimli bir işaretçiyle gösterir. */
fun openInMaps(context: Context, park: Park) {
    val label = Uri.encode(park.displayName)
    openUri(
        context,
        "geo:${park.lat},${park.lon}?q=${park.lat},${park.lon}($label)",
        fallback = "https://www.google.com/maps/search/?api=1&query=${park.lat},${park.lon}",
    )
}

/** Konumun çevresindeki tüm parkları Google Haritalar'da arar. */
fun openAllInMaps(context: Context, lat: Double, lon: Double) {
    openUri(
        context,
        "geo:$lat,$lon?q=${Uri.encode("park")}",
        fallback = "https://www.google.com/maps/search/park/@$lat,$lon,13z",
    )
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}

@Composable
fun ParkBulApp(vm: ParkViewModel = viewModel()) {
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

    HomeScreen(
        state = state,
        onRefresh = vm::refresh,
        onEnableLocation = enableLocation,
        onQueryChange = vm::setQuery,
        onRadiusChange = vm::setRadius,
        onToggleOnlyNamed = vm::toggleOnlyNamed,
        onShowOnMap = { openInMaps(context, it) },
        onOpenAllInMaps = {
            val loc = state.userLocation
            if (loc != null) openAllInMaps(context, loc.lat, loc.lon)
        },
        onDirections = { openDirections(context, it) },
    )
}
