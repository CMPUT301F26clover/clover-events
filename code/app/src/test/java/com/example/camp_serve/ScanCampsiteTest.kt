// Tests matching scanned QR links to registered campsites.
package com.example.camp_serve

import com.example.camp_serve.data.TempCampsiteRepo
import com.example.camp_serve.ui.entrant.campsites.findScannedCampsiteId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

/** Tests validation of scanned campsite links against the repository. */
@RunWith(JUnit4::class)
class ScanCampsiteTest {
    // Only a valid link for an existing campsite returns an ID.
    @Test
    fun scannedLinkMustMatchAnExistingCampsite() = runBlocking {
        val repository = TempCampsiteRepo()
        assertEquals("camp-01", findScannedCampsiteId("campserve://campsite/camp-01", repository))
        assertNull(findScannedCampsiteId("campserve://campsite/missing", repository))
        assertNull(findScannedCampsiteId("https://example.com/camp-01", repository))
    }
}
