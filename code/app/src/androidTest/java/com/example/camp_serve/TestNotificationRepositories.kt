package com.example.camp_serve

import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.data.NotificationLogRepository
import com.example.camp_serve.data.NotificationRepository
import com.example.camp_serve.model.Entrant
import com.example.camp_serve.model.Notification
import com.example.camp_serve.model.NotificationLog
import com.example.camp_serve.model.newestFirst
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/*
 * TestNotificationRepositories.kt
 * In-memory stand-ins for the notification collections, used by intent tests so
 * they don't need Firestore. Test-only; the app uses the Firestore versions.
 */

/** In-memory "notifications" collection. */
internal class TestNotificationRepository(initial: List<Notification> = emptyList()) : NotificationRepository {
    private val saved = linkedMapOf<String, Notification>().apply { initial.forEach { put(it.id, it) } }

    val all: List<Notification> get() = saved.values.toList().newestFirst()

    override suspend fun saveAll(notifications: List<Notification>) {
        notifications.forEach { saved[it.id] = it }
    }

    override suspend fun getForRecipient(recipientId: String): List<Notification> =
        all.filter { it.recipientId == recipientId }

    override suspend fun getSentBy(senderId: String): List<Notification> =
        all.filter { it.senderId == senderId }

    override fun observeForRecipient(recipientId: String): Flow<List<Notification>> =
        flowOf(all.filter { it.recipientId == recipientId })
}

/** In-memory admin notification log. */
internal class TestNotificationLogRepository : NotificationLogRepository {
    val saved = mutableListOf<NotificationLog>()
    override suspend fun getAllNotificationLogs(): List<NotificationLog> = saved
    override suspend fun addNotificationLog(log: NotificationLog) {
        saved += log
    }
}

/**
 * Entrant profiles where every entrant is named "Name <id>".
 *
 * @param optedOut ids of entrants who turned notifications off
 */
internal class TestEntrantProfiles(private val optedOut: Set<String> = emptySet()) : EntrantRepository {
    override suspend fun getEntrant(): Entrant = error("Not used")
    override suspend fun updateEntrant(entrant: Entrant) = error("Not used")
    override suspend fun deleteEntrant(id: String) = error("Not used")
    override suspend fun getAllEntrants(): List<Entrant> = error("Not used")
    override suspend fun getEntrantsByIds(ids: Collection<String>): List<Entrant> =
        ids.map { Entrant(id = it, name = "Name $it", notificationEnabled = it !in optedOut) }
}
