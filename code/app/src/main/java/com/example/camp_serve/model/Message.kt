package com.example.camp_serve.model

/*
 * Message.kt
 * One chat message between an entrant and the owner of a campsite they reserved
 * (US 01.14.01, US 02.12.01).
 * Outstanding issues: none.
 */

/** Sender role used for messages written by an entrant. */
const val ROLE_ENTRANT = "entrant"
/** Sender role used for messages written by a campsite owner. */
const val ROLE_OWNER = "owner"

/**
 * A message sent in the chat about one reservation.
 * Every field has a default value so Firestore can turn it back into a message.
 *
 * @property id unique id of the message
 * @property reservationId id of the reservation the chat is about
 * @property campsiteId id of the campsite
 * @property campsiteName name of the campsite, saved for lists
 * @property entrantId id of the entrant in the chat
 * @property entrantName name of the entrant, saved for lists
 * @property ownerId id of the campsite owner in the chat
 * @property senderRole "entrant" or "owner", whoever wrote it
 * @property text the message
 * @property sentAt when it was sent, in epoch milliseconds
 */
data class Message(
    val id: String = "",
    val reservationId: String = "",
    val campsiteId: String = "",
    val campsiteName: String = "",
    val entrantId: String = "",
    val entrantName: String = "",
    val ownerId: String = "",
    val senderRole: String = ROLE_ENTRANT,
    val text: String = "",
    val sentAt: Long = 0L
)