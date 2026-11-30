// Checks navigation between the owner's profile and campsites screens.
package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.camp_serve.data.*
import com.example.camp_serve.ui.owner.OwnerApp
import org.junit.Rule
import org.junit.Test

class OwnerProfileNavigationTest {
    @get:Rule val rule = createComposeRule()

    @Test fun profileTabOpensAndCanReturnToCampsites() {
        rule.setContent {
            OwnerApp(ownerId = "fake-owner-01", repository = TempCampsiteRepo(),
                lotteryRepository = TestLotteryRepository(), entrantRepository = TempEntrantRepo(),
                reservationRepository = TempReservationRecordRepo(), ownerRepository = TempOwnerRepo(),
                monitorDraws = false)
        }
        rule.onNodeWithText("Profile").performClick()
        rule.onNodeWithText("Sam Sample").assertIsDisplayed()
        rule.onNodeWithText("Campsites").performClick()
        rule.onNodeWithText("Sam Sample").assertDoesNotExist()
    }
}
