package com.example.camp_serve

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.camp_serve.data.MessageLogRepository
import com.example.camp_serve.data.TempMessageRepo
import com.example.camp_serve.data.TempReservationRecordRepo
import com.example.camp_serve.model.MessageLog
import com.example.camp_serve.model.ROLE_ENTRANT
import com.example.camp_serve.model.ROLE_OWNER
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.ui.entrant.messages.ChatScreen
import com.example.camp_serve.ui.entrant.reservations.MyReservationsScreen
import com.example.camp_serve.ui.owner.reservations.OwnerReservationsScreen
import org.junit.Assert
import org.junit.Rule
import org.junit.Test

/*
 * ChatScreenTest.kt
 * Intent tests for messaging about a reservation: the chat screen for owners
 * (US 02.12.01) and entrants (US 01.14.01), the empty message error, the
 * admin log, and the Message buttons on the reservation screens.
 * Uses Temp repos so the tests don't need Firestore.
 */

/** A fake message log that keeps logs in a list, so tests can check what was logged. */
private class FakeMessageLogRepo : MessageLogRepository {
    val logs = mutableListOf<MessageLog>()

    override suspend fun getAllMessageLogs(): List<MessageLog> {
        return logs.sortedByDescending { it.sentAt }
    }

    override suspend fun addMessageLog(log: MessageLog) {
        logs.add(log)
    }
}

class ChatScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // US 02.12.01: the owner sees the entrant's name, the campsite and the chat
    @Test
    fun ownerChat_showsEntrantAndMessages() {
        composeTestRule.setContent {
            ChatScreen(
                reservationId = "res-01",
                viewerRole = ROLE_OWNER,
                viewerId = "fake-owner-01",
                reservationRepository = TempReservationRecordRepo(),
                messageRepository = TempMessageRepo(),
                messageLogRepository = FakeMessageLogRepo()
            )
        }
        composeTestRule.onAllNodesWithText("Alex Kim")[0].assertIsDisplayed()
        composeTestRule.onNodeWithText("Grande Cache Cookhouse Site - 2027-05-01 to 2027-05-02")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Owner (You)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Welcome! Check-in is after 3 PM.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Thanks, see you then.").assertIsDisplayed()
    }

    // US 02.12.01: an empty message is not sent
    @Test
    fun ownerChat_emptyMessage_showsErrorAndSendsNothing() {
        val logs = FakeMessageLogRepo()
        composeTestRule.setContent {
            ChatScreen(
                reservationId = "res-01",
                viewerRole = ROLE_OWNER,
                viewerId = "fake-owner-01",
                reservationRepository = TempReservationRecordRepo(),
                messageRepository = TempMessageRepo(),
                messageLogRepository = logs
            )
        }
        composeTestRule.onNodeWithText("Send").performClick()
        composeTestRule.onNodeWithText("Message can't be empty.").assertIsDisplayed()
        Assert.assertEquals(0, logs.logs.size)
    }

    // US 02.12.01, US 03.12.01: the message is delivered, confirmed and logged for admins
    @Test
    fun ownerChat_send_confirmsAndLogsForAdmins() {
        val logs = FakeMessageLogRepo()
        composeTestRule.setContent {
            ChatScreen(
                reservationId = "res-01",
                viewerRole = ROLE_OWNER,
                viewerId = "fake-owner-01",
                reservationRepository = TempReservationRecordRepo(),
                messageRepository = TempMessageRepo(),
                messageLogRepository = logs
            )
        }
        composeTestRule.onNodeWithTag("message_input").performTextInput("The gate code is 1234")
        composeTestRule.onNodeWithText("Send").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Message sent.").assertIsDisplayed()
        composeTestRule.onNodeWithText("The gate code is 1234").assertIsDisplayed()
        Assert.assertEquals(1, logs.logs.size)
        Assert.assertEquals("The gate code is 1234", logs.logs[0].content)
        Assert.assertEquals("Alex Kim", logs.logs[0].entrantName)
    }

    // US 01.14.01: the entrant sees the chat and can reply
    @Test
    fun entrantChat_showsMessagesAndSends() {
        val logs = FakeMessageLogRepo()
        composeTestRule.setContent {
            ChatScreen(
                reservationId = "res-01",
                viewerRole = ROLE_ENTRANT,
                viewerId = "fake-id-01",
                reservationRepository = TempReservationRecordRepo(),
                messageRepository = TempMessageRepo(),
                messageLogRepository = logs
            )
        }
        composeTestRule.onNodeWithText("Campsite owner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Welcome! Check-in is after 3 PM.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("message_input").performTextInput("Can we arrive early?")
        composeTestRule.onNodeWithText("Send").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Message sent.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Can we arrive early?").assertIsDisplayed()
        // only owner messages are logged for admins
        Assert.assertEquals(0, logs.logs.size)
    }

    // someone who is not part of the reservation cannot use its chat
    @Test
    fun chat_notYourReservation_isBlocked() {
        composeTestRule.setContent {
            ChatScreen(
                reservationId = "res-01",
                viewerRole = ROLE_OWNER,
                viewerId = "some-other-owner",
                reservationRepository = TempReservationRecordRepo(),
                messageRepository = TempMessageRepo(),
                messageLogRepository = FakeMessageLogRepo()
            )
        }
        composeTestRule.onNodeWithText("You can only message about your own reservations.")
            .assertIsDisplayed()
    }

    // the owner's Message button on an active reservation
    @Test
    fun ownerReservations_messageButton_callsBack() {
        var clicked: Reservation? = null
        composeTestRule.setContent {
            OwnerReservationsScreen(
                repository = TempReservationRecordRepo(),
                ownerId = "fake-owner-01",
                today = "2026-11-25",
                onMessageClick = { clicked = it }
            )
        }
        composeTestRule.onNodeWithText("Message entrant").performClick()
        Assert.assertEquals("res-01", clicked?.id)
    }

    // the entrant's Message button on an active reservation
    @Test
    fun myReservations_messageButton_callsBack() {
        var clicked: Reservation? = null
        composeTestRule.setContent {
            MyReservationsScreen(
                repository = TempReservationRecordRepo(),
                entrantId = "fake-id-01",
                today = "2026-11-25",
                onMessageClick = { clicked = it }
            )
        }
        composeTestRule.onNodeWithText("Message owner").performClick()
        composeTestRule.onNodeWithText("Message owner").performScrollTo().performClick()
        Assert.assertEquals("res-01", clicked?.id)
    }
}