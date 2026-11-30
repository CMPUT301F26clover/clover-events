package com.example.camp_serve.ui.entrant.reserve

import com.example.camp_serve.model.CampsiteOffer
import com.example.camp_serve.model.StayDates
import com.example.camp_serve.model.StayNights
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/*
 * ReserveRules.kt
 * The rules behind My Wins and the Reserve screen, kept out of the UI so they can be
 * unit tested: grouping a win's campsites, when booking is open, picking the first and
 * last night, and the summary line.
 * Outstanding issues: none.
 */

/**
 * One lottery win: every campsite offer from the same lottery, in the order loaded.
 *
 * @param offers offers from any number of lotteries
 * @return one list of offers per lottery
 */
fun groupByLottery(offers: List<CampsiteOffer>): List<List<CampsiteOffer>> =
    offers.groupBy { it.lotteryId }.values.toList()

/**
 * Whether the winner can reserve right now.
 *
 * @param offer any offer from the win
 * @param now current time in epoch milliseconds
 */
fun isBookingOpen(offer: CampsiteOffer, now: Long): Boolean =
    now >= offer.bookingStart && now < offer.bookingEnd

/**
 * A note about the booking period, or null while booking is open.
 *
 * @param offer any offer from the win
 * @param now current time in epoch milliseconds
 * @param zone the entrant's time zone
 */
fun bookingNote(offer: CampsiteOffer, now: Long, zone: TimeZone = TimeZone.getDefault()): String? = when {
    now < offer.bookingStart -> "Booking opens " + dateTime(offer.bookingStart, zone) + "."
    now >= offer.bookingEnd -> "The booking period has ended."
    else -> null
}

/**
 * The first and last night after the entrant taps a night. The first tap picks the
 * first night; a later free night picks the last night; any other tap starts over.
 *
 * @param first the first night chosen so far, or null
 * @param last the last night chosen so far, or null
 * @param tapped the night just tapped
 * @param free nights that can be reserved
 * @return the new first and last night
 */
fun pickNight(first: String?, last: String?, tapped: String, free: Collection<String>): Pair<String?, String?> = when {
    first == null || last != null || tapped < first -> tapped to null
    tapped == first -> first to first
    StayNights.stayFor(first, tapped, free) != null -> first to tapped
    else -> tapped to null
}

/**
 * The stay picked so far: a single night until a last night is chosen.
 *
 * @param first the first night, or null if none
 * @param last the last night, or null for a one-night stay
 */
fun pickedStay(first: String?, last: String?): StayDates? =
    first?.let { StayDates(it, last ?: it) }

/**
 * Whether Reserve can be tapped: booking is open, a campsite and a stay are chosen,
 * and the rules are accepted.
 *
 * @param offer the chosen campsite, or null
 * @param stay the chosen stay, or null
 * @param accepted true if the entrant ticked the rules checkbox
 * @param now current time in epoch milliseconds
 */
fun canReserve(offer: CampsiteOffer?, stay: StayDates?, accepted: Boolean, now: Long): Boolean =
    offer != null && stay != null && accepted && isBookingOpen(offer, now) &&
        StayNights.stayFor(stay.startDate, stay.endDate, offer.availableDates.map { it.startDate }) != null

/**
 * The summary line, e.g. "Lakeview Campsite · 2027-07-04 to 2027-07-06 · 3 nights · $195".
 *
 * @param offer the chosen campsite
 * @param stay the chosen stay
 */
fun staySummary(offer: CampsiteOffer, stay: StayDates): String {
    val nights = StayNights.of(stay).size
    val parts = mutableListOf(offer.campsite, stay.label, if (nights == 1) "1 night" else "$nights nights")
    if (offer.price > 0) parts.add("$" + String.format(Locale.US, "%.0f", offer.price * nights))
    return parts.joinToString(" · ")
}

/** "Dec 5, 2026, 12:00 AM" in the entrant's time zone. */
private fun dateTime(millis: Long, zone: TimeZone): String =
    SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.getDefault()).apply { timeZone = zone }.format(millis)
