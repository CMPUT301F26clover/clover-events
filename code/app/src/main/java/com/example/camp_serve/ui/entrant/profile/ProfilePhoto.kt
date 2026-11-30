// Shows an entrant's profile picture, or the default picture when there is none (US 01.08.02).
// Outstanding issues: none.
package com.example.camp_serve.ui.entrant.profile

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.camp_serve.R
import com.example.camp_serve.service.CampsiteImageStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Profile picture. The default picture is shown when [imageUrl] is empty, while the
 * picture is loading, and if it cannot be loaded.
 *
 * @param imageUrl download URL saved on the entrant, empty if none
 * @param storage used to download the picture
 * @param modifier size and shape, for example a circle
 */
@Composable
fun ProfilePhoto(
    imageUrl: String,
    storage: CampsiteImageStorage,
    modifier: Modifier = Modifier
) {
    val photo by produceState<ImageBitmap?>(initialValue = null, key1 = imageUrl) {
        value = null
        if (imageUrl.isBlank()) return@produceState
        try {
            val data = storage.download(imageUrl)
            value = withContext(Dispatchers.Default) { decodeScaled(data) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            value = null
        }
    }
    val bitmap = photo
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Profile picture",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Image(
            painter = painterResource(R.drawable.blank_profile_picture),
            contentDescription = "Profile picture",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

/** Decodes the bytes, shrinking big pictures so they don't use too much memory. */
private fun decodeScaled(data: ByteArray): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(data, 0, data.size, options)?.asImageBitmap()
}