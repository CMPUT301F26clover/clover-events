// Opens the camera and checks scanned QR codes against registered campsites.
package com.example.camp_serve.ui.entrant.campsites

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.service.CampsiteQrCode
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Scans a campsite QR code and opens its details when the campsite exists.
 *
 * @param repository source used to look up the scanned campsite
 * @param onBack returns to the previous screen
 * @param onCampsiteFound opens the campsite with the given ID
 */
@Composable
fun ScanCampsiteScreen(
    repository: CampsiteRepository,
    onBack: () -> Unit,
    onCampsiteFound: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = context as? Activity
    fun hasCameraPermission() = ContextCompat.checkSelfPermission(
        context, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(hasCameraPermission()) }
    var permissionMessage by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = hasCameraPermission()
        permissionMessage = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission()) {
            if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true) {
                permissionMessage = true
            } else {
                launcher.launch(Manifest.permission.CAMERA)
            }
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = hasCameraPermission()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = onBack) { Text("Back") }
        Text("Scan a campsite QR code", modifier = Modifier.padding(vertical = 12.dp))

        if (!granted) {
            if (permissionMessage) {
                Text("Camera access is needed to scan a QR code.")
                Button(onClick = {
                    if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true) {
                        launcher.launch(Manifest.permission.CAMERA)
                    } else {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        })
                    }
                }) { Text(if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true) "Allow camera" else "Open settings") }
            }
        } else {
            if (error == null) CameraQrPreview(
                enabled = !checking,
                onCameraError = { error = "Could not open the camera. Please try again." },
                onCode = { value ->
                    if (!checking && error == null) {
                        checking = true
                        scope.launch {
                            try {
                                val id = findScannedCampsiteId(value, repository)
                                if (id == null) {
                                    error = "This QR code does not match a campsite."
                                } else {
                                    onCampsiteFound(id)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                error = "Could not check the campsite. Please try again."
                            } finally {
                                checking = false
                            }
                        }
                    }
                }
            )
            if (checking) CircularProgressIndicator()
            error?.let { message ->
                Text(message, modifier = Modifier.padding(top = 12.dp))
                Button(onClick = { error = null }) { Text("Try again") }
            }
        }
    }
}

internal suspend fun findScannedCampsiteId(value: String, repository: CampsiteRepository): String? {
    val id = CampsiteQrCode.campsiteIdFrom(value) ?: return null
    return if (repository.getCampsite(id) != null) id else null
}

@Composable
private fun CameraQrPreview(
    enabled: Boolean,
    onCameraError: () -> Unit,
    onCode: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnCode = androidx.compose.runtime.rememberUpdatedState(onCode)
    val currentEnabled = androidx.compose.runtime.rememberUpdatedState(enabled)
    val currentOnError = androidx.compose.runtime.rememberUpdatedState(onCameraError)
    val scanner = remember(lifecycleOwner) {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        )
    }
    val controller = remember(lifecycleOwner) { LifecycleCameraController(context) }
    DisposableEffect(controller, lifecycleOwner) {
        val executor = ContextCompat.getMainExecutor(context)
        controller.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        controller.setEnabledUseCases(androidx.camera.view.CameraController.IMAGE_ANALYSIS)
        controller.setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        controller.setImageAnalysisAnalyzer(
            executor,
            MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL, executor) { result ->
                if (currentEnabled.value) {
                    result.getValue(scanner)?.firstOrNull()?.rawValue?.let { currentOnCode.value(it) }
                }
            }
        )
        try {
            controller.bindToLifecycle(lifecycleOwner)
        } catch (_: Exception) {
            currentOnError.value()
        }
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            scanner.close()
        }
    }
    AndroidView(
        factory = { PreviewView(it).apply { this.controller = controller } },
        modifier = Modifier.fillMaxWidth().height(400.dp)
    )
}
