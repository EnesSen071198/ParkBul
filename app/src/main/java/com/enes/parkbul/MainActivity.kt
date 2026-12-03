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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.enes.parkbul.ui.screens.MapScreen
import com.enes.parkbul.ui.screens.PermissionScreen
import com.enes.parkbul.ui.theme.ParkBulTheme
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import org.osmdroid.config.Configuration

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // osmdroid harita karolarını indirirken kimlik (User-Agent) ister; yoksa sunucular engeller.
        Configuration.getInstance().apply {
            load(applicationContext, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = "ParkBul/1.0 ($packageName)"
        }
        enableEdgeToEdge()
        val initialTab = intent.getIntExtra("tab", 0)
        setContent { ParkBulTheme { ParkBulApp(initialTab = initialTab) } }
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

/** Seçilen parka yürüyüş yol tarifi açar (Google Haritalar uygulaması ya da tarayıcı). */
fun openDirections(context: Context, park: Park) {
    val uri = Uri.parse(
        "https://www.google.com/maps/dir/?api=1&destination=${park.lat},${park.lon}&travelmode=walking"
    )
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}

@Composable
fun ParkBulApp(initialTab: Int = 0, vm: ParkViewModel = viewModel()) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(hasLocationPermission(context)) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }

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

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(if (tab == 0) Icons.Filled.Explore else Icons.Outlined.Explore, null) },
                    label = { Text("Keşfet") },
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(if (tab == 1) Icons.Filled.Map else Icons.Outlined.Map, null) },
                    label = { Text("Harita") },
                )
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(bottom = padding.calculateBottomPadding())
        val onDirections: (Park) -> Unit = { openDirections(context, it) }
        when (tab) {
            0 -> HomeScreen(
                state = state,
                onRefresh = vm::refresh,
                onEnableLocation = enableLocation,
                onQueryChange = vm::setQuery,
                onRadiusChange = vm::setRadius,
                onToggleOnlyNamed = vm::toggleOnlyNamed,
                onShowOnMap = { park -> vm.select(park.id); tab = 1 },
                onDirections = onDirections,
                modifier = modifier,
            )
            else -> MapScreen(
                state = state,
                onSelect = vm::select,
                onRadiusChange = vm::setRadius,
                onDirections = onDirections,
                modifier = modifier,
            )
        }
    }
}
