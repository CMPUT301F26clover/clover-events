package com.example.camp_serve.model

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/*
 * StayNights.kt
 * Night-by-night date helpers for reserving a campsite. Dates are "YYYY-MM-DD"
 * strings, like Campsite.availableDates and Reservation.startDate/endDate.
 * A stay runs from its first night to its last night, both included.
 * Uses Calendar rather than java.time so it works on the app's minimum Android version.
 * Outstanding issues: none.
 */

object StayNights {
    /** Most nights one reservation can hold. */
    const val MAX_NIGHTS = 30

    private fun format(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }

    /**
     * The day as midnight UTC in epoch milliseconds, or null if it isn't a real "YYYY-MM-DD" date.
     *
     * @param day the date text
     */
    fun parse(day: String): Long? =
        if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(day)) null
        else try { format().parse(day)?.time } catch (_: ParseException) { null }

    /**
     * The date text for a day, e.g. "2026-12-05".
     *
     * @param millis midnight UTC of the day, in epoch milliseconds
     */
    fun format(millis: Long): String = format().format(millis)

    /**
     * Today's date in the device's time zone, as "YYYY-MM-DD".
     *
     * @param now current time in epoch milliseconds
     * @param zone the time zone the entrant is in
     */
    fun today(now: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }.format(now)

    /**
     * Every night from [first] to [last], both included. Empty if either date is
     * invalid, [last] is before [first], or the stay is longer than [MAX_NIGHTS].
     *
     * @param first the first night
     * @param last the last night
     */
    fun between(first: String, last: String): List<String> {
        val start = parse(first) ?: return emptyList()
        val end = parse(last) ?: return emptyList()
        if (end < start) return emptyList()
        val nights = mutableListOf<String>()
        val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = start }
        while (day.timeInMillis <= end) {
            if (nights.size == MAX_NIGHTS) return emptyList()
            nights.add(format(day.timeInMillis))
            day.add(Calendar.DAY_OF_MONTH, 1)
        }
        return nights
    }

    /**
     * Every night of a stay, or empty if the stay's dates are invalid.
     *
     * @param stay the stay
     */
    fun of(stay: StayDates): List<String> = between(stay.startDate, stay.endDate)

    /**
     * The nights a winner can still reserve: the campsite's configured nights that
     * are real dates, not in the past and not already booked, in date order.
     *
     * @param configured the campsite's available dates
     * @param booked nights already taken by other reservations
     * @param today today's date
     */
    fun free(configured: List<String>, booked: Set<String>, today: String): List<String> =
        configured.distinct()
            .filter { parse(it) != null && it >= today && it !in booked }
            .sorted()

    /**
     * The stay from [first] to [last] if every night in between is free, else null.
     *
     * @param first the first night chosen
     * @param last the last night chosen
     * @param free nights that can be reserved
     */
    fun stayFor(first: String, last: String, free: Collection<String>): StayDates? {
        val nights = between(first, last)
        return if (nights.isNotEmpty() && free.containsAll(nights)) StayDates(first, last) else null
    }
}
