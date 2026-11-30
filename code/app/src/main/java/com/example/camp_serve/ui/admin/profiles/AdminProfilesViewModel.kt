// Loads and removes entrant and owner profiles for the administrator.
package com.example.camp_serve.ui.admin.profiles

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.service.FirebaseCampsiteImageStorage
import com.example.camp_serve.data.FirestoreCampsiteRepo
import com.example.camp_serve.data.FirestoreEntrantRepo
import com.example.camp_serve.data.FirestoreLotteryCancellation
import com.example.camp_serve.data.FirestoreLotteryWaitlistRemoval
import com.example.camp_serve.data.FirestoreOwnerRepo
import com.example.camp_serve.data.FirestoreReservationRecordRepo
import com.example.camp_serve.data.FirestoreUserAccountRepo
import com.example.camp_serve.data.OwnerRepository
import com.example.camp_serve.data.UserAccountRepository
import com.example.camp_serve.model.Entrant
import com.example.camp_serve.model.Owner
import com.example.camp_serve.service.EntrantRemovalService
import com.example.camp_serve.service.OwnerRemovalService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Loads and removes entrant and owner profiles for the administrator.
 * Removing an owner also cancels their lotteries and reservations and deletes
 * their campsites (see [OwnerRemovalService]).
 */
class AdminProfilesViewModel(
    private val entrantRepo: EntrantRepository = FirestoreEntrantRepo(entrantId = ""),
    private val ownerRepo: OwnerRepository = FirestoreOwnerRepo(ownerId = ""),
    private val accounts: UserAccountRepository = FirestoreUserAccountRepo(),
    removalService: OwnerRemovalService? = null,
    entrantRemovalService: EntrantRemovalService? = null
) : ViewModel() {

    private val entrantService by lazy {
        entrantRemovalService ?: EntrantRemovalService(
            accounts = accounts,
            entrants = entrantRepo,
            reservations = FirestoreReservationRecordRepo(),
            waitlists = FirestoreLotteryWaitlistRemoval()
        )
    }

    // Built when first used, so tests that pass their own service never touch Firestore.
    private val service by lazy {
        removalService ?: OwnerRemovalService(
            accounts = accounts,
            owners = ownerRepo,
            campsites = FirestoreCampsiteRepo(),
            reservations = FirestoreReservationRecordRepo(),
            lotteries = FirestoreLotteryCancellation(),
            deleteImage = { url -> FirebaseCampsiteImageStorage().delete(url) }
        )
    }

    var entrants by mutableStateOf<List<Entrant>>(emptyList())
        private set
    var owners by mutableStateOf<List<Owner>>(emptyList())
        private set

    /** Ids of admin accounts. The screen hides Remove for them. */
    var adminIds by mutableStateOf<Set<String>>(emptySet())
        private set
    var isLoading by mutableStateOf(true)
        private set

    /** True while an owner is being removed, so Remove can't be pressed twice. */
    var isRemoving by mutableStateOf(false)
        private set

    /** One-time message for the screen to show, e.g. "Removed Sam. ...". */
    var message by mutableStateOf<String?>(null)
        private set

    init { load() }

    fun load() {
        viewModelScope.launch {
            isLoading = true
            try {
                entrants = entrantRepo.getAllEntrants()
                owners = ownerRepo.getAllOwners()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Couldn't load profiles: ${e.message}"
            }
            adminIds = try {
                accounts.getAdminIds()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptySet() // the service still refuses to remove an admin
            }
            isLoading = false
        }
    }

    fun removeEntrant(entrant: Entrant) {
        if (isRemoving) return
        viewModelScope.launch {
            isRemoving = true
            val name = entrant.name.ifBlank { entrant.id }
            try {
                val result = entrantService.removeEntrant(entrant.id)
                message = result.summary(name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Couldn't remove $name: ${e.message}"
            }
            try {
                entrants = entrantRepo.getAllEntrants()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // keep the list we have
            }
            isRemoving = false
        }
    }

    fun removeOwner(owner: Owner) {
        if (isRemoving) return
        viewModelScope.launch {
            isRemoving = true
            val name = owner.name.ifBlank { owner.id }
            try {
                val result = service.removeOwner(owner.id)
                message = result.summary(name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Couldn't remove $name: ${e.message}"
            }
            try {
                owners = ownerRepo.getAllOwners()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // keep the list we have
            }
            isRemoving = false
        }
    }

    fun messageShown() {
        message = null
    }
}