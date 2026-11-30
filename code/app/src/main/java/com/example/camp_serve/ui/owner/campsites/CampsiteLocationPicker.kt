// Lets an owner choose campsite coordinates on a map.
package com.example.camp_serve.ui.owner.campsites

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

/**
 * Lets an owner select campsite coordinates by tapping the map.
 * A valid initial coordinate is shown with a pin; otherwise the map opens near Edmonton
 * with no location selected.
 *
 * @param latitude initial latitude, or null if no location is selected
 * @param longitude initial longitude, or null if no location is selected
 * @param onDismiss called when the picker is dismissed without selecting a location
 * @param onSelect called with the selected latitude and longitude when confirmed
 */
@Composable
fun CampsiteLocationPicker(
    latitude: Double?,
    longitude: Double?,
    onDismiss: () -> Unit,
    onSelect: (Double, Double) -> Unit
) {
    val context = LocalContext.current
    val initial = if (latitude != null && longitude != null &&
        latitude in -85.0..85.0 && longitude in -180.0..180.0) {
        GeoPoint(latitude, longitude)
    } else null
    var selected by remember { mutableStateOf(initial) }
    val map = remember {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
        Configuration.getInstance().userAgentValue = "CampServe/$version (${context.packageName})"
        // Keep MAPNIK's download restrictions while using the app's explicit identity.
        val osmTiles = XYTileSource(
            "CampServeOSM", 0, 19, 256, ".png",
            arrayOf("https://tile.openstreetmap.org/"),
            "© OpenStreetMap contributors",
            TileSourcePolicy(
                2,
                TileSourcePolicy.FLAG_NO_BULK or
                    TileSourcePolicy.FLAG_NO_PREVENTIVE or
                    TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL
            )
        )
        MapView(context).apply {
            setTileSource(osmTiles)
            setMultiTouchControls(true)
            controller.setZoom(12.0)
            controller.setCenter(initial ?: GeoPoint(53.5461, -113.4938))
        }
    }

    DisposableEffect(map) {
        val marker = Marker(map).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }
        initial?.let { marker.position = it; map.overlays.add(marker) }
        val events = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint?): Boolean {
                if (point == null) return false
                selected = point
                marker.position = point
                if (!map.overlays.contains(marker)) map.overlays.add(marker)
                map.invalidate()
                return true
            }

            override fun longPressHelper(point: GeoPoint?): Boolean = false
        })
        map.overlays.add(0, events)
        map.onResume()
        onDispose {
            map.onPause()
            map.onDetach()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose campsite location") },
        text = {
            Column {
                Text("Pan and zoom, then tap the map to place a pin.")
                AndroidView(
                    factory = { map },
                    modifier = Modifier.fillMaxWidth().height(360.dp).clipToBounds()
                )
                Text("© OpenStreetMap contributors")
                selected?.let { Text("Selected: %.5f, %.5f".format(it.latitude, it.longitude)) }
            }
        },
        confirmButton = {
            TextButton(enabled = selected != null, onClick = {
                selected?.let { onSelect(it.latitude, it.longitude) }
            }) { Text("Use location") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
