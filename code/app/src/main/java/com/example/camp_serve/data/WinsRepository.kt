package com.example.camp_serve.data

import com.example.camp_serve.model.CampsiteOffer

/*
 * WinsRepository.kt
 * Where an entrant's lottery wins (campsite offers they can reserve) come from, plus an
 * in-memory version with sample offers.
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
     * @param entrantId id of the entrant declining the offer
     */
    suspend fun declineWin(offerId: String, entrantId: String)
}


/**
 * In-memory [WinsRepository] that returns two sample offers for any entrant.
 * Declines are kept in memory per entrant.
 */
class TempWinsRepo : WinsRepository {
    private val declined = mutableSetOf<Pair<String, String>>()
    override suspend fun getWins(entrantId: String): List<CampsiteOffer> {
        val offer1 = sampleOffer
        val offer2 = sampleOffer.copy(
            id = "2",
            campsite = "Mountain View Site",
            availableDates = listOf(com.example.camp_serve.model.StayDates("2027-08-01", "2027-08-03"))
        )
        return listOf(offer1, offer2).filter { (entrantId to it.id) !in declined }
    }

    override suspend fun declineWin(offerId: String, entrantId: String) {
        declined.add(entrantId to offerId)
    }
}