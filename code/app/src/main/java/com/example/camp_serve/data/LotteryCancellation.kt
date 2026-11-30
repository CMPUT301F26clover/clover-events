package com.example.camp_serve.data

import com.example.camp_serve.model.Lottery
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/*
 * LotteryCancellation.kt
 * Cancels every lottery of one owner by setting its state to CLOSED. A closed
 * lottery can't be joined, drawn or booked (see Lottery.refreshState and
 * Lottery.drawIfReady) and still loads normally.
 * The collection name must stay consistent with FirestoreLotteryRepo.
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

fun interface LotteryWaitlistRemoval {

    /**
     * Removes the entrant from every waiting list they are on and can still leave.
     *
     * @param entrantId the entrant's id
     * @return how many waiting lists they were removed from
     */
    suspend fun removeEntrant(entrantId: String): Int
}

/**
 * Finds the waiting lists an entrant is on in Firestore ("waitingLists/{lotteryId}")
 * and leaves each one through [LotteryRepository.leaveLottery], which validates and
 * updates inside a transaction. Lotteries whose registration has ended or are no longer
 * open throw [IllegalStateException] and are skipped so draw history stays intact.
 *
 * @param db the Firestore instance
 * @param lotteryRepo used to leave each matching lottery
 */
class FirestoreLotteryWaitlistRemoval(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val lotteryRepo: LotteryRepository = FirestoreLotteryRepo(db)
) : LotteryWaitlistRemoval {

    override suspend fun removeEntrant(entrantId: String): Int {
        require(entrantId.isNotBlank()) { "Entrant ID must not be blank." }
        val docs = db.collection("waitingLists").get().await().documents
        var removed = 0
        for (doc in docs) {
            val saved = doc.toObject(WaitingListDocument::class.java) ?: continue
            val isListed = saved.entries.any { it.id == entrantId }
            if (!isListed) continue
            try {
                if (lotteryRepo.leaveLottery(doc.id, entrantId)) {
                    removed++
                }
            } catch (_: IllegalStateException) {
                // Registration has ended or lottery is no longer open; leave draw history alone.
            }
        }
        return removed
    }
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