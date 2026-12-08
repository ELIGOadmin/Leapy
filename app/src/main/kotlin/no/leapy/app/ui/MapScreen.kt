package no.leapy.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.location.Geocoder
import android.location.Location
import android.net.Uri
import android.view.Gravity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import no.leapy.app.CarViewModel
import no.leapy.app.R
import no.leapy.app.UiState
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point
import java.util.Locale

/**
 * Free OpenStreetMap map in dark style from OpenFreeMap: no API key, no account, no usage limit.
 * https://openfreemap.org
 */
private const val MAP_STYLE = "https://tiles.openfreemap.org/styles/dark"
private const val CAR_IMAGE = "leapy-car"
private const val CAR_SOURCE = "leapy-car-src"

/** How often the car's position is fetched while the map is open. */
private const val LIVE_INTERVAL_MS = 15_000L

/** Holds the live map so the buttons can move the camera. */
private class MapHolder {
    var map: MapLibreMap? = null
    var style: Style? = null
    var fittedBoth = false

    fun focus(p: LatLng, zoom: Double = 16.0) {
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(p, zoom), 600)
    }

    fun fit(a: LatLng, b: LatLng, paddingPx: Int) {
        val bounds = LatLngBounds.Builder().include(a).include(b).build()
        map?.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, paddingPx), 600)
    }

    fun setCar(p: LatLng?) {
        val src = style?.getSourceAs<GeoJsonSource>(CAR_SOURCE) ?: return
        if (p != null) src.setGeoJson(Point.fromLngLat(p.longitude, p.latitude))
    }
}

private fun Context.hasLocationPermission() =
    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
fun LocationScreen(state: UiState, vm: CarViewModel, onBack: () -> Unit) {
    val s = state.status
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val lat = s?.latitude
    val lon = s?.longitude
    val car = if (lat != null && lon != null) LatLng(lat, lon) else null

    val address by produceState<String?>(null, lat, lon) {
        value = if (lat == null || lon == null) null else withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale("nb", "NO")).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { a ->
                    listOfNotNull(a.thoroughfare?.let { t -> listOfNotNull(t, a.subThoroughfare).joinToString(" ") }, a.locality).joinToString(", ")
                }
            }.getOrNull()
        }
    }

    // Live: fetch the car's position often while the map is open.
    LaunchedEffect(Unit) {
        while (true) { vm.refresh(silent = true); delay(LIVE_INTERVAL_MS) }
    }

    // The phone's own position needs the location permission; ask once when the map opens.
    var hasPermission by remember { mutableStateOf(context.hasLocationPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        hasPermission = r.values.any { it }
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    val carNow by rememberUpdatedState(car)
    val holder = remember { MapHolder() }
    var styleReady by remember { mutableStateOf(false) }
    var me by remember { mutableStateOf<Location?>(null) }
    val fitPadding = (72 * density).toInt()

    // Move the car marker when a new position comes in; centre on the car the first time.
    var centred by remember { mutableStateOf(false) }
    LaunchedEffect(styleReady, lat, lon) {
        if (!styleReady || car == null) return@LaunchedEffect
        holder.setCar(car)
        if (!centred) { holder.map?.moveCamera(CameraUpdateFactory.newLatLngZoom(car, 15.5)); centred = true }
    }

    // Track the phone's position for the distance and the "me" button.
    LaunchedEffect(styleReady, hasPermission) {
        if (!styleReady || !hasPermission) return@LaunchedEffect
        holder.enableMyLocation(context)
        while (true) {
            val loc = holder.myLocation()
            if (loc != null) {
                me = loc
                // Show both on the map the first time, if they are reasonably close.
                val c = carNow
                if (!holder.fittedBoth && c != null) {
                    holder.fittedBoth = true
                    if (distanceMeters(c, loc) < 30_000) holder.fit(c, LatLng(loc.latitude, loc.longitude), fitPadding)
                }
            }
            delay(2000)
        }
    }

    Box(Modifier.fillMaxSize().background(C.Bg)) {
        CarMap(holder, onStyleReady = { styleReady = true })

        // Back button over the map.
        Box(
            Modifier.statusBarsPadding().padding(12.dp).size(44.dp).clip(CircleShape).background(C.Card.copy(alpha = 0.92f)).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Tilbake", tint = C.On) }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            // Map buttons: centre on the car, centre on me.
            Column(Modifier.align(Alignment.End).padding(end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MapButton(Icons.Outlined.DirectionsCar, "Vis bilen", enabled = car != null) { car?.let { holder.focus(it) } }
                MapButton(Icons.Outlined.MyLocation, "Vis meg", enabled = me != null) {
                    me?.let { holder.focus(LatLng(it.latitude, it.longitude)) }
                }
            }
            InfoCard(state, car, address, me) { mode ->
                car ?: return@InfoCard
                val uri = when (mode) {
                    "walk" -> "google.navigation:q=${car.latitude},${car.longitude}&mode=w"
                    else -> "geo:${car.latitude},${car.longitude}?q=${car.latitude},${car.longitude}(Bilen)"
                }
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
            }
        }
    }
}

@Composable
private fun InfoCard(state: UiState, car: LatLng?, address: String?, me: Location?, open: (String) -> Unit) {
    val s = state.status
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(C.Bg)
            .navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        if (car == null) {
            Text("Posisjonen er ikke tilgjengelig.", color = C.Sub, fontSize = 15.sp)
            return@Column
        }
        Text(
            address ?: "%.5f, %.5f".format(Locale.US, car.latitude, car.longitude),
            fontSize = 20.sp, fontWeight = FontWeight.Medium, color = C.On, maxLines = 2,
        )
        val parts = listOfNotNull(
            me?.let { formatDistance(distanceMeters(car, it)) + " fra deg" },
            "oppdatert " + ago(s?.collectedAtMillis ?: state.lastFetchMillis),
        )
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(C.Accent))
            Spacer(Modifier.width(8.dp))
            Text(parts.joinToString(" · "), color = C.Sub, fontSize = 14.sp)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { BigButton("Gå til bilen") { open("walk") } }
            Box(Modifier.weight(1f)) { BigButton("Google Maps", primary = false) { open("maps") } }
        }
    }
}

