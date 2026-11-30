package com.example.camp_serve.data

import com.example.camp_serve.model.Message
import com.example.camp_serve.service.messagesForReservation
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/*
 * FirestoreMessageRepo.kt
 * The real MessageRepository. Messages are saved in the "messages" collection
 * in Firestore, each with the id of the reservation (and so the entrant and
 * campsite) its chat belongs to.
 * Outstanding issues: messages with wrong field types are skipped, not shown.
 */

/**
 * Loads and saves chat messages in Firestore.
 */
class FirestoreMessageRepo : MessageRepository {

    private val messages = FirebaseFirestore.getInstance().collection("messages")

    override suspend fun getMessagesForReservation(reservationId: String): List<Message> {
        val result = messages.whereEqualTo("reservationId", reservationId).get().await()
        return toMessages(result.documents, reservationId)
    }

    override fun observeMessages(reservationId: String): Flow<List<Message>> = callbackFlow {
        val listener = messages.whereEqualTo("reservationId", reservationId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    trySend(toMessages(snapshot.documents, reservationId))
                }
            }
        awaitClose { listener.remove() }
    }

    override suspend fun sendMessage(message: Message) {
        // if there's no id yet, let Firestore make one
        var toSave = message
        if (toSave.id == "") {
            toSave = toSave.copy(id = messages.document().id)
        }
        messages.document(toSave.id).set(toSave).await()
    }

    /**
     * Turns Firestore docs into messages, oldest first. A doc with a wrong
     * field type is skipped instead of crashing.
     */
    private fun toMessages(docs: List<DocumentSnapshot>, reservationId: String): List<Message> {
        val list = mutableListOf<Message>()
        for (doc in docs) {
            try {
                val message = doc.toObject(Message::class.java)
                if (message != null) {
                    list.add(message)
                }
            } catch (e: Exception) {
                // skip this one
            }
        }
        return messagesForReservation(list, reservationId)
    }
}