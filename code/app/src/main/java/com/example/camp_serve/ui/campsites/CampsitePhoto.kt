// Displays selected and saved campsite photos.
package com.example.camp_serve.ui.campsites

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.camp_serve.service.FirebaseCampsiteImageStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Displays a selected local photo or a campsite photo saved in Firebase Storage. */
@Composable
fun CampsitePhoto(source: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val storage = remember { FirebaseCampsiteImageStorage() }
    val photo by produceState<ImageBitmap?>(initialValue = null, key1 = source) {
        value = null
        try {
            val bytes = if (source.startsWith("content://")) {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(Uri.parse(source))?.use { stream ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= 10 * 1024 * 1024)
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                }
            } else {
                storage.download(source)
            }
            value = bytes?.let { data ->
                withContext(Dispatchers.Default) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
                    BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply {
                        inSampleSize = sample
                    })?.asImageBitmap()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            value = null
        }
    }
    val bitmap = photo
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = "Campsite image", contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) { Text("Image unavailable or loading") }
    }
}
