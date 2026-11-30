// Displays campsite ratings and reviews with removal controls for administrators (US 03.09.01, US 03.10.01).
package com.example.camp_serve.ui.admin.campsites

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.camp_serve.model.Review

/**
 * Admin screen showing all ratings and reviews for a specific campsite with a Remove option for each.
 */
@Composable
fun CampsiteReviewsScreen(
    navController: NavController,
    campsiteId: String,
    vm: AdminReviewsViewModel = viewModel(
        key = "reviews_$campsiteId",
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AdminReviewsViewModel(campsiteId = campsiteId) as T
            }
        }
    )
) {
    CampsiteReviewsContent(
        campsiteTitle = vm.campsiteName.ifBlank { campsiteId },
        reviews = vm.reviews,
        isLoading = vm.isLoading,
        isRemoving = vm.isRemoving,
        error = vm.error,
        message = vm.message,
        onBack = { navController.popBackStack() },
        onMessageShown = { vm.messageShown() },
        onRemove = { vm.remove(it) }
    )
}

@Composable
private fun CampsiteReviewsContent(
    campsiteTitle: String,
    reviews: List<Review>,
    isLoading: Boolean,
    isRemoving: Boolean,
    error: String?,
    message: String?,
    onBack: () -> Unit,
    onMessageShown: () -> Unit,
    onRemove: (Review) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onMessageShown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.padding(start = 8.dp, top = 8.dp)
            ) {
                Text("< Back to Campsites")
            }

            Text(
                text = "Ratings & Reviews: $campsiteTitle",
                fontSize = 24.sp,
                modifier = Modifier.padding(horizontal = 16.dp),
                color = Color(0xFF715CAA)
            )

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn {
                when {
                    isLoading -> item {
                        Text("Loading ratings and reviews...", modifier = Modifier.padding(16.dp))
                    }
                    error != null -> item {
                        Text("Couldn't load ratings and reviews: $error", modifier = Modifier.padding(16.dp))
                    }
                    reviews.isEmpty() -> item {
                        Text("No ratings or reviews for this campsite.", modifier = Modifier.padding(16.dp))
                    }
                    else -> items(reviews, key = { it.id }) { review ->
                        ReviewRow(
                            review = review,
                            removeEnabled = !isRemoving,
                            onRemove = { onRemove(review) }
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun ReviewRow(
    review: Review,
    removeEnabled: Boolean,
    onRemove: () -> Unit
) {
    var removeAlert by remember { mutableStateOf(false) }

    val campsiteDisplay = review.campsiteName.ifBlank { review.campsiteId }
    val authorDisplay = review.entrantName.ifBlank { review.entrantId }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFEF7FF))
            .border(1.dp, Color(0xFF000000))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text("Campsite: $campsiteDisplay", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("Author: $authorDisplay", fontSize = 13.sp)
            Text("Rating: ${review.rating} / 5 stars", fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(4.dp))
            if (review.text.isNotBlank()) {
                Text("Review: ${review.text}", fontSize = 13.sp)
            } else {
                Text(
                    text = "No written review provided.",
                    fontSize = 12.sp,
                    fontStyle = FontStyle.Italic,
                    color = Color.Gray
                )
            }
        }

        Button(
            onClick = { removeAlert = true },
            enabled = removeEnabled
        ) {
            Text("Remove")
        }
    }

    if (removeAlert) {
        AlertDialog(
            onDismissRequest = { removeAlert = false },
            title = { Text("Remove this rating and review?") },
            text = { Text("This removes the rating and review from the campsite and updates its rating summary. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    removeAlert = false
                    onRemove()
                }) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { removeAlert = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}