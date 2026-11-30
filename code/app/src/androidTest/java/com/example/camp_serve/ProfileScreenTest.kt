package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.camp_serve.data.TempEntrantRepo
import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.model.Entrant
import kotlinx.coroutines.CompletableDeferred
import com.example.camp_serve.ui.entrant.profile.ProfileScreen
import org.junit.Rule
import org.junit.Test

/**
 * Intent tests for the entrant profile screen
 * (US 01.07.03 edit profile, US 01.08.01 delete profile).
 */
class ProfileScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun openProfile() {
        composeTestRule.setContent {
            ProfileScreen(repository = TempEntrantRepo())
        }
    }



    @Test
    fun saveChanges_showsConfirmationPrompt() {
        openProfile()
        composeTestRule.onNodeWithText("Edit").performClick()
        composeTestRule.onNodeWithText("Save changes").performClick()
        composeTestRule.onNodeWithText("Save changes?").assertIsDisplayed()
    }




    @Test
    fun saveChanges_showsPendingUntilRepositoryCompletes() {
        val delegate = TempEntrantRepo()
        val completion = CompletableDeferred<Unit>()
        val repository = object : EntrantRepository by delegate {
            override suspend fun updateEntrant(entrant: Entrant) {
                completion.await()
                delegate.updateEntrant(entrant)
            }
        }
        composeTestRule.setContent { ProfileScreen(repository = repository) }
        composeTestRule.onNodeWithText("Edit").performClick()
        composeTestRule.onNodeWithText("Save changes").performClick()
        composeTestRule.onNodeWithText("Confirm").performClick()
        composeTestRule.onNodeWithText("Saving…").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Saving your profile…").assertIsDisplayed()
        completion.complete(Unit)
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("Profile saved successfully"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Profile saved successfully").assertIsDisplayed()
    }

    @Test
    fun deleteProfile_showsPermanentWarning() {
        openProfile()
        composeTestRule.onNodeWithText("Delete Profile").performClick()
        composeTestRule.onNodeWithText("Delete profile?").assertIsDisplayed()
    }

    @Test
    fun cancelDelete_keepsProfile() {
        openProfile()
        composeTestRule.onNodeWithText("Delete Profile").performClick()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.onNodeWithText("Edit").assertIsDisplayed()
    }




}