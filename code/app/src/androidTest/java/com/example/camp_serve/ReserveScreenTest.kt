package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.camp_serve.data.TempEntrantRepo
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.data.TempWinsRepo
import com.example.camp_serve.data.sampleOffer
import com.example.camp_serve.model.CampsiteOffer
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.model.StayDates
import com.example.camp_serve.ui.entrant.reserve.ReserveRoute
import com.example.camp_serve.ui.entrant.reserve.ReserveScreen
import com.example.camp_serve.ui.entrant.wins.MyWinsScreen
import com.example.camp_serve.ui.theme.CampserveTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/*
 * ReserveScreenTest.kt
 * Intent tests for a lottery winner: My Wins showing one card per win, and the Reserve
 * screen where they choose a campsite (from a multi-campsite lottery) and nights, accept
 * the rules, then reserve or decline.
 * Uses TempWinsRepo and TempReservationRecordRepo so the tests don't need Firestore.
 */
class ReserveScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val mountain = sampleOffer.copy(
        id = "2", campsiteId = "campsite-2", campsite = "Mountain View Site",
        availableDates = listOf(StayDates("2027-08-01", "2027-08-01"), StayDates("2027-08-02", "2027-08-02"))
    )
    private val offers = listOf(sampleOffer, mountain)

    private fun reserveButton() = composeTestRule.onNodeWithTag("reserve-button")

    private fun showScreen(onReserve: (CampsiteOffer, StayDates) -> Unit = { _, _ -> }, onDecline: () -> Unit = {}) {
        composeTestRule.setContent {
            CampserveTheme { ReserveScreen(offers, onReserve = onReserve, onDecline = onDecline) }
        }
    }

    // every campsite in the win can be chosen; its free nights then show
    @Test
    fun showsEveryCampsiteThenTheChosenCampsitesNights() {
        showScreen()
        composeTestRule.onNodeWithText("Choose a campsite").assertIsDisplayed()
        composeTestRule.onNodeWithText("Lakeview Campsite").assertIsDisplayed()
        composeTestRule.onNodeWithText("Mountain View Site").assertIsDisplayed()

        composeTestRule.onNodeWithTag("campsite-campsite-2").performClick()
        composeTestRule.onNodeWithTag("night-2027-08-01").assertIsDisplayed()
        composeTestRule.onNodeWithTag("night-2027-07-04").assertDoesNotExist()
    }

    // Reserve needs a campsite, nights and accepted rules
    @Test
    fun reserveStaysDisabledUntilEverythingIsChosen() {
        showScreen()
        reserveButton().performScrollTo().assertIsNotEnabled()

        composeTestRule.onNodeWithTag("campsite-campsite-1").performClick()
        composeTestRule.onNodeWithTag("night-2027-07-04").performClick()
        reserveButton().performScrollTo().assertIsNotEnabled()

        composeTestRule.onNode(isToggleable()).performScrollTo().performClick()
        reserveButton().assertIsEnabled()
    }

    // the first and last night tapped become the stay
    @Test
    fun reservePassesTheChosenCampsiteAndNights() {
        var reserved: Pair<CampsiteOffer, StayDates>? = null
        showScreen(onReserve = { offer, stay -> reserved = offer to stay })

        composeTestRule.onNodeWithTag("campsite-campsite-1").performClick()
        composeTestRule.onNodeWithTag("night-2027-07-04").performClick()
        composeTestRule.onNodeWithTag("night-2027-07-06").performClick()
        composeTestRule.onNodeWithText("Lakeview Campsite · 2027-07-04 to 2027-07-06 · 3 nights · \$195")
            .performScrollTo().assertIsDisplayed()
        composeTestRule.onNode(isToggleable()).performScrollTo().performClick()
        reserveButton().performScrollTo().performClick()

        assertEquals("campsite-1", reserved?.first?.campsiteId)
        assertEquals(StayDates("2027-07-04", "2027-07-06"), reserved?.second)
    }

    // declining needs nothing chosen
    @Test
    fun declineWorksWithoutChoosingAnything() {
        var declined = false
        showScreen(onDecline = { declined = true })
        composeTestRule.onNodeWithText("Decline").performScrollTo().performClick()
        assertTrue(declined)
    }

    // the whole flow: reserving saves the reservation so it shows under My Reservations
    @Test
    fun reservingSavesTheReservation() {
        val records = TempReservationRecordRepo()
        val wins = TempWinsRepo(offers = offers, records = records)
        var saved: Reservation? = null
        composeTestRule.setContent {
            CampserveTheme {
                ReserveRoute(
                    winsRepository = wins,
                    lotteryId = "lottery-1",
                    entrantId = "winner",
                    entrantRepository = TempEntrantRepo(),
                    onReserved = { saved = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("campsite-campsite-2").performClick()
        composeTestRule.onNodeWithTag("night-2027-08-01").performClick()
        composeTestRule.onNode(isToggleable()).performScrollTo().performClick()
        reserveButton().performScrollTo().performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) { saved != null }
        assertEquals("Mountain View Site", saved?.campsiteName)
        val mine = runBlocking { records.getReservationsForEntrant("winner") }
        assertEquals(listOf("2027-08-01"), mine.map { it.startDate })
    }

    // My Wins shows one card per win, listing every campsite in it
    @Test
    fun myWins_showsOneCardPerWin() {
        var opened: String? = null
        composeTestRule.setContent {
            CampserveTheme {
                MyWinsScreen(repository = TempWinsRepo(offers = offers), entrantId = "winner",
                    onReserveClick = { opened = it })
            }
        }

        composeTestRule.onNodeWithText("Lakeview Campsite, Mountain View Site").assertIsDisplayed()
        composeTestRule.onNodeWithText("Choose campsite and dates").performClick()
        assertEquals("lottery-1", opened)
    }
}
