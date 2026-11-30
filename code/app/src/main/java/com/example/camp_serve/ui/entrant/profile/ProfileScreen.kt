// Displays and edits the entrant profile.
package com.example.camp_serve.ui.entrant.profile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.camp_serve.R
import com.example.camp_serve.data.EntrantRepository
import com.example.camp_serve.service.CampsiteImageStorage
import com.example.camp_serve.service.FirebaseCampsiteImageStorage
import com.example.camp_serve.service.FirebaseProfileImageUpload
import com.example.camp_serve.service.ProfileImageUpload
import com.example.camp_serve.service.SharedProfileSaver
import com.example.camp_serve.service.updateProfileImage
import com.example.camp_serve.ui.campsites.CampsitePhoto
import com.example.camp_serve.model.Entrant
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction

/**
 * Entrant profile screen. Shows the profile first (name, email, phone).
 * "Edit" switches to a form for changing name, email and phone (US 01.07.03).
 * "Delete Profile" asks for confirmation, then deletes the profile (US 01.08.01).
 * The profile picture can be added, changed or removed, each after a confirmation
 * prompt (US 01.08.02). "App policy and guidelines" opens the policy screen and
 * "< Back" returns to the profile (US 01.11.01).
 * Outstanding issues: deleting a profile does not navigate away from the deletion
 * message.
 *
 * @param repository where the profile is loaded from and saved to
 * @param onProfileDeleted called after the profile has been deleted
 * @param sharedProfileSaver saves name, email and phone to both the entrant and owner
 *     profiles; null saves only the entrant
 * @param imageUpload uploads a new profile picture to Firebase Storage
 * @param imageStorage downloads and deletes profile pictures in Firebase Storage
 */
@Composable
fun ProfileScreen (
    repository: EntrantRepository,
    modifier: Modifier = Modifier,
    onProfileDeleted : () -> Unit = {},
    sharedProfileSaver: SharedProfileSaver? = null,
    imageUpload: ProfileImageUpload = remember { FirebaseProfileImageUpload() },
    imageStorage: CampsiteImageStorage = remember { FirebaseCampsiteImageStorage() }
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var editing by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf(Entrant()) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveTakingLong by remember { mutableStateOf(false) }
    var showPolicy by remember { mutableStateOf(false) }
    // content URI of a newly picked picture, waiting for the entrant to confirm the upload
    var pendingPhoto by remember { mutableStateOf<String?>(null) }
    var showRemovePhotoDialog by remember { mutableStateOf(false) }
    var photoBusy by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingPhoto = uri.toString()
    }

    LaunchedEffect(saving) {
        saveTakingLong = false
        if (saving) {
            delay(8_000)
            saveTakingLong = true
        }
    }

    LaunchedEffect(Unit) {
        try {
            current = repository.getEntrant()
        } catch (e: Exception) {
            status = "Could not load your profile. Check your connection."
        }
        loading = false
    }

    if (loading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (deleted) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Your profile has been deleted.\n You have been signed out.")
        }
    } else if (showPolicy) {
        // the system back button also returns to the profile
        BackHandler { showPolicy = false }
        AppPolicyScreen(onBack = { showPolicy = false }, modifier = modifier)
    } else if (editing) {
        // if in editing mode

        val nameOk = name.isNotBlank()
        val emailOk = isValidEmail(email)
        val phoneOk = isValidPhone(phone)

        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Edit Profile",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )

            OutlinedTextField(
                value = name,
                enabled = !saving,
                onValueChange = { name = it; status = null; saveError = null },
                label = { Text("Name") },
                isError = !nameOk,
                supportingText = { if (!nameOk) Text("Name can't be empty") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = email,
                enabled = !saving,
                onValueChange = { email = it; status = null; saveError = null },
                label = { Text("Email") },
                isError = !emailOk,
                supportingText = { if (!emailOk) Text("Enter a valid email, like name@example.com") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = phone,
                enabled = !saving,
                onValueChange = { phone = it; status = null; saveError = null },
                label = { Text("Phone (optional)") },
                isError = !phoneOk,
                supportingText = { if (!phoneOk) Text("Use 10 to 15 digits; only + - ( ) and spaces allowed") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (!saving && nameOk && emailOk && phoneOk) showSaveDialog = true
                    }
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = { showSaveDialog = true },
                enabled = !saving && nameOk && emailOk && phoneOk,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (saving) "Saving…" else "Save changes")
            }

            if (saving) {
                Text(if (saveTakingLong) "Still waiting to save. Check your internet connection; changes may sync when connectivity returns." else "Saving your profile…")
            }

            saveError?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }

            TextButton(
                onClick = { editing = false },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Cancel")
            }

            if (showSaveDialog) {
                AlertDialog(
                    onDismissRequest = { showSaveDialog = false },
                    title = { Text("Save changes?") },
                    text = { Text("Your profile will be updated with the new information.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showSaveDialog = false
                            saving = true
                            saveError = null
                            scope.launch {
                                try {
                                    val updated = current.copy(
                                        name = name.trim(),
                                        email = email.trim(),
                                        phone = phone.trim()
                                    )
                                    if (sharedProfileSaver != null) sharedProfileSaver.saveEntrant(updated)
                                    else repository.updateEntrant(updated)
                                    current = updated
                                    status = "Profile saved successfully"
                                    editing = false
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    saveError = if (sharedProfileSaver != null) "Could not update both profiles. One may have been saved; please try again." else "Could not save. Check your connection and try again."
                                } finally {
                                    saving = false
                                }
                            }
                        }) {
                            Text("Confirm")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            // discard the edits and keep the original information
                            showSaveDialog = false
                            editing = false
                            status = null
                        }) {
                            Text("Discard changes")
                        }
                    }
                )
            }
        }
    } else {
        // if viewing

        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProfilePhoto(
                imageUrl = current.imageUrl,
                storage = imageStorage,
                modifier = Modifier
                    .size(120.dp)
                    .clip(CircleShape)
            )

            // add / change / remove the profile picture (US 01.08.02)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { photoPicker.launch("image/*") },
                    enabled = !photoBusy
                ) {
                    Text(if (current.imageUrl.isBlank()) "Add photo" else "Change photo")
                }
                if (current.imageUrl.isNotBlank()) {
                    TextButton(
                        onClick = { showRemovePhotoDialog = true },
                        enabled = !photoBusy
                    ) {
                        Text("Remove photo", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (photoBusy) {
                Text("Updating your picture…")
            }

            Text(
                text = current.name,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )

            Text(
                text = "Signed in with this device",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DetailRow("Name", current.name)
                DetailRow("Email", current.email)
                DetailRow("Phone number", current.phone.ifBlank { "Not provided" })
                HorizontalDivider()

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        onClick = {
                            name = current.name
                            email = current.email
                            phone = current.phone
                            status = null
                            saveError= null
                            editing = true
                        }
                    ) {
                        Text("Edit")
                    }
                }
                status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

                HorizontalDivider()

                // notification opt-out
                NotificationSetting(
                    entrant = current,
                    repository = repository,
                    onSaved = { current = it }
                )

                HorizontalDivider()

                TextButton(onClick = { showDeleteDialog = true }) {
                    Text("Delete Profile", color = MaterialTheme.colorScheme.error)
                }

                // US 01.11.01
                TextButton(onClick = { showPolicy = true }) {
                    Text("App policy and guidelines >>")
                }
            }

            if (showDeleteDialog) {
                AlertDialog(
                    onDismissRequest = { showDeleteDialog = false },
                    title = { Text("Delete profile?") },
                    text = { Text("This permanently deletes your profile. It cannot be undone.") },
                    confirmButton = {
                        TextButton(onClick = {
                            scope.launch {
                                // the picture is deleted too, but a failure here must not block the delete
                                if (current.imageUrl.isNotBlank()) {
                                    try {
                                        imageStorage.delete(current.imageUrl)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        // leave the file; the profile is still deleted
                                    }
                                }
                                repository.deleteEntrant(current.id)
                                showDeleteDialog = false
                                deleted = true
                                onProfileDeleted()
                            }
                        }) {
                            Text("Delete")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeleteDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            // confirm before uploading the picture that was just picked
            val picked = pendingPhoto
            if (picked != null) {
                AlertDialog(
                    onDismissRequest = { pendingPhoto = null },
                    title = { Text("Use this photo?") },
                    text = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CampsitePhoto(
                                source = picked,
                                modifier = Modifier.size(120.dp).clip(CircleShape)
                            )
                            Text("This will be your new profile picture.")
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            pendingPhoto = null
                            photoBusy = true
                            status = null
                            scope.launch {
                                try {
                                    current = updateProfileImage(
                                        current, picked, false, repository, imageUpload, imageStorage
                                    )
                                    status = "Profile picture updated"
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    status = "Could not update your picture. Check your connection and try again."
                                } finally {
                                    photoBusy = false
                                }
                            }
                        }) {
                            Text("Upload")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingPhoto = null }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            // confirm before removing the picture
            if (showRemovePhotoDialog) {
                AlertDialog(
                    onDismissRequest = { showRemovePhotoDialog = false },
                    title = { Text("Remove profile picture?") },
                    text = { Text("Your picture will go back to the default profile picture.") },
                    confirmButton = {
                        TextButton(onClick = {
                            showRemovePhotoDialog = false
                            photoBusy = true
                            status = null
                            scope.launch {
                                try {
                                    current = updateProfileImage(
                                        current, null, true, repository, imageUpload, imageStorage
                                    )
                                    status = "Profile picture removed"
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    status = "Could not remove your picture. Check your connection and try again."
                                } finally {
                                    photoBusy = false
                                }
                            }
                        }) {
                            Text("Yes, remove")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showRemovePhotoDialog = false }) {
                            Text("Keep it")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row {
        Text(
            text = "$label: ",
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(text = value)
    }
}