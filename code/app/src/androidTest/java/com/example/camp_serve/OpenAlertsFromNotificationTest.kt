package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.camp_serve.data.TempAlertRepo
import com.example.camp_serve.ui.entrant.EntrantApp
import org.junit.Rule
import org.junit.Test

/*
 * OpenAlertsFromNotificationTest.kt
 * Intent test for tapping a device notification: the app opens straight on
 * the entrant's Alerts screen.
 */
class OpenAlertsFromNotificationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun openedFromNotification_showsAlerts() {
        composeTestRule.setContent {
            EntrantApp(
                lotteryRepository = TestLotteryRepository(),
                alertRepository = TempAlertRepo(),
                openAlerts = true
            )
        }

        composeTestRule.onNodeWithText("Alerts").assertIsDisplayed()
        composeTestRule.onNodeWithText("Lakeview Campsite").assertIsDisplayed()
    }
}
