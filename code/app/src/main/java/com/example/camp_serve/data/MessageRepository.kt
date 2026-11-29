package com.example.camp_serve.data

import com.example.camp_serve.model.Message
import kotlinx.coroutines.flow.Flow

/*
 * MessageRepository.kt
 * Everything the app can do with chat messages. Screens only use this, so we
 * can swap the fake repo for Firestore.
 * Outstanding issues: none.
 */

/**
 * Loads and saves chat messages, one chat per reservation.
 */
interface MessageRepository {

    /**
     * Gets the messages of one reservation's chat.
     *
     * @param reservationId the reservation's id
     * @return its messages, oldest first
     */
    suspend fun getMessagesForReservation(reservationId: String): List<Message>

    /**
     * Follows one reservation's chat, so new messages show up on both
     * phones right away.
     *
     * @param reservationId the reservation's id
     * @return the chat's messages (oldest first), sent again whenever they change
     */
    fun observeMessages(reservationId: String): Flow<List<Message>>

    /**
     * Saves a message. If its id is empty, a new id is made.
     *
     * @param message the message to save
     */
    suspend fun sendMessage(message: Message)
}