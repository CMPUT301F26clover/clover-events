// Tests availability range conversion, validation, and search matching.
package com.example.camp_serve

import com.example.camp_serve.ui.owner.campsites.expandAvailableDates
import com.example.camp_serve.ui.owner.campsites.groupAvailableDates
import com.example.camp_serve.ui.entrant.campsites.matchesStay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvailableDatesTest {
    @Test
    fun rangeIncludesBothDatesAndLeapDay() {
        val dates = expandAvailableDates("2028-02-28", "2028-03-01")!!
        assertEquals(listOf("2028-02-28", "2028-02-29", "2028-03-01"), dates)
        assertTrue(matchesStay(dates, "2028-02-28", "2028-03-02"))
        assertFalse(matchesStay(dates, "2028-02-28", "2028-03-03"))
    }

    @Test
    fun rejectsInvalidReversedAndExcessiveRanges() {
        assertNull(expandAvailableDates("2027-02-29", "2027-03-01"))
        assertNull(expandAvailableDates("2027-03-02", "2027-03-01"))
        assertNull(expandAvailableDates("2020-01-01", "2050-01-01"))
    }

    @Test
    fun groupsOverlappingAndSeparateDatesWithoutLosingUnknownValues() {
        val dates = listOf("2027-05-02", "2027-05-01", "2027-05-02", "2027-05-04", "unknown")
        assertEquals(
            listOf(listOf("2027-05-01", "2027-05-02"), listOf("2027-05-04"), listOf("unknown")),
            groupAvailableDates(dates)
        )
    }
}
