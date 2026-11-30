package com.example.camp_serve.data

import android.util.Base64
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.model.CampsiteOffer
import com.example.camp_serve.model.StayDates
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/*
 * FirestoreWinsRepo.kt
 * Builds entrant offers from winning lottery records and current campsite details.
 */

/**
 * Loads winning lotteries and their current campsite details from Firestore.
 *
 * @param db Firestore instance containing lotteries and campsites
 * @param clock supplies the current time in Unix epoch milliseconds
 */
class FirestoreWinsRepo(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val clock: () -> Long = System::currentTimeMillis
) : WinsRepository {
    /** Encodes an identifier for use in an offer ID. */
    private fun encodeId(id: String): String =
        Base64.encodeToString(id.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    /** Returns the entrant's decline document for an offer. */
    private fun declineDoc(entrantId: String, offerId: String) =
        db.collection("entrants").document(entrantId).collection("declinedOffers")
            .document(encodeId(offerId))

    /**
     * Loads unexpired winning offers, excluding declines for the current draw.
     * Dates are configured campsite dates and are not checked against bookings.
     * @param entrantId identifier of the winning entrant
     * @return current offers
     * @throws IllegalArgumentException if the entrant ID is invalid
     * @throws Exception if a Firestore read fails
     */
    override suspend fun getWins(entrantId: String): List<CampsiteOffer> {
        require(entrantId.isNotBlank() && '/' !in entrantId)
        val now = clock()
        val snapshots = db.collection("lotteries")
            .whereArrayContains("winnerIds", entrantId).get().await()
        val offers = mutableListOf<CampsiteOffer>()
        for (snapshot in snapshots.documents) {
            val lottery = snapshot.toObject(LotteryDocument::class.java) ?: continue
            if (lottery.drawNumber == 0L || lottery.state == "CLOSED" || now >= lottery.bookingEnd) continue
            for (site in lottery.campsites) {
                if (site.id.isBlank()) continue
                val current = db.collection("campsites").document(site.id).get().await()
                    .toObject(Campsite::class.java) ?: continue
                if (current.ownerId != lottery.ownerId) continue
                val offerId = "${encodeId(snapshot.id)}:${encodeId(site.id)}"
                val declined = declineDoc(entrantId, offerId).get().await()
                if (declined.getLong("drawNumber") == lottery.drawNumber) continue
                offers.add(CampsiteOffer(
                    id = offerId,
                    campsiteId = site.id,
                    campsite = current.name,
                    ownerId = current.ownerId,
                    availableDates = current.availableDates.distinct().sorted()
                        .map { StayDates(it, it) },
                    rules = current.rules
                ))
            }
        }
        return offers
    }

    /**
     * Saves a decline for the current draw after checking the entrant is still a winner.
     * @param offerId encoded lottery and campsite identifiers separated by a colon
     * @param entrantId identifier of the entrant declining the offer
     * @throws IllegalArgumentException if an identifier is invalid
     * @throws IllegalStateException if the offer is no longer active
     */
    override suspend fun declineWin(offerId: String, entrantId: String) {
        require(entrantId.isNotBlank() && '/' !in entrantId)
        val encoded = offerId.split(':')
        require(encoded.size == 2 && encoded.all { it.isNotBlank() })
        val parts = encoded.map { String(Base64.decode(it, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8) }
        require(parts.all { it.isNotBlank() && '/' !in it && it != "." && it != ".." })
        val lotteryRef = db.collection("lotteries").document(parts[0])
        val declineRef = declineDoc(entrantId, offerId)
        db.runTransaction { transaction ->
            val lottery = transaction.get(lotteryRef).toObject(LotteryDocument::class.java)
            check(lottery != null && lottery.drawNumber > 0 && lottery.state != "CLOSED" &&
                clock() < lottery.bookingEnd && entrantId in lottery.winnerIds &&
                lottery.campsites.any { it.id == parts[1] }) { "The offer is no longer active." }
            transaction.set(declineRef, mapOf("lotteryId" to parts[0], "campsiteId" to parts[1],
                "drawNumber" to lottery.drawNumber, "declinedAt" to clock()))
        }.await()
    }
}
