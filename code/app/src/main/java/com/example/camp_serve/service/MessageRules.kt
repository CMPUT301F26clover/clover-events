package com.example.camp_serve.service

import com.example.camp_serve.model.Message
import com.example.camp_serve.model.Reservation
import com.example.camp_serve.model.ROLE_ENTRANT
import com.example.camp_serve.model.ROLE_OWNER

/*
 * MessageRules.kt
 * Small helpers for chat messages: checking a message before it is sent,
 * picking one chat's messages, labelling who sent them and checking who is
 * allowed to chat (US 01.14.01, US 02.12.01).
 * Outstanding issues: none.
 */

/** Longest chat message allowed, in characters. */
const val MAX_MESSAGE_LENGTH = 500

/**
 * Checks a message before it is sent.
 *
 * @param text the message
 * @return a message saying what is wrong, or null if it is fine
 */
fun validateMessage(text: String): String? {
    if (text.isBlank()) {
        return "Message can't be empty."
    }
    if (text.length > MAX_MESSAGE_LENGTH) {
        return "Messages can be at most 500 characters."
    }
    return null
}

/**
 * Picks the messages of one reservation's chat, oldest first.
 *
 * @param messages messages from any chats
 * @param reservationId the reservation whose chat we want
 * @return that chat's messages in the order they were sent
 */
fun messagesForReservation(messages: List<Message>, reservationId: String): List<Message> {
    val result = mutableListOf<Message>()
    for (message in messages) {
        if (message.reservationId == reservationId) {
            result.add(message)
        }
    }
    return result.sortedBy { it.sentAt }
}

/**
 * The name shown above a message, like "Owner (You)" in the storyboard.
 *
 * @param message the message
 * @param viewerRole "entrant" or "owner", whoever is looking at the chat
 * @return the label to show
 */
fun senderLabel(message: Message, viewerRole: String): String {
    if (message.senderRole == ROLE_OWNER) {
        if (viewerRole == ROLE_OWNER) {
            return "Owner (You)"
        }
        return "Owner"
    }
    if (viewerRole == ROLE_ENTRANT) {
        return "You"
    }
    return message.entrantName
}

/**
 * Checks that someone is part of a reservation: the entrant who booked it or
 * the owner of its campsite. Nobody else can use its chat.
 *
 * @param reservation the reservation the chat is about
 * @param viewerRole "entrant" or "owner"
 * @param viewerId the viewer's id
 * @return true if they are allowed to chat about it
 */
fun canMessage(reservation: Reservation, viewerRole: String, viewerId: String): Boolean {
    if (viewerRole == ROLE_OWNER) {
        return reservation.ownerId == viewerId
    }
    if (viewerRole == ROLE_ENTRANT) {
        return reservation.entrantId == viewerId
    }
    return false
}