package com.example.camp_serve.data

import com.example.camp_serve.model.CampsiteOffer

/*
 * WinsRepository.kt
 * Where an entrant's lottery wins (campsite offers they can reserve) come from, plus an
 * in-memory version with sample offers.
 * Outstanding issues: there is no Firestore version yet, so the app shows the same
 * sample offers to every entrant, and declining a win is not saved.
 */

/** Loads and updates an entrant's lottery wins. */
interface WinsRepository {
    /**
     * Gets the wins an entrant can still reserve.
     *
     * @param entrantId the entrant's device id
     * @return the entrant's campsite offers
     */
    suspend fun getWins(entrantId: String): List<CampsiteOffer>

    /**
     * Declines a win so the entrant can no longer reserve it.
     *
     * @param offerId id of the offer being declined
     */
    suspend fun declineWin(offerId: String)
}


/**
 * In-memory [WinsRepository] that returns two sample offers for any entrant.
 * Declining does nothing. Used until wins are saved in Firestore.
 */
class TempWinsRepo : WinsRepository {
    override suspend fun getWins(entrantId: String): List<CampsiteOffer> {
        val offer1 = sampleOffer
        val offer2 = sampleOffer.copy(
            id = "2",
            campsite = "Mountain View Site",
            availableDates = listOf(com.example.camp_serve.model.StayDates("2027-08-01", "2027-08-03"))
        )
        return listOf(offer1, offer2)
    }

    override suspend fun declineWin(offerId: String) {

    }
}