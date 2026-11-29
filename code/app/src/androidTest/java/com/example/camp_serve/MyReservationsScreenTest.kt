package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.ui.entrant.EntrantApp
import com.example.camp_serve.ui.entrant.reservations.MyReservationsScreen
import org.junit.Rule
import org.junit.Test

/*
 * MyReservationsScreenTest.kt
 * Intent tests for the entrant's My Reservations screen (US 01.06.01, US 01.06.02),
 * cancelling a reservation (US 01.07.01) and the button that opens the screen.
 * Uses TempReservationRecordRepo so the tests don't need Firestore.
 */
class MyReservationsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // US 01.06.01: active reservations are shown
    @Test
    fun myReservations_showsActiveReservation() {
        composeTestRule.setContent {
            MyReservationsScreen(
                repository = TempReservationRecordRepo(),
                entrantId = "fake-id-01",
                today = "2026-11-25"
            )
        }
        composeTestRule.onNodeWithText("Active").assertIsDisplayed()
        composeTestRule.onNodeWithText("Grande Cache Cookhouse Site").assertIsDisplayed()
        composeTestRule.onNodeWithText("2027-05-01 to 2027-05-02").assertIsDisplayed()
    }

    // US 01.06.02: past reservations are shown in their own section
    @Test
    fun myReservations_showsPastReservation() {
        composeTestRule.setContent {
            MyReservationsScreen(
                repository = TempReservationRecordRepo(),
                entrantId = "fake-id-01",
                today = "2026-11-25"
            )
        }
        composeTestRule.onNodeWithText("Past").assertIsDisplayed()
        composeTestRule.onNodeWithText("Maligne Ridge").assertIsDisplayed()
        composeTestRule.onNodeWithText("2026-08-10 to 2026-08-12").assertIsDisplayed()
    }

    // entrant with no reservations sees both empty messages
    @Test
    fun myReservations_noReservations_showsMessages() {
        composeTestRule.setContent {
            MyReservationsScreen(
                repository = TempReservationRecordRepo(),
                entrantId = "nobody",
                today = "2026-11-25"
            )
        }
        composeTestRule.onNodeWithText("No active reservations.").assertIsDisplayed()
        composeTestRule.onNodeWithText("No past reservations.").assertIsDisplayed()
    }

    // US 01.07.01: cancelling moves the reservation to the Cancelled section
    @Test
    fun cancel_yes_movesToCancelled() {
        composeTestRule.setContent {
            MyReservationsScreen(
                repository = TempReservationRecordRepo(),
                entrantId = "fake-id-01",
                today = "2026-11-25"
            )
        }
        composeTestRule.onNodeWithText("Grande Cache Cookhouse Site").performClick()
        composeTestRule.onNodeWithText("Cancel this reservation?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Yes, cancel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No active reservations.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Status: cancelled").assertIsDisplayed()
    }

    // US 01.07.01: choosing "Keep it" doesn't cancel anything
    @Test
    fun cancel_keepIt_staysActive() {
        composeTestRule.setContent {
            MyReservationsScreen(
                repository = TempReservationRecordRepo(),
                entrantId = "fake-id-01",
                today = "2026-11-25"
            )
        }
        composeTestRule.onNodeWithText("Grande Cache Cookhouse Site").performClick()
        composeTestRule.onNodeWithText("Keep it").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tap a reservation to cancel it.").assertIsDisplayed()
        composeTestRule.onNodeWithText("No cancelled reservations.").assertIsDisplayed()
    }

    // navigation: tapping Reservations in the bottom bar opens it
    @Test
    fun bottomBar_reservationsTab_opensScreen() {
        composeTestRule.setContent {
            EntrantApp(reservationRepository = TempReservationRecordRepo())
        }
        composeTestRule.onNodeWithContentDescription("Reservations").performClick()
        composeTestRule.onNodeWithText("Active").assertIsDisplayed()
        composeTestRule.onNodeWithText("Past").assertIsDisplayed()
    }
}