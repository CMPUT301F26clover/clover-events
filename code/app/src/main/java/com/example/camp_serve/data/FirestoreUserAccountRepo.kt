package com.example.camp_serve.data

import com.example.camp_serve.model.UserRole
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/*
 * FirestoreUserAccountRepo.kt
 * The real UserAccountRepository. Uses the "users" collection, one document per device.
 * Outstanding issues: none.
 */

/**
 * Loads roles and removes the owner role in Firestore.
 */
class FirestoreUserAccountRepo : UserAccountRepository {

    private val users = FirebaseFirestore.getInstance().collection("users")

    override suspend fun getRoles(id: String): Set<UserRole> {
        val doc = users.document(id).get().await()
        return if (doc.exists()) UserRole.fromDocument(doc) else emptySet()
    }

    override suspend fun getAdminIds(): Set<String> {
        val result = users.get().await()
        return result.documents
            .filter { UserRole.isFlagTrue(it.get("isAdmin")) }
            .map { it.id }
            .toSet()
    }

    override suspend fun removeOwnerRole(id: String) {
        // isEntrant stays true so an old-style document (only a "role" field)
        // does not fall back to its owner role.
        val changes = mapOf(
            "isEntrant" to true,
            "isOwner" to false,
            "isCampsiteOwner" to false,
            "ownerRemoved" to true
        )
        users.document(id).set(changes, SetOptions.merge()).await()
    }
}