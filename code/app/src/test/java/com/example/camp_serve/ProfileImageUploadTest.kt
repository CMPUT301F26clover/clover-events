// Tests adding, replacing and removing an entrant's profile picture, and the policy content
// (US 01.08.02, US 01.11.01).
package com.example.camp_serve

import com.example.camp_serve.data.TempEntrantRepo
import com.example.camp_serve.service.CampsiteImageStorage
import com.example.camp_serve.service.ProfileImageUpload
import com.example.camp_serve.service.updateProfileImage
import com.example.camp_serve.ui.entrant.profile.appPolicySections
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Remembers which files were deleted. */
private class ProfileFakeImageStorage(private val failDelete: Boolean = false) : CampsiteImageStorage {
    val deleted = mutableListOf<String>()

    override suspend fun download(url: String): ByteArray = ByteArray(0)

    override suspend fun delete(url: String) {
        if (failDelete) error("Delete failed")
        deleted.add(url)
    }
}

class ProfileImageUpdateTest {

    private val noUpload = ProfileImageUpload { _, _ -> error("Unexpected upload") }

    @Test
    fun noNewPictureAndNoRemoval_changesNothing() = runBlocking {
        val repo = TempEntrantRepo()
        val entrant = repo.getEntrant().copy(imageUrl = "old-url")
        val storage = ProfileFakeImageStorage()
        val result = updateProfileImage(entrant, null, false, repo, noUpload, storage)
        assertEquals("old-url", result.imageUrl)
        assertTrue(storage.deleted.isEmpty())
    }

    @Test
    fun newPicture_isUploadedForThisEntrantAndSaved() = runBlocking {
        val repo = TempEntrantRepo()
        val entrant = repo.getEntrant()
        var uploadedFor = ""
        var uploadedUri = ""
        val upload = ProfileImageUpload { id, uri ->
            uploadedFor = id
            uploadedUri = uri
            "new-url"
        }
        val result = updateProfileImage(entrant, "content://photo", false, repo, upload, ProfileFakeImageStorage())
        assertEquals("fake-id-01", uploadedFor)
        assertEquals("content://photo", uploadedUri)
        assertEquals("new-url", result.imageUrl)
        assertEquals("new-url", repo.getEntrant().imageUrl)
    }

    @Test
    fun replacingPicture_doesNotDeleteTheFileItJustWrote() = runBlocking {
        val repo = TempEntrantRepo()
        val entrant = repo.getEntrant().copy(imageUrl = "old-url")
        val storage = ProfileFakeImageStorage()
        updateProfileImage(entrant, "content://photo", false, repo, { _, _ -> "new-url" }, storage)
        assertTrue(storage.deleted.isEmpty())
    }

    @Test
    fun removingPicture_clearsUrlAndDeletesFile() = runBlocking {
        val repo = TempEntrantRepo()
        val entrant = repo.getEntrant().copy(imageUrl = "old-url")
        repo.updateEntrant(entrant)
        val storage = ProfileFakeImageStorage()
        val result = updateProfileImage(entrant, null, true, repo, noUpload, storage)
        assertEquals("", result.imageUrl)
        assertEquals("", repo.getEntrant().imageUrl)
        assertEquals(listOf("old-url"), storage.deleted)
    }

    @Test
    fun removingWhenThereIsNoPicture_deletesNothing() = runBlocking {
        val repo = TempEntrantRepo()
        val storage = ProfileFakeImageStorage()
        val result = updateProfileImage(repo.getEntrant(), null, true, repo, noUpload, storage)
        assertEquals("", result.imageUrl)
        assertTrue(storage.deleted.isEmpty())
    }

    @Test
    fun failedUpload_leavesProfileUnchanged() = runBlocking {
        val repo = TempEntrantRepo()
        val entrant = repo.getEntrant().copy(imageUrl = "old-url")
        repo.updateEntrant(entrant)
        try {
            updateProfileImage(entrant, "content://photo", false, repo,
                { _, _ -> error("Upload failed") }, ProfileFakeImageStorage())
            fail("Expected the upload failure")
        } catch (_: IllegalStateException) {
            assertEquals("old-url", repo.getEntrant().imageUrl)
        }
    }

    @Test
    fun failedFileDelete_stillRemovesPictureFromProfile() = runBlocking {
        val repo = TempEntrantRepo()
        val entrant = repo.getEntrant().copy(imageUrl = "old-url")
        repo.updateEntrant(entrant)
        val result = updateProfileImage(entrant, null, true, repo, noUpload, ProfileFakeImageStorage(failDelete = true))
        assertEquals("", result.imageUrl)
        assertEquals("", repo.getEntrant().imageUrl)
    }

    @Test
    fun policy_hasSectionsWithTitlesAndText() {
        assertTrue(appPolicySections.isNotEmpty())
        for (section in appPolicySections) {
            assertTrue(section.title.isNotBlank())
            assertTrue(section.body.isNotBlank())
        }
    }
}