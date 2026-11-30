// Checks navigation between the owner's profile and campsites screens.
package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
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
        rule.onNodeWithContentDescription("Profile").tapTab()
        rule.onNodeWithText("Sam Sample").assertIsDisplayed()
        rule.onNodeWithContentDescription("Campsites").tapTab()
        rule.onNodeWithText("Sam Sample").assertDoesNotExist()
    }
}
