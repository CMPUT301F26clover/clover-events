package com.example.camp_serve.data

import com.example.camp_serve.model.Message
import com.example.camp_serve.model.ROLE_ENTRANT
import com.example.camp_serve.model.ROLE_OWNER
import com.example.camp_serve.service.messagesForReservation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/*
 * TempMessageRepo.kt
 * A fake MessageRepository that keeps messages in a list.
 * Used in tests and previews so they don't need Firestore.
 * Outstanding issues: data is lost when the app closes (on purpose).
 */

/**
 * Keeps messages in memory, starting with a short demo chat for reservation res-01.
 */
class TempMessageRepo : MessageRepository {

    private var nextId = 1

    // demo chat so the chat screen has something to show
    private val all = MutableStateFlow(
        listOf(
            Message(
                id = "msg-demo-1",
                reservationId = "res-01",
                campsiteId = "camp-01",
                campsiteName = "Grande Cache Cookhouse Site",
                entrantId = "fake-id-01",
                entrantName = "Alex Kim",
                ownerId = "fake-owner-01",
                senderRole = ROLE_OWNER,
                text = "Welcome! Check-in is after 3 PM.",
                sentAt = 1L
            ),
            Message(
                id = "msg-demo-2",
                reservationId = "res-01",
                campsiteId = "camp-01",
                campsiteName = "Grande Cache Cookhouse Site",
                entrantId = "fake-id-01",
                entrantName = "Alex Kim",
                ownerId = "fake-owner-01",
                senderRole = ROLE_ENTRANT,
                text = "Thanks, see you then.",
                sentAt = 2L
            )
        )
    )

    override suspend fun getMessagesForReservation(reservationId: String): List<Message> {
        return messagesForReservation(all.value, reservationId)
    }

    override fun observeMessages(reservationId: String): Flow<List<Message>> {
        return all.map { messagesForReservation(it, reservationId) }
    }

    override suspend fun sendMessage(message: Message) {
        var toSave = message
        if (toSave.id == "") {
            toSave = toSave.copy(id = "msg-" + nextId)
            nextId++
        }
        all.value = all.value + toSave
    }
}