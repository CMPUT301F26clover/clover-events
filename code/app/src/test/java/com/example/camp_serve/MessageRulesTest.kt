package com.example.camp_serve

import com.example.camp_serve.data.TempMessageRepo
import com.example.camp_serve.model.Message
import com.example.camp_serve.model.ROLE_ENTRANT
import com.example.camp_serve.model.ROLE_OWNER
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.service.canMessage
import com.example.camp_serve.service.messagesForReservation
import com.example.camp_serve.service.senderLabel
import com.example.camp_serve.service.validateMessage
import kotlinx.coroutines.runBlocking
import org.junit.Assert
import org.junit.Test

/*
 * MessageRulesTest.kt
 * Unit tests for chat message rules and TempMessageRepo
 * (US 01.14.01, US 02.12.01).
 */
class MessageRulesTest {

    private val reservation = Reservation(id = "r1", ownerId = "o1", entrantId = "e1")

    @Test
    fun validateMessage_empty_returnsMessage() {
        Assert.assertNotNull(validateMessage(""))
    }

    @Test
    fun validateMessage_onlySpaces_returnsMessage() {
        Assert.assertNotNull(validateMessage("   "))
    }

    @Test
    fun validateMessage_tooLong_returnsMessage() {
        Assert.assertNotNull(validateMessage("a".repeat(501)))
    }

    @Test
    fun validateMessage_normalText_isFine() {
        Assert.assertNull(validateMessage("Hello!"))
    }

    @Test
    fun messagesForReservation_onlyThatChat_oldestFirst() {
        val messages = listOf(
            Message(id = "2", reservationId = "r1", sentAt = 20),
            Message(id = "x", reservationId = "r2", sentAt = 5),
            Message(id = "1", reservationId = "r1", sentAt = 10)
        )
        val result = messagesForReservation(messages, "r1")
        Assert.assertEquals(listOf("1", "2"), result.map { it.id })
    }

    @Test
    fun senderLabel_ownerViewingOwnMessage_isOwnerYou() {
        val message = Message(senderRole = ROLE_OWNER)
        Assert.assertEquals("Owner (You)", senderLabel(message, ROLE_OWNER))
    }

    @Test
    fun senderLabel_ownerMessageSeenByEntrant_isOwner() {
        val message = Message(senderRole = ROLE_OWNER)
        Assert.assertEquals("Owner", senderLabel(message, ROLE_ENTRANT))
    }

    @Test
    fun senderLabel_entrantMessageSeenByOwner_isEntrantName() {
        val message = Message(senderRole = ROLE_ENTRANT, entrantName = "Alex Kim")
        Assert.assertEquals("Alex Kim", senderLabel(message, ROLE_OWNER))
    }

    @Test
    fun senderLabel_entrantViewingOwnMessage_isYou() {
        val message = Message(senderRole = ROLE_ENTRANT, entrantName = "Alex Kim")
        Assert.assertEquals("You", senderLabel(message, ROLE_ENTRANT))
    }

    @Test
    fun canMessage_ownerOfReservation_isAllowed() {
        Assert.assertTrue(canMessage(reservation, ROLE_OWNER, "o1"))
    }

    @Test
    fun canMessage_otherOwner_isNotAllowed() {
        Assert.assertFalse(canMessage(reservation, ROLE_OWNER, "o2"))
    }

    @Test
    fun canMessage_entrantOfReservation_isAllowed() {
        Assert.assertTrue(canMessage(reservation, ROLE_ENTRANT, "e1"))
    }

    @Test
    fun canMessage_otherEntrant_isNotAllowed() {
        Assert.assertFalse(canMessage(reservation, ROLE_ENTRANT, "e2"))
    }

    @Test
    fun tempRepo_sendMessage_addsItWithAnId() = runBlocking {
        val repo = TempMessageRepo()
        repo.sendMessage(Message(reservationId = "res-09", text = "hi", sentAt = 100))
        val result = repo.getMessagesForReservation("res-09")
        Assert.assertEquals(1, result.size)
        Assert.assertTrue(result[0].id != "")
    }

    @Test
    fun tempRepo_getMessages_onlyReturnsThatReservation() = runBlocking {
        val repo = TempMessageRepo()
        // the demo chat is on res-01
        Assert.assertEquals(2, repo.getMessagesForReservation("res-01").size)
        Assert.assertEquals(0, repo.getMessagesForReservation("res-02").size)
    }
}