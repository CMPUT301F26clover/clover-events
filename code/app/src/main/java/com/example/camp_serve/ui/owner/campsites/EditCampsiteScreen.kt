package com.example.camp_serve.ui.owner.campsites

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.data.TempCampsiteRepo
import com.example.camp_serve.model.Campsite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.example.camp_serve.service.CampsiteImageUpload
import com.example.camp_serve.service.FirebaseCampsiteImageUpload
import com.example.camp_serve.service.updateCampsiteImage
import com.example.camp_serve.ui.campsites.CampsitePhoto

/*
 * EditCampsiteScreen.kt
 * Lets an owner change the details of one of their campsites (US 02.01.03, US 02.01.02).
 * Uses the same checks as the register form (CampsiteValidation.kt).
 */

/**
 * Form filled in with a campsite's current details so the owner can change them.
 * Coordinates can be entered directly or selected on the map and are validated before saving.
 *
 * @param repository where the campsite is loaded from and saved to
 * @param campsiteId id of the campsite being edited
 * @param modifier layout modifier for the form
 * @param onSaved called after the changes are saved
 * @param onCancel called when the owner leaves without saving
 * @param imageUpload uploads a replacement image
 */
@Composable
fun EditCampsiteScreen(
    repository: CampsiteRepository,
    campsiteId: String,
    modifier: Modifier = Modifier,
    onSaved: () -> Unit = {},
    onCancel: () -> Unit = {},
    imageUpload: CampsiteImageUpload = remember { FirebaseCampsiteImageUpload() }
) {
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var original by remember { mutableStateOf<Campsite?>(null) }

    // what's in each box
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var latitude by remember { mutableStateOf("") }
    var longitude by remember { mutableStateOf("") }
    var showMap by remember { mutableStateOf(false) }
    var selectedImage by remember { mutableStateOf<String?>(null) }
    var removeImage by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selectedImage = uri.toString()
            removeImage = false
        }
    }
    var description by remember { mutableStateOf("") }
    var occupancy by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var rules by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var availableDates by remember { mutableStateOf<List<String>>(emptyList()) }
    var rangeStart by remember { mutableStateOf("") }
    var rangeEnd by remember { mutableStateOf("") }

    // error message to show, empty means no error
    var error by remember { mutableStateOf("") }

    // load the campsite and fill the boxes with its current details
    LaunchedEffect(campsiteId) {
        val campsite = repository.getCampsite(campsiteId)
        if (campsite != null) {
            original = campsite
            name = campsite.name
            availableDates = campsite.availableDates
            location = campsite.location
            latitude = campsite.latitude.toString()
            longitude = campsite.longitude.toString()
            description = campsite.description
            occupancy = campsite.maxOccupancy.toString()
            price = campsite.price.toString()
            rules = campsite.rules
            // turn the list back into "lake, fire pit" for the box
            tags = campsite.tags.joinToString(", ")
        }
        loading = false
    }

    if (showMap) {
        CampsiteLocationPicker(
            latitude = latitude.toDoubleOrNull(),
            longitude = longitude.toDoubleOrNull(),
            onDismiss = { showMap = false },
            onSelect = { lat, lon ->
                latitude = lat.toString()
                longitude = lon.toString()
                showMap = false
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "Edit Campsite",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )

        if (loading) {
            CircularProgressIndicator()
        } else if (original == null) {
            Text("Campsite not found.")
        } else {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name *") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Location *") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(onClick = { showMap = true }) {
                Text("Choose location on map")
            }

            OutlinedTextField(
                value = latitude,
                onValueChange = { latitude = it },
                label = { Text("Latitude * (-90 to 90)") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = longitude,
                onValueChange = { longitude = it },
                label = { Text("Longitude * (-180 to 180)") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description and amenities") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = occupancy,
                onValueChange = { occupancy = it },
                label = { Text("Max occupancy *") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = price,
                onValueChange = { price = it },
                label = { Text("Price per night *") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = rules,
                onValueChange = { rules = it },
                label = { Text("Rules and cancellation policy") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = tags,
                onValueChange = { tags = it },
                label = { Text("Tags (comma separated, e.g. lake, pet friendly)") },
                modifier = Modifier.fillMaxWidth()
            )

            AvailableDatesEditor(
                dates = availableDates, onDatesChange = { availableDates = it },
                start = rangeStart, onStartChange = { rangeStart = it },
                end = rangeEnd, onEndChange = { rangeEnd = it }, enabled = !saving
            )

            val imageToShow = selectedImage ?: original!!.imageUrl.takeUnless { removeImage }
            if (!imageToShow.isNullOrBlank()) {
                CampsitePhoto(imageToShow, modifier = Modifier.fillMaxWidth().height(180.dp))
            }
            Button(onClick = { imagePicker.launch("image/*") }, enabled = !saving) {
                Text(if (imageToShow.isNullOrBlank()) "Select image" else "Change image")
            }
            if (!imageToShow.isNullOrBlank()) {
                Button(onClick = {
                    selectedImage = null
                    removeImage = true
                }, enabled = !saving) { Text("Remove image") }
            }

            // show the error message if there is one
            if (error != "") {
                Text(text = error, color = MaterialTheme.colorScheme.error)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row {
                // cancel leaves without saving, so the campsite stays the same
                Button(onClick = onCancel, enabled = !saving) {
                    Text("Cancel")
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(enabled = !saving, onClick = {
                    if (!isValidText(name)) {
                        error = "Name is required"
                    } else if (!isValidText(location)) {
                        error = "Location is required"
                    } else if (!isValidLatitude(latitude)) {
                        error = "Latitude must be a number between -90 and 90"
                    } else if (!isValidLongitude(longitude)) {
                        error = "Longitude must be a number between -180 and 180"
                    } else if (rangeStart.isNotEmpty() || rangeEnd.isNotEmpty()) {
                        error = "Add the selected date range before saving."
                    } else if (!isValidOccupancy(occupancy)) {
                        error = "Max occupancy must be a whole number, at least 1"
                    } else if (!isValidPrice(price)) {
                        error = "Price must be a number, like 65 or 49.99"
                    } else {
                        error = ""
                        // keep the same id and owner, only change the edited details
                        val updated = original!!.copy(
                            name = name.trim(),
                            location = location.trim(),
                            latitude = latitude.trim().toDouble(),
                            longitude = longitude.trim().toDouble(),
                            description = description.trim(),
                            maxOccupancy = occupancy.trim().toInt(),
                            price = price.trim().toDouble(),
                            rules = rules.trim(),
                            tags = parseTags(tags),
                            availableDates = availableDates
                        )
                        saving = true
                        scope.launch {
                            try {
                                updateCampsiteImage(updated, selectedImage, removeImage, repository, imageUpload)
                                onSaved()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                error = "Could not save campsite or upload image. Please try again."
                            } finally {
                                saving = false
                            }
                        }
                    }
                }) {
                    Text("Save changes")
                }
            }
        }
    }
}

/** Preview of [EditCampsiteScreen] for Android Studio's design view. */
@Preview(showBackground = true)
@Composable
fun EditCampsiteScreenPreview() {
    EditCampsiteScreen(repository = TempCampsiteRepo(), campsiteId = "camp-01")
}