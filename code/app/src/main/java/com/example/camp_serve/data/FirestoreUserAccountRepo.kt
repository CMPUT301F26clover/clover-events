package com.example.camp_serve.data

import com.example.camp_serve.model.UserRole
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/*
 * FirestoreUserAccountRepo.kt
 * The real UserAccountRepository. Uses the "users" collection, one document per device.
 */

/**
 * Loads roles and updates role removal flags in Firestore.
 */
class FirestoreUserAccountRepo(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) : UserAccountRepository {

    private val users = db.collection("users")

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
        // isEntrant stays true so a legacy document (only a "role" field)
        // does not fall back to its owner role.
        val changes = mapOf(
            "isEntrant" to true,
            "isOwner" to false,
            "isCampsiteOwner" to false,
            "ownerRemoved" to true
        )
        users.document(id).set(changes, SetOptions.merge()).await()
    }

    override suspend fun removeEntrantRole(id: String) {
        val changes = mapOf(
            "isEntrant" to false,
            "entrantRemoved" to true
        )
        users.document(id).set(changes, SetOptions.merge()).await()
    }
}