package com.example.camp_serve.ui.entrant.alerts

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.data.FirestoreEntrantRepo
import com.example.camp_serve.data.FirestoreNotificationRepo
import com.example.camp_serve.data.NotificationRepository
import com.example.camp_serve.model.pendingPushes
import com.example.camp_serve.service.PushHistory
import com.example.camp_serve.service.PushNotifier
import kotlinx.coroutines.CancellationException

/*
 * PushNotificationListener.kt
 * Watches this device's notifications in Firestore and shows each new one as a
 * device notification.
 * Notifications skipped because of the opt-out never pop up, and nothing pops up
 * while the entrant has notifications turned off.
 * Outstanding issues: see PushNotifier (needs the app process to be running).
 */

/**
 * Put this once near the top of the app. It asks for notification permission on
 * Android 13+ and then posts device notifications as they arrive.
 *
 * @param entrantId this device's entrant id
 * @param notificationRepository where notifications are saved; Firestore by default
 * @param entrantRepository used to read the entrant's notification setting; Firestore by default
 */
@Composable
fun PushNotificationListener(
    entrantId: String,
    notificationRepository: NotificationRepository = remember { FirestoreNotificationRepo() },
    entrantRepository: EntrantRepository = remember(entrantId) { FirestoreEntrantRepo(entrantId) }
) {
    val context = LocalContext.current.applicationContext
    val history = remember(context) { PushHistory(context) }
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* if denied, PushNotifier.show() simply does nothing */ }

    LaunchedEffect(Unit) {
        PushNotifier.createChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && PushNotifier.needsPermission(context)) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(entrantId) {
        val since = history.since()
        try {
            notificationRepository.observeForRecipient(entrantId).collect { notifications ->
                val pending = pendingPushes(notifications, history.shownIds(), since)
                if (pending.isEmpty()) return@collect
                // check the latest setting, in case it changed after the notice was saved
                val enabled = try {
                    entrantRepository.getEntrantsByIds(listOf(entrantId))
                        .firstOrNull()?.notificationEnabled ?: true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    true
                }
                if (enabled) pending.forEach { PushNotifier.show(context, it) }
                // skipped ones are marked too, so turning notifications back on
                // does not pop up old ones
                history.markShown(pending.map { it.id })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // offline or not permitted; notifications still appear in Alerts later
        }
    }
}
