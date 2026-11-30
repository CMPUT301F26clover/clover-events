// Hosts the entrant navigation and screens.
package com.example.camp_serve.ui.entrant

import android.net.Uri
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.camp_serve.data.AlertRepository
import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.data.DeviceId
import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.service.SharedProfileSaver
import com.example.camp_serve.data.FirestoreReservationRecordRepo
import com.example.camp_serve.data.FirestoreReviewRepo
import com.example.camp_serve.data.LotteryRepository
import com.example.camp_serve.data.FirestoreOwnerRepo
import com.example.camp_serve.data.NotificationAlertRepo
import com.example.camp_serve.data.OwnerRepository
import com.example.camp_serve.data.ReservationRecordRepository
import com.example.camp_serve.data.ReviewRepository
import com.example.camp_serve.data.TempCampsiteRepo
import com.example.camp_serve.data.TempEntrantRepo
import com.example.camp_serve.ui.entrant.alerts.AlertsRoute
import com.example.camp_serve.ui.entrant.campsites.CampsiteDetailScreen
import com.example.camp_serve.ui.entrant.campsites.CampsitesScreen
import com.example.camp_serve.ui.entrant.campsites.ScanCampsiteScreen
import com.example.camp_serve.ui.entrant.profile.ProfileScreen
import com.example.camp_serve.ui.entrant.reservations.MyReservationsScreen
import com.example.camp_serve.ui.entrant.reservations.ReservationConfirmationScreen
import com.example.camp_serve.ui.entrant.reviews.ReviewScreen
import kotlin.String
import com.example.camp_serve.data.WinsRepository
import com.example.camp_serve.data.FirestoreWinsRepo
import com.example.camp_serve.ui.entrant.wins.MyWinsScreen
import com.example.camp_serve.ui.entrant.reserve.ReserveRoute
import com.example.camp_serve.service.NotificationService
import com.example.camp_serve.service.ReservationNotices


import com.example.camp_serve.ui.entrant.messages.ChatScreen
import com.example.camp_serve.data.FirestoreMessageLogRepo
import com.example.camp_serve.data.FirestoreMessageRepo
import com.example.camp_serve.data.MessageLogRepository
import com.example.camp_serve.data.MessageRepository
import com.example.camp_serve.model.ROLE_ENTRANT

/**
 * Top-level entrant navigation container with a bottom bar for the main destinations.
 *
 * @param modifier modifier applied to the entrant scaffold
 * @param campsiteRepository repository for fetching campsite data
 * @param entrantRepository repository for managing entrant profile data
 * @param lotteryRepository lottery storage; null uses the app's default Firestore database
 * @param reservationRepository where the entrant's reservations are loaded from; by default
 *   cancelling one also sends the entrant a cancellation notification
 * @param winsRepository the entrant's lottery wins, reserved or declined from My Wins
 * @param ownerRepository looks up campsite owners' names for the campsite details screen
 * @param reviewRepository where the entrant's ratings and reviews are saved
 * @param startCampsiteId id of a campsite to open right away, e.g. from a scanned QR code
 * @param alertRepository the entrant's notifications (US 01.03.01); null uses Firestore
 * @param openAlerts open the Alerts screen right away, e.g. from a tapped device notification
 * @param onScannedCampsiteOpened called after navigation handles the scanned campsite ID
 * @param messageRepository where chat messages are loaded from and sent to (US 01.14.01)
 * @param messageLogRepository where owner messages are logged for admins
 */
@Composable
fun EntrantApp(
    modifier: Modifier = Modifier,
    campsiteRepository: CampsiteRepository = remember { TempCampsiteRepo() },
    entrantRepository: EntrantRepository = remember { TempEntrantRepo() },
    lotteryRepository: LotteryRepository? = null,
    reservationRepository: ReservationRecordRepository = remember {
        ReservationNotices(FirestoreReservationRecordRepo())
    },
    reviewRepository: ReviewRepository = remember { FirestoreReviewRepo() },
    startCampsiteId: String? = null,
    alertRepository: AlertRepository? = null,


    winsRepository: WinsRepository = remember { FirestoreWinsRepo() },
    // only getOwnerById is used here, which doesn't depend on the repo's own owner id
    ownerRepository: OwnerRepository = remember { FirestoreOwnerRepo("owner-lookup") },

    openAlerts: Boolean = false,
    onScannedCampsiteOpened: () -> Unit = {},
    messageRepository: MessageRepository = remember { FirestoreMessageRepo() },
    messageLogRepository: MessageLogRepository = remember { FirestoreMessageLogRepo() },
    onSwitchRoles: (() -> Unit)? = null,
    sharedProfileSaver: SharedProfileSaver? = null

) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()

    // this device's id, so we know whose reservations to load
    val context = LocalContext.current
    val entrantId = remember { DeviceId(context).get() }

    // this entrant's notifications, saved in Firestore (US 01.03.01)
    val alerts = alertRepository ?: remember(entrantId) { NotificationAlertRepo(entrantId) }

    // sends the reservation confirmation; Firestore is only used once something is sent
    val reservationNotices = remember { NotificationService() }

    LaunchedEffect(startCampsiteId) {
        if (startCampsiteId != null) {
            navController.navigate("campsite_detail/${Uri.encode(startCampsiteId)}")
            onScannedCampsiteOpened()
        }
    }


    // open Alerts once when the app was opened from a device notification
    var openedAlerts by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openAlerts) {
        if (openAlerts && !openedAlerts) {
            openedAlerts = true
            navController.navigate("alerts")

        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (backStackEntry?.destination?.route == "profile" && onSwitchRoles != null) {
                TextButton(onClick = onSwitchRoles) { Text("Switch roles") }
            }
        },
        bottomBar = { BottomNavBar(navController) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "campsites",
            modifier = Modifier.padding(innerPadding)
        ) {
            // 1. Campsites List Screen
            composable("campsites") {
                CampsitesScreen(
                    navController = navController,
                    repository = campsiteRepository
                )
            }

            composable("scan_campsite") {
                ScanCampsiteScreen(
                    repository = campsiteRepository,
                    onBack = { navController.popBackStack() },
                    onCampsiteFound = { id ->
                        navController.navigate("campsite_detail/${Uri.encode(id)}") {
                            popUpTo("scan_campsite") { inclusive = true }
                        }
                    }
                )
            }

            // 2. Campsite Detail Screen
            composable("campsite_detail/{campsiteId}") { backStackEntry ->
                val campsiteId = backStackEntry.arguments?.getString("campsiteId") ?: ""
                CampsiteDetailScreen(
                    campsiteId = campsiteId,
                    navController = navController,
                    repository = campsiteRepository,
                    lotteryRepository = lotteryRepository,
                    reviewRepository = reviewRepository,
                    ownerRepository = ownerRepository
                )
            }

            // 3. Profile Screen
            composable("profile") {
                ProfileScreen(
                    repository = entrantRepository,
                    sharedProfileSaver = sharedProfileSaver
                )
            }

            // 4. My Reservations Screen (US 01.06.01, US 01.06.02)
            // tapping a past reservation opens the rating and review screen,
            // "View confirmation" opens the confirmation screen,
            // "Message owner" opens the chat (US 01.14.01)
            composable("my_reservations") {
                MyReservationsScreen(
                    repository = reservationRepository,
                    entrantId = entrantId,
                    onReservationClick = { reservation ->
                        navController.navigate("review/" + reservation.id)
                    },
                    onConfirmationClick = { reservation ->
                        navController.navigate("confirmation/" + reservation.id)
                    },
                    onMessageClick = { reservation ->
                        navController.navigate("messages/" + reservation.id)
                    }
                )
            }

            // 5. Rate and Review Screen (US 01.13.01, US 01.13.02)
            composable("review/{reservationId}") { backStackEntry ->
                val reservationId = backStackEntry.arguments?.getString("reservationId") ?: ""
                ReviewScreen(
                    reservationId = reservationId,
                    reservationRepository = reservationRepository,
                    reviewRepository = reviewRepository,
                    campsiteRepository = campsiteRepository,
                    onDone = { navController.popBackStack() }
                )
            }

            // Alerts: the entrant's notifications (US 01.03.01)
            composable("alerts") {
                AlertsRoute(
                    alertRepository = alerts,
                    entrantRepository = entrantRepository
                )
            }

            // 6. Reservation Confirmation Screen (US 01.05.01)
            composable("confirmation/{reservationId}") { backStackEntry ->
                val reservationId = backStackEntry.arguments?.getString("reservationId") ?: ""
                ReservationConfirmationScreen(
                    repository = reservationRepository,
                    reservationId = reservationId,
                    onBackClick = { navController.popBackStack() }
                )
            }

            // 7. Chat with the campsite owner (US 01.14.01)
            composable("messages/{reservationId}") { backStackEntry ->
                val reservationId = backStackEntry.arguments?.getString("reservationId") ?: ""
                ChatScreen(
                    reservationId = reservationId,
                    viewerRole = ROLE_ENTRANT,
                    viewerId = entrantId,
                    reservationRepository = reservationRepository,
                    messageRepository = messageRepository,
                    messageLogRepository = messageLogRepository,
                    onBack = { navController.popBackStack() }
                )
            }


            // 7. My Wins: one card per win, reserved or declined from here
            composable("my_wins") {
                MyWinsScreen(
                    repository = winsRepository,
                    entrantId = entrantId,
                    onReserveClick = { lotteryId ->
                        navController.navigate("reserve/${Uri.encode(lotteryId)}")
                    }
                )
            }

            // 8. Reserve: choose a campsite and nights, then reserve or decline the win.
            // Reserving opens the confirmation; it then shows under Reservations.
            composable("reserve/{lotteryId}") { backStackEntry ->
                val lotteryId = backStackEntry.arguments?.getString("lotteryId") ?: ""
                ReserveRoute(
                    winsRepository = winsRepository,
                    lotteryId = lotteryId,
                    entrantId = entrantId,
                    entrantRepository = entrantRepository,
                    notificationService = reservationNotices,
                    onReserved = { reservation ->
                        navController.navigate("confirmation/" + reservation.id) {
                            popUpTo("my_wins")
                        }
                    },
                    onDeclined = { navController.popBackStack() },
                    onBack = { navController.popBackStack() }
                )
            }
        }


    }
}
