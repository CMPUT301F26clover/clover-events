package com.example.camp_serve.data

import com.example.camp_serve.model.Lottery
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/*
 * LotteryCancellation.kt
 * Cancels every lottery of one owner by setting its state to CLOSED. A closed
 * lottery can't be joined, drawn or booked (see Lottery.refreshState and
 * Lottery.drawIfReady) and still loads normally.
 * Outstanding issues: the collection name below must match the one
 * FirestoreLotteryRepo uses for lottery documents.
 */

/**
 * Cancels lotteries when an admin removes their owner.
 */
interface LotteryCancellation {

    /**
     * Closes every lottery that is not already closed.
     *
     * @param ownerId the owner whose lotteries to cancel
     * @return how many lotteries were cancelled
     */
    suspend fun cancelForOwner(ownerId: String): Int
}

/**
 * Cancels lotteries in Firestore with a one-field update of "state".
 *
 * @param collection name of the Firestore collection holding the lottery documents
 */
class FirestoreLotteryCancellation(
    private val collection: String = "lotteries"
) : LotteryCancellation {

    private val lotteries = FirebaseFirestore.getInstance().collection(collection)

    override suspend fun cancelForOwner(ownerId: String): Int {
        val docs = lotteries.whereEqualTo("ownerId", ownerId).get().await().documents
        var cancelled = 0
        for (doc in docs) {
            if (doc.getString("state") != Lottery.State.CLOSED.name) {
                doc.reference.update("state", Lottery.State.CLOSED.name).await()
                cancelled++
            }
        }
        return cancelled
    }
}