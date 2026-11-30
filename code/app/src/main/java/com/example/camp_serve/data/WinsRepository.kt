package com.example.camp_serve.data

import com.example.camp_serve.model.CampsiteOffer

interface WinsRepository {
    suspend fun getWins(entrantId: String): List<CampsiteOffer>
    suspend fun declineWin(offerId: String)
}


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