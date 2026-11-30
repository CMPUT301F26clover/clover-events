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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

/** Lets an owner tap a map to select coordinates for a campsite. */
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
        Configuration.getInstance().userAgentValue = context.packageName
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(if (initial == null) 5.0 else 12.0)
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
                AndroidView(factory = { map }, modifier = Modifier.fillMaxWidth().height(360.dp))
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
