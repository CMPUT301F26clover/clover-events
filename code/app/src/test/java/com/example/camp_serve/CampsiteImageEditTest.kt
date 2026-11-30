// Tests keeping, replacing, and removing campsite images.
package com.example.camp_serve

import com.example.camp_serve.data.TempCampsiteRepo
import com.example.camp_serve.service.CampsiteImageUpload
import com.example.camp_serve.service.updateCampsiteImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class CampsiteImageEditTest {
    @Test
    fun keepAndRemoveExistingImage() = runBlocking {
        val repo = TempCampsiteRepo()
        val campsite = repo.getCampsite("camp-01")!!.copy(imageUrl = "old-url")
        val uploader = CampsiteImageUpload { error("Unexpected upload") }
        updateCampsiteImage(campsite, null, false, repo, uploader)
        assertEquals("old-url", repo.getCampsite(campsite.id)!!.imageUrl)
        updateCampsiteImage(campsite, null, true, repo, uploader)
        assertEquals("", repo.getCampsite(campsite.id)!!.imageUrl)
    }

    @Test
    fun replacementUploadsBeforeSaving() = runBlocking {
        val repo = TempCampsiteRepo()
        val campsite = repo.getCampsite("camp-01")!!.copy(imageUrl = "old-url")
        var input = ""
        updateCampsiteImage(campsite, "content://photo", false, repo, CampsiteImageUpload {
            input = it
            "new-url"
        })
        assertEquals("content://photo", input)
        assertEquals("new-url", repo.getCampsite(campsite.id)!!.imageUrl)
    }

    @Test
    fun failedUploadDoesNotChangeCampsite() = runBlocking {
        val repo = TempCampsiteRepo()
        val original = repo.getCampsite("camp-01")!!.copy(imageUrl = "old-url")
        repo.updateCampsite(original)
        try {
            updateCampsiteImage(original.copy(name = "Changed"), "content://photo", false, repo,
                CampsiteImageUpload { error("Upload failed") })
            fail("Expected upload failure")
        } catch (_: IllegalStateException) {
            assertEquals(original, repo.getCampsite(original.id))
        }
    }
}