@Composable
private fun MapButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(C.Card.copy(alpha = 0.94f)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = description, tint = if (enabled) C.On else C.Faint, modifier = Modifier.size(22.dp)) }
}

/** The MapLibre map, tied to the screen's lifecycle. */
@Composable
private fun CarMap(holder: MapHolder, onStyleReady: () -> Unit) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        MapLibre.getInstance(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true) // slides nicely with the page animation
            .logoEnabled(false)
            .compassEnabled(false)
            .attributionGravity(Gravity.TOP or Gravity.END)
            .attributionMargins(intArrayOf(0, (36 * density).toInt(), (12 * density).toInt(), 0))
            .attributionTintColor(0xFF8B93A1.toInt())
        MapView(context, options).apply { onCreate(null) }
    }

    DisposableEffect(lifecycle, mapView) {
        var started = false
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!started) { mapView.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> if (!resumed) { mapView.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> if (resumed) { mapView.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> if (started) { mapView.onStop(); started = false }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            holder.map = null; holder.style = null
            mapView.onDestroy()
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            holder.map = map
            map.uiSettings.isRotateGesturesEnabled = false
            map.uiSettings.isTiltGesturesEnabled = false
            // Keep the centre above the info card at the bottom.
            map.setPadding(0, 0, 0, (200 * density).toInt())
            map.setStyle(Style.Builder().fromUri(MAP_STYLE).withImage(CAR_IMAGE, carMarker(context))) { style ->
                holder.style = style
                style.addSource(GeoJsonSource(CAR_SOURCE))
                style.addLayer(
                    SymbolLayer("leapy-car-layer", CAR_SOURCE).withProperties(
                        PropertyFactory.iconImage(CAR_IMAGE),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true),
                    ),
                )
                onStyleReady()
            }
        }
    }

    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
}

@SuppressLint("MissingPermission")
private fun MapHolder.enableMyLocation(context: Context) {
    val map = map ?: return
    val style = style ?: return
    if (!context.hasLocationPermission()) return
    runCatching {
        val lc = map.locationComponent
        if (!lc.isLocationComponentActivated) {
            lc.activateLocationComponent(LocationComponentActivationOptions.Builder(context, style).useDefaultLocationEngine(true).build())
        }
        lc.isLocationComponentEnabled = true
        lc.cameraMode = CameraMode.NONE
        lc.renderMode = RenderMode.NORMAL
    }
}

private fun MapHolder.myLocation(): Location? = runCatching {
    map?.locationComponent?.takeIf { it.isLocationComponentActivated }?.lastKnownLocation
}.getOrNull()

private fun distanceMeters(car: LatLng, me: Location): Float {
    val out = FloatArray(1)
    Location.distanceBetween(car.latitude, car.longitude, me.latitude, me.longitude, out)
    return out[0]
}

private fun formatDistance(m: Float): String = when {
    m < 1000 -> "${(m / 10).toInt() * 10} m"
    m < 10_000 -> "%.1f km".format(Locale("nb", "NO"), m / 1000)
    else -> "${(m / 1000).toInt()} km"
}

/** Round green marker with a car in it, the same green as the rest of the app. */
private fun carMarker(context: Context): Bitmap {
    val d = context.resources.displayMetrics.density
    val size = (46 * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0x55000000
    c.drawCircle(r, r + d, r - d, paint)
    paint.color = 0xFFFFFFFF.toInt()
    c.drawCircle(r, r, r - 2 * d, paint)
    paint.color = 0xFF3DDC97.toInt()
    c.drawCircle(r, r, r - 5 * d, paint)
    context.getDrawable(R.drawable.ic_map_car)?.let { icon ->
        val inset = (13 * d).toInt()
        icon.setBounds(inset, inset, size - inset, size - inset)
        icon.draw(c)
    }
    return bmp
}
