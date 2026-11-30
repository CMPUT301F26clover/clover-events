// Displays and edits the campsite owner's profile through an owner repository.
package com.example.camp_serve.ui.owner.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.camp_serve.R
import com.example.camp_serve.data.OwnerRepository
import com.example.camp_serve.service.SharedProfileSaver
import kotlinx.coroutines.CancellationException
import com.example.camp_serve.model.Owner
import com.example.camp_serve.ui.entrant.profile.isValidEmail
import com.example.camp_serve.ui.entrant.profile.isValidPhone
import kotlinx.coroutines.launch

/**
 * Shows the campsite owner's profile and lets them edit their name, email and phone.
 *
 * @param repository where the owner's profile is loaded from and saved to
 * @param modifier layout modifier for the screen
 */
@Composable
fun OwnerProfileScreen(repository: OwnerRepository, modifier: Modifier = Modifier, sharedProfileSaver: SharedProfileSaver? = null) {
    val scope = rememberCoroutineScope()
    var owner by remember { mutableStateOf<Owner?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    LaunchedEffect(repository) {
        try { owner = repository.getOwner() }
        catch (e: Exception) { error = "Could not load your profile. Check your connection." }
        loading = false
    }
    if (loading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else if (owner == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(error ?: "Profile unavailable") }
    } else {
        Column(
            modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (editing) {
                Text("Edit Profile", style = MaterialTheme.typography.headlineMedium)
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Button(
                    enabled = !saving && name.isNotBlank() && isValidEmail(email) && isValidPhone(phone),
                    onClick = {
                        val updated = owner!!.copy(name = name.trim(), email = email.trim(), phone = phone.trim())
                        saving = true
                        scope.launch {
                            try {
                                if (sharedProfileSaver != null) sharedProfileSaver.saveOwner(updated)
                                else repository.updateOwner(updated)
                                owner = updated
                                editing = false
                                error = null
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = if (sharedProfileSaver != null) "Could not update both profiles. One may have been saved; please try again." else "Could not save. Check your connection and try again."
                            } finally { saving = false }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save changes") }
                TextButton(onClick = { editing = false; error = null }, enabled = !saving) { Text("Cancel") }
            } else {
                Image(painterResource(R.drawable.blank_profile_picture), contentDescription = "Profile picture",
                    contentScale = ContentScale.Crop, modifier = Modifier.size(120.dp).clip(CircleShape))
                Text(owner!!.name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary)
                Text("Signed in with this device", style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Name: ${owner!!.name}")
                    Text("Email: ${owner!!.email}")
                    Text("Phone number: ${owner!!.phone.ifBlank { "Not provided" }}")
                    HorizontalDivider()
                    Button(onClick = {
                        name = owner!!.name; email = owner!!.email; phone = owner!!.phone
                        editing = true
                    }) { Text("Edit") }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
