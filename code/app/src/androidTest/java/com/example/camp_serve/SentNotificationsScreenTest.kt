package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.example.camp_serve.model.Notification
import com.example.camp_serve.model.NotificationType
import com.example.camp_serve.ui.owner.notifications.NO_SENT_NOTIFICATIONS
import com.example.camp_serve.ui.owner.notifications.SentNotificationsScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/*
 * SentNotificationsScreenTest.kt
 * Intent tests for the owner's list of sent notifications.
 */
class SentNotificationsScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val hour = 3_600_000L
    private val now = System.currentTimeMillis()

    private fun notice(id: String, type: NotificationType, message: String, ageHours: Long) = Notification(
        id = id, batchId = "batch-$id", recipientId = "entrant", senderId = "owner",
        lotteryId = "lottery", campsiteName = "Banff Ridge Camp", type = type,
        message = message, sentAt = now - ageHours * hour
    )

    // shows each message, the lottery it went to and when, newest first
    @Test
    fun showsSentNotificationsNewestFirst() {
        val repository = TestNotificationRepository(
            listOf(
                notice("1", NotificationType.SYSTEM_WIN, "You won the lottery for Banff Ridge Camp!", 26),
                notice("2", NotificationType.OWNER, "Registration closes tomorrow", 2)
            )
        )
        composeTestRule.setContent { SentNotificationsScreen(repository, "owner") }

        composeTestRule.onNodeWithText("Registration closes tomorrow").assertIsDisplayed()
        composeTestRule.onNodeWithText("You won the lottery for Banff Ridge Camp!").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Banff Ridge Camp lottery · 1 recipient")[0].assertIsDisplayed()
        composeTestRule.onNodeWithText("2h ago").assertIsDisplayed()
        composeTestRule.onNodeWithText("1d ago").assertIsDisplayed()
        // the newer message is above the older one
        val newer = composeTestRule.onNodeWithText("Registration closes tomorrow").fetchSemanticsNode()
        val older = composeTestRule.onNodeWithText("You won the lottery for Banff Ridge Camp!").fetchSemanticsNode()
        assertTrue(newer.boundsInRoot.top < older.boundsInRoot.top)
    }

    // an owner who has sent nothing is told so
    @Test
    fun noNotifications_showsMessage() {
        composeTestRule.setContent { SentNotificationsScreen(TestNotificationRepository(), "owner") }

        composeTestRule.onNodeWithText(NO_SENT_NOTIFICATIONS).assertIsDisplayed()
    }
}
