// Intent tests for the app policy link and the profile picture options on the entrant
// profile (US 01.11.01, US 01.08.02). The system picture picker is not driven here;
// the upload and removal logic is covered by ProfileImageUpdateTest.
package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.model.Entrant
import com.example.camp_serve.service.CampsiteImageStorage
import com.example.camp_serve.service.ProfileImageUpload
import com.example.camp_serve.ui.entrant.profile.ProfileScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** An entrant repository that keeps one entrant, so tests can check what was saved. */
private class OnePhotoEntrantRepo(var entrant: Entrant) : EntrantRepository {
    override suspend fun getEntrant(): Entrant = entrant
    override suspend fun updateEntrant(entrant: Entrant) { this.entrant = entrant }
    override suspend fun deleteEntrant(id: String) {}
    override suspend fun getAllEntrants(): List<Entrant> = listOf(entrant)
    override suspend fun getEntrantsByIds(ids: Collection<String>): List<Entrant> = listOf(entrant)
}

/** Storage that returns no image data and remembers what was deleted. */
private class RecordingProfileStorage : CampsiteImageStorage {
    val deleted = mutableListOf<String>()
    override suspend fun download(url: String): ByteArray = ByteArray(0)
    override suspend fun delete(url: String) { deleted.add(url) }
}

class ProfilePolicyAndPhotoTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val photoUrl = "https://example.com/profile.jpg"

    private fun openProfile(
        repo: OnePhotoEntrantRepo,
        storage: RecordingProfileStorage = RecordingProfileStorage()
    ) {
        composeTestRule.setContent {
            ProfileScreen(
                repository = repo,
                imageUpload = ProfileImageUpload { _, _ -> error("The picker is not used in these tests") },
                imageStorage = storage
            )
        }
    }

    private fun entrant(imageUrl: String) =
        Entrant(id = "fake-id-01", name = "Cole Smith", email = "cole@example.ca", imageUrl = imageUrl)

    // ---------- US 01.11.01: app policy and guidelines ----------

    @Test
    fun profile_hasPolicyOption() {
        openProfile(OnePhotoEntrantRepo(entrant("")))
        composeTestRule.onNodeWithText("App policy and guidelines >>").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun policyOption_showsPolicyAndBackReturnsToProfile() {
        openProfile(OnePhotoEntrantRepo(entrant("")))
        composeTestRule.onNodeWithText("App policy and guidelines >>").performScrollTo().performClick()
        composeTestRule.onNodeWithText("App Policy and Guidelines").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fair lotteries").assertIsDisplayed()

        composeTestRule.onNodeWithText("< Back").performClick()
        composeTestRule.onNodeWithText("Edit").assertIsDisplayed()
    }

    // ---------- US 01.08.02: profile picture ----------

    @Test
    fun noPicture_offersAddOnly() {
        openProfile(OnePhotoEntrantRepo(entrant("")))
        composeTestRule.onNodeWithText("Add photo").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("Remove photo").fetchSemanticsNodes().size)
    }

    @Test
    fun withPicture_offersChangeAndRemove() {
        openProfile(OnePhotoEntrantRepo(entrant(photoUrl)))
        composeTestRule.onNodeWithText("Change photo").assertIsDisplayed()
        composeTestRule.onNodeWithText("Remove photo").assertIsDisplayed()
    }

    @Test
    fun remove_asksForConfirmation() {
        openProfile(OnePhotoEntrantRepo(entrant(photoUrl)))
        composeTestRule.onNodeWithText("Remove photo").performClick()
        composeTestRule.onNodeWithText("Remove profile picture?").assertIsDisplayed()
    }

    @Test
    fun keepIt_keepsThePicture() {
        val repo = OnePhotoEntrantRepo(entrant(photoUrl))
        val storage = RecordingProfileStorage()
        openProfile(repo, storage)
        composeTestRule.onNodeWithText("Remove photo").performClick()
        composeTestRule.onNodeWithText("Keep it").performClick()
        composeTestRule.onNodeWithText("Remove photo").assertIsDisplayed()
        assertEquals(photoUrl, repo.entrant.imageUrl)
        assertEquals(0, storage.deleted.size)
    }

    @Test
    fun confirmRemove_goesBackToDefaultPicture() {
        val repo = OnePhotoEntrantRepo(entrant(photoUrl))
        val storage = RecordingProfileStorage()
        openProfile(repo, storage)
        composeTestRule.onNodeWithText("Remove photo").performClick()
        composeTestRule.onNodeWithText("Yes, remove").performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("Add photo").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Profile picture removed").assertIsDisplayed()
        assertEquals("", repo.entrant.imageUrl)
        assertEquals(listOf(photoUrl), storage.deleted)
    }
}