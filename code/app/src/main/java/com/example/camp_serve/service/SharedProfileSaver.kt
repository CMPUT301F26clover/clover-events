// Saves shared profile details for entrant and campsite owner roles.
package com.example.camp_serve.service

import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.data.OwnerRepository
import com.example.camp_serve.model.Entrant
import com.example.camp_serve.model.Owner

/**
 * Updates both role profiles using the existing repositories. A failure is
 * propagated so the caller can retry; the first write may already have succeeded.
 */
class SharedProfileSaver(
    private val entrants: EntrantRepository,
    private val owners: OwnerRepository
) {
    suspend fun saveEntrant(entrant: Entrant) {
        val owner = owners.getOwner()
        entrants.updateEntrant(entrant)
        owners.updateOwner(owner.copy(name = entrant.name, email = entrant.email, phone = entrant.phone))
    }

    suspend fun saveOwner(owner: Owner) {
        val entrant = entrants.getEntrant()
        owners.updateOwner(owner)
        entrants.updateEntrant(entrant.copy(name = owner.name, email = owner.email, phone = owner.phone))
    }
}
