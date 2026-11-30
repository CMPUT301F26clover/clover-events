// Uploads, replaces and removes an entrant's profile picture (US 01.08.02).
// Outstanding issues: if the profile save fails after an upload, the uploaded file stays in storage.
package com.example.camp_serve.service

import android.net.Uri
import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.model.Entrant
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** Uploads profile pictures from selected content URIs. */
fun interface ProfileImageUpload {
    /**
     * Uploads a picture and returns its download URL.
     *
     * @param entrantId id of the entrant the picture belongs to
     * @param uri content URI of the selected picture
     * @return persistent download URL that can be saved on the entrant
     * @throws Exception if the upload or URL retrieval fails
     */
    suspend fun upload(entrantId: String, uri: String): String
}

/**
 * Stores each entrant's picture at one path, "profile-images/<entrantId>", so a new
 * picture replaces the old one instead of leaving unused files behind.
 */
class FirebaseProfileImageUpload : ProfileImageUpload {
    override suspend fun upload(entrantId: String, uri: String): String {
        val ref = FirebaseStorage.getInstance().reference.child("profile-images/$entrantId")
        ref.putFile(Uri.parse(uri)).await()
        return ref.downloadUrl.await().toString()
    }
}

/**
 * Adds, replaces or removes the entrant's profile picture and saves the profile.
 *
 * - A new picture is uploaded first, so an upload failure leaves the profile unchanged.
 *   The old file is not deleted because the new one is stored at the same path.
 * - Removing saves an empty image URL first, then deletes the stored file. If that
 *   delete fails the picture is still gone from the profile.
 * - With no new picture and no removal, nothing is changed.
 *
 * @param entrant the entrant's current profile
 * @param imageUri content URI of the new picture, or null to keep or remove the current one
 * @param removeImage true to remove the current picture (ignored when [imageUri] is given)
 * @param repository where the profile is saved
 * @param upload uploader used for a new picture
 * @param storage used to delete the stored file when the picture is removed
 * @return the saved profile with its new [Entrant.imageUrl]
 * @throws Exception if the upload or the profile save fails
 */
suspend fun updateProfileImage(
    entrant: Entrant,
    imageUri: String?,
    removeImage: Boolean,
    repository: EntrantRepository,
    upload: ProfileImageUpload,
    storage: CampsiteImageStorage
): Entrant {
    if (imageUri != null) {
        val saved = entrant.copy(imageUrl = upload.upload(entrant.id, imageUri))
        repository.updateEntrant(saved)
        return saved
    }
    if (removeImage) {
        val oldUrl = entrant.imageUrl
        val saved = entrant.copy(imageUrl = "")
        repository.updateEntrant(saved)
        if (oldUrl.isNotBlank()) {
            try {
                storage.delete(oldUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // the picture is already removed from the profile; the file is just left behind
            }
        }
        return saved
    }
    return entrant
}