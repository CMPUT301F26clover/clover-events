package com.example.camp_serve

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.camp_serve.data.DeviceId
import com.example.camp_serve.data.FirestoreOwnerRepo
import com.example.camp_serve.service.SharedProfileSaver
import com.example.camp_serve.data.FirestoreEntrantRepo
import com.example.camp_serve.data.FirestoreCampsiteRepo
import com.example.camp_serve.model.UserRole
import com.example.camp_serve.service.CampsiteQrCode
import com.example.camp_serve.service.PushNotifier
import com.example.camp_serve.ui.PromptScreen
import com.example.camp_serve.ui.admin.AdminApp
import com.example.camp_serve.ui.entrant.EntrantApp
import com.example.camp_serve.ui.entrant.alerts.PushNotificationListener
import com.example.camp_serve.ui.owner.OwnerApp
import com.example.camp_serve.ui.theme.CampserveTheme
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** Hosts role selection and opens the appropriate app for this device. */
class MainActivity : ComponentActivity() {
    private var scannedCampsiteId by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CampsiteQrCode.campsiteIdFrom(intent.data?.toString())?.let { scannedCampsiteId = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pendingCampsiteId", scannedCampsiteId)
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val deviceId = DeviceId(this).get()
        scannedCampsiteId = if (savedInstanceState != null) {
            savedInstanceState.getString("pendingCampsiteId")
        } else {
            CampsiteQrCode.campsiteIdFrom(intent?.data?.toString())
        }
        // set if the app was opened by tapping a device notification
        val openAlerts = intent?.getBooleanExtra(PushNotifier.EXTRA_OPEN_ALERTS, false) == true

        setContent {
            CampserveTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    var userRoles by remember { mutableStateOf<Set<UserRole>?>(null) }
                    var selectedRole by remember { mutableStateOf<UserRole?>(null) }
                    var entrantRemoved by remember { mutableStateOf(false) }
                    val entrantRepository = remember(deviceId) { FirestoreEntrantRepo(deviceId) }
                    val ownerRepository = remember(deviceId) { FirestoreOwnerRepo(deviceId) }
                    val sharedProfileSaver = remember(entrantRepository, ownerRepository) {
                        SharedProfileSaver(entrantRepository, ownerRepository)
                    }

                    // device notifications for this entrant, whichever view is open
                    PushNotificationListener(deviceId)

                    LaunchedEffect(deviceId) {
                        val userDoc = try {
                            FirebaseFirestore.getInstance().collection("users").document(deviceId).get().await()
                        } catch (_: Exception) {
                            null
                        }
                        entrantRemoved = userDoc != null && userDoc.exists() && UserRole.isEntrantRemoved(userDoc)
                        val roles = UserRole.determineUserRoles(deviceId)
                        userRoles = roles
                        if ((scannedCampsiteId != null || openAlerts) && UserRole.ENTRANT in roles) {
                            selectedRole = UserRole.ENTRANT
                        } else if (roles.size == 1) {
                            selectedRole = roles.first()
                        }
                    }

                    LaunchedEffect(scannedCampsiteId, userRoles) {
                        if (scannedCampsiteId != null && UserRole.ENTRANT in (userRoles ?: emptySet())) {
                            selectedRole = UserRole.ENTRANT
                        }
                    }

                    Box(modifier = Modifier.padding(innerPadding)) {
                        val roles = userRoles
                        when {
                            // Loading state while checking roles from Firestore
                            roles == null -> CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center)
                            )
                            // Role selected or auto-assigned
                            selectedRole != null -> when (selectedRole!!) {
                                UserRole.ADMIN -> AdminApp(
                                    onSwitchRoles = if (roles.size > 1) ({ selectedRole = null }) else null
                                )
                                UserRole.CAMPSITEOWNER -> {
                                    // makes sure this owner has a profile, so other owners
                                    // can find them when inviting owners to a shared lottery
                                    LaunchedEffect(deviceId) {
                                        try {
                                            ownerRepository.getOwner()
                                        } catch (e: kotlinx.coroutines.CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            // the profile is created next time instead
                                        }
                                    }
                                    OwnerApp(
                                        ownerId = deviceId,
                                        ownerRepository = ownerRepository,
                                        sharedProfileSaver = if (UserRole.ENTRANT in roles) sharedProfileSaver else null,
                                        onSwitchRoles = if (roles.size > 1) ({ selectedRole = null }) else null
                                    )
                                }
                                UserRole.ENTRANT -> EntrantApp(
                                    entrantRepository = entrantRepository,
                                    sharedProfileSaver = if (UserRole.CAMPSITEOWNER in roles) sharedProfileSaver else null,
                                    campsiteRepository = remember { FirestoreCampsiteRepo() },
                                    startCampsiteId = scannedCampsiteId,
                                    onScannedCampsiteOpened = { scannedCampsiteId = null },
                                    openAlerts = openAlerts,
                                    onSwitchRoles = if (roles.size > 1) ({ selectedRole = null }) else null
                                )
                            }
                            // User has multiple roles: prompt user to pick one
                            roles.size > 1 -> PromptScreen(
                                availableRoles = roles,
                                onRoleSelected = { chosen ->
                                    selectedRole = chosen
                                }
                            )
                            // Removed entrant with no remaining active role
                            entrantRemoved && roles.isEmpty() -> Text(
                                text = "This entrant account has been removed.",
                                modifier = Modifier.align(Alignment.Center)
                            )
                            // Default fallback when entrant was not removed
                            !entrantRemoved -> EntrantApp(
                                entrantRepository = remember { FirestoreEntrantRepo(deviceId) },
                                campsiteRepository = remember { FirestoreCampsiteRepo() },
                                startCampsiteId = scannedCampsiteId,
                                onScannedCampsiteOpened = { scannedCampsiteId = null },
                                openAlerts = openAlerts
                            )
                        }
                    }
                }
            }
        }
    }
}