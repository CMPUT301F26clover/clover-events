package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.camp_serve.data.TempAlertRepo
import com.example.camp_serve.data.TempOwnerRepo
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.ui.entrant.EntrantApp
import org.junit.Rule
import org.junit.Test

/** Navigation tests for [EntrantApp]. */
class EntrantAppTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun entrantApp_startsOnCampsitesScreen() {
        composeTestRule.setContent { EntrantApp(lotteryRepository = TestLotteryRepository()) }

        composeTestRule.onNodeWithText("Grande Cache Cookhouse Site").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Profile").assertIsDisplayed()
    }

    @Test
    fun bottomNavigation_switchesBetweenCampsitesAndProfile() {
        composeTestRule.setContent { EntrantApp(lotteryRepository = TestLotteryRepository()) }

        composeTestRule.onNodeWithContentDescription("Profile").tapTab()
        composeTestRule.onNodeWithText("Cole Smith Sample").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Campsites").tapTab()
        composeTestRule.onNodeWithText("Search Campsites").assertIsDisplayed()
    }

    // The bottom bar opens reservations and notifications and returns to campsite search.
    @Test
    fun bottomNavigation_opensReservationsAndNotifications() {
        composeTestRule.setContent {
            EntrantApp(
                lotteryRepository = TestLotteryRepository(),
                reservationRepository = TempReservationRecordRepo(),
                alertRepository = TempAlertRepo()
            )
        }

        composeTestRule.onNodeWithContentDescription("Reservations").tapTab()
        composeTestRule.onNodeWithText("My Reservations").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Notifications").tapTab()
        composeTestRule.onNodeWithText("Alerts").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Campsites").tapTab()
        composeTestRule.onNodeWithText("Search Campsites").assertIsDisplayed()
    }

    @Test
    fun campsiteClick_navigatesToDetailScreen() {
        composeTestRule.setContent { EntrantApp(lotteryRepository = TestLotteryRepository()) }

        composeTestRule.onNodeWithText("Grande Cache Cookhouse Site").performClick()
        composeTestRule.onNodeWithText("Description & Amenities").assertIsDisplayed()
        composeTestRule.onNodeWithText("No active lottery").assertIsDisplayed()
    }

    @Test
    fun backButtonClick_navigatesFromDetailBackToCampsitesScreen() {
        composeTestRule.setContent { EntrantApp(lotteryRepository = TestLotteryRepository()) }

        composeTestRule.onNodeWithText("Grande Cache Cookhouse Site").performClick()
        composeTestRule.onNodeWithText("< Back").performClick()
        composeTestRule.onNodeWithText("Search Campsites").assertIsDisplayed()
    }

    // the campsite details show the owner's name, not their id
    @Test
    fun campsiteDetail_showsTheOwnersName() {
        composeTestRule.setContent {
            EntrantApp(lotteryRepository = TestLotteryRepository(), ownerRepository = TempOwnerRepo())
        }

        composeTestRule.onNodeWithText("Grande Cache Cookhouse Site").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("Sam Sample").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("fake-owner-01").assertDoesNotExist()
    }
}
