package app.jar.note

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.jar.R
import app.jar.ui.components.GlassButton
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch

// With no location the map opens on India at country scale and the user pans; nothing is guessed.
private val NEUTRAL = LatLng(20.5937, 78.9629)
private const val NEUTRAL_ZOOM = 4f
private const val PLACE_ZOOM = 16f

/**
 * A map with a fixed pin at its centre: pan to put the pin on the spot. The reported point is the map's centre once it stops
 * moving. Location is asked for only when "Use my location" is tapped; if it is refused the map stays where it is.
 */
@Composable
fun PlacePicker(lat: Double?, lng: Double?, onMove: (Double, Double) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val camera = rememberCameraPositionState {
        position = if (lat != null && lng != null) CameraPosition.fromLatLngZoom(LatLng(lat, lng), PLACE_ZOOM) else CameraPosition.fromLatLngZoom(NEUTRAL, NEUTRAL_ZOOM)
    }
    val report by rememberUpdatedState(onMove)
    var notice by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(camera) {
        var moved = false
        snapshotFlow { camera.isMoving }.collect { moving ->
            if (moving) moved = true
            else if (moved) camera.position.target.let { report(it.latitude, it.longitude) }
        }
    }

    @SuppressLint("MissingPermission") // only called once a location permission is held
    fun centreOnMe() {
        LocationServices.getFusedLocationProviderClient(context)
            .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
            .addOnSuccessListener { l ->
                if (l == null) notice = R.string.place_no_fix
                else scope.launch { camera.animate(CameraUpdateFactory.newLatLngZoom(LatLng(l.latitude, l.longitude), PLACE_ZOOM)) }
            }
            .addOnFailureListener { notice = R.string.place_no_fix }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) centreOnMe() else notice = R.string.place_denied
    }
    val mapName = stringResource(R.string.place_map)
    Box(modifier) {
        GoogleMap(Modifier.fillMaxSize().semantics { contentDescription = mapName }, cameraPositionState = camera, uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false))
        Pin(Modifier.align(Alignment.Center).offset(y = (-22).dp))
        Box(Modifier.align(Alignment.BottomEnd).padding(end = JarDims.screenPad, bottom = JarDims.screenPad + JarDims.touch)) {
            GlassButton(stringResource(R.string.place_locate), {
                val fine = Manifest.permission.ACCESS_FINE_LOCATION
                val coarse = Manifest.permission.ACCESS_COARSE_LOCATION
                if (listOf(fine, coarse).any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) centreOnMe()
                else ask.launch(arrayOf(fine, coarse))
            }, Modifier.size(width = 190.dp, height = JarDims.touch))
        }
        notice?.let { Text(stringResource(it), Modifier.align(Alignment.BottomStart).padding(JarDims.screenPad), style = Jar.type.small) }
    }
}

/** The pin: its tip is the bottom of the canvas, so offsetting it up by half its height puts the tip on the map's centre. */
@Composable
private fun Pin(modifier: Modifier) {
    val c = Jar.colors
    Canvas(modifier.size(32.dp, 44.dp)) {
        val w = size.width; val h = size.height
        // A circle on top and a tip below: the arc runs from the left tangent point over the top to the right one.
        val body = Path().apply {
            moveTo(w / 2, h); lineTo(w * .12f, w * .78f)
            arcTo(androidx.compose.ui.geometry.Rect(0f, 0f, w, w), 143.6f, 252.8f, false)
            close()
        }
        drawPath(body, c.terracotta)
        drawPath(body, c.ink, style = Stroke(2.dp.toPx()))
        drawCircle(c.paper, w * .17f, androidx.compose.ui.geometry.Offset(w / 2, w / 2))
    }
}
