// Tests synchronization of entrant and campsite owner profiles.
package com.example.camp_serve

import com.example.camp_serve.service.SharedProfileSaver
import com.example.camp_serve.data.TempEntrantRepo
import com.example.camp_serve.data.TempOwnerRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SharedProfileSaverTest {
    @Test
    fun entrantEditUpdatesOwner() = runBlocking {
        val entrants = TempEntrantRepo()
        val owners = TempOwnerRepo()
        val updated = entrants.getEntrant().copy(name = "New Name", email = "new@example.com", phone = "1234567890")
        SharedProfileSaver(entrants, owners).saveEntrant(updated)
        val owner = owners.getOwner()
        assertEquals(updated.name, owner.name)
        assertEquals(updated.email, owner.email)
        assertEquals(updated.phone, owner.phone)
        assertEquals("fake-owner-01", owner.id)
    }

    @Test
    fun ownerEditUpdatesEntrantAndPreservesNotifications() = runBlocking {
        val entrants = TempEntrantRepo()
        val owners = TempOwnerRepo()
        entrants.updateEntrant(entrants.getEntrant().copy(notificationEnabled = false))
        val updated = owners.getOwner().copy(name = "Owner Name", email = "owner@example.com", phone = "")
        SharedProfileSaver(entrants, owners).saveOwner(updated)
        val entrant = entrants.getEntrant()
        assertEquals(updated.name, entrant.name)
        assertEquals(updated.email, entrant.email)
        assertEquals(updated.phone, entrant.phone)
        assertEquals("fake-id-01", entrant.id)
        assertFalse(entrant.notificationEnabled)
    }

    @Test
    fun failureOfSecondWriteIsReportedAndCanBeRetried() = runBlocking {
        val entrants = TempEntrantRepo()
        val owners = TempOwnerRepo()
        var fail = true
        val unreliableOwners = object : com.example.camp_serve.data.OwnerRepository by owners {
            override suspend fun updateOwner(owner: com.example.camp_serve.model.Owner) {
                if (fail) throw IllegalStateException("unavailable")
                owners.updateOwner(owner)
            }
        }
        val saver = SharedProfileSaver(entrants, unreliableOwners)
        val updated = entrants.getEntrant().copy(name = "New Name")
        try {
            saver.saveEntrant(updated)
            throw AssertionError("Expected save to fail")
        } catch (_: IllegalStateException) {
            assertEquals("New Name", entrants.getEntrant().name)
        }
        fail = false
        saver.saveEntrant(updated)
        assertEquals("New Name", owners.getOwner().name)
    }
}
