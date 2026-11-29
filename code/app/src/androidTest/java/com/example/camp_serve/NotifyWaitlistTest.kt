package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.Lottery
import com.example.camp_serve.service.NotificationService
import com.example.camp_serve.ui.owner.lotteries.NotifyWaitlistSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/*
 * NotifyWaitlistTest.kt
 * Intent tests for a campsite owner messaging their lottery's waitlist.
 */
class NotifyWaitlistTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val notifications = TestNotificationRepository()

    /** A lottery with three entrants on its waitlist. */
    private fun lottery() = Lottery(
        id = "lottery", ownerId = "owner",
        campsites = listOf(Campsite(id = "site", ownerId = "owner", name = "Banff Ridge Camp")),
        registrationStart = 100, registrationEnd = 200,
        bookingStart = 300, bookingEnd = 400, winnerCount = 1
    ).apply { listOf("a", "b", "c").forEach { join(it, 150) } }

    private fun show(optedOut: Set<String> = emptySet()) {
        val service = NotificationService(
            notifications, TestEntrantProfiles(optedOut), TestNotificationLogRepository()
        )
        composeTestRule.setContent { NotifyWaitlistSection(lottery(), "owner", service) }
    }

    // sending a notification reaches everyone on the waitlist and confirms it
    @Test
    fun sendingANotification_notifiesEveryoneAndConfirms() {
        show()

        composeTestRule.onNodeWithText("Notify Waitlist").performClick()
        composeTestRule.onNodeWithText("Write a notification").performTextInput("Registration closes tomorrow")
        composeTestRule.onNodeWithText("Send").performClick()

        composeTestRule.onNodeWithText("Notification sent to 3 entrants.").assertIsDisplayed()
        assertEquals(setOf("a", "b", "c"), notifications.all.map { it.recipientId }.toSet())
    }

    // an empty notification shows an error and is not sent
    @Test
    fun emptyNotification_showsErrorAndSendsNothing() {
        show()

        composeTestRule.onNodeWithText("Notify Waitlist").performClick()
        composeTestRule.onNodeWithText("Send").performClick()

        composeTestRule.onNodeWithText(NotificationService.EMPTY_NOTIFICATION).assertIsDisplayed()
        assertTrue(notifications.all.isEmpty())
    }

    // entrants who opted out don't receive it, and the owner is told
    @Test
    fun optedOutEntrants_areSkipped() {
        show(optedOut = setOf("b"))

        composeTestRule.onNodeWithText("Notify Waitlist").performClick()
        composeTestRule.onNodeWithText("Write a notification").performTextInput("Booking opens Jun 9")
        composeTestRule.onNodeWithText("Send").performClick()

        composeTestRule.onNodeWithText(
            "Notification sent to 2 entrants. 1 opted out of notifications and did not receive it."
        ).assertIsDisplayed()
    }
}
