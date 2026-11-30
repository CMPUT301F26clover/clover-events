// Displays details for a selected campsite.
package com.example.camp_serve.ui.entrant.campsites

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.example.camp_serve.data.CampsiteRepository
import com.example.camp_serve.data.LotteryRepository
import com.example.camp_serve.data.OwnerRepository
import kotlinx.coroutines.CancellationException
import com.example.camp_serve.data.TempCampsiteRepo
import com.example.camp_serve.model.Campsite
import com.example.camp_serve.data.ReviewRepository
import com.example.camp_serve.ui.entrant.reviews.CampsiteReviewsSection
import com.example.camp_serve.ui.campsites.CampsitePhoto
import com.example.camp_serve.ui.owner.campsites.formatAvailableDates

/**
 * Screen that displays detailed information for a selected campsite.
 *
 * @param campsiteId ID of the campsite to display
 * @param navController NavController for navigating back or to other screens
 * @param repository Data source for fetching campsite details (defaults to [TempCampsiteRepo])
 * @param lotteryRepository Lottery storage; null uses the app's default Firestore database
 * @param onBackClick Callback when the user taps the back button
 * @param reviewRepository Review storage; null hides the reviews section
 * @param ownerRepository Looks up the owner's name; when null or the owner has no name,
 *   "Campsite owner" is shown instead of their id
 */
@Composable
fun CampsiteDetailScreen(
    campsiteId: String,
    navController: NavController,
    repository: CampsiteRepository = remember { TempCampsiteRepo() },
    lotteryRepository: LotteryRepository? = null,
    reviewRepository: ReviewRepository? = null,
    onBackClick: () -> Unit = { navController.popBackStack() },
    ownerRepository: OwnerRepository? = null
) {
    var campsite by remember { mutableStateOf<Campsite?>(null) }
    var loading by remember { mutableStateOf(true) }
    var ownerName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(campsiteId) {
        campsite = repository.getCampsite(campsiteId)
        loading = false
    }

    // the owner's name from their profile, so entrants never see a raw id
    val ownerId = campsite?.ownerId.orEmpty()
    LaunchedEffect(ownerId, ownerRepository) {
        if (ownerId.isBlank() || ownerRepository == null) return@LaunchedEffect
        ownerName = try {
            ownerRepository.getOwnerById(ownerId)?.name?.trim()?.ifBlank { null }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // the fallback text is shown instead
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Top navigation bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, top = 8.dp, end = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBackClick) {
                Text(
                    text = "< Back",
                    color = Color(0xFF715CAA),
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = campsite?.name ?: "Campsite Details",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF715CAA),
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        // Detail content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            } else if (campsite == null) {
                Text(
                    text = "Campsite not found.",
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    color = Color.Gray,
                    fontSize = 18.sp
                )
            } else {
                val site = campsite!!

                if (site.imageUrl.isNotBlank()) {
                    CampsitePhoto(site.imageUrl, modifier = Modifier.fillMaxWidth().height(200.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Main Info Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF7FF)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = site.name,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF715CAA)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        key(site.id, site.ownerId, lotteryRepository) {
                            CampsiteLotterySection(
                                campsite = site,
                                repository = lotteryRepository
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Location: ${site.location.ifBlank { "N/A" }}",
                            fontSize = 16.sp
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "Maximum Occupancy: ${site.maxOccupancy} guests",
                            fontSize = 16.sp
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        if (site.price > 0) {
                            Text(
                                text = "Price: $${site.price} / night",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        val ratingText = if (site.rating > 0.0) "${site.rating} ⭐" else "no rating"
                        Text(
                            text = "Rating: $ratingText",
                            fontSize = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Description section
                if (site.description.isNotBlank()) {
                    Text(
                        text = "Description & Amenities",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF715CAA)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = site.description,
                        fontSize = 14.sp,
                        color = Color.DarkGray
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Rules section
                if (site.rules.isNotBlank()) {
                    Text(
                        text = "Rules & Policies",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF715CAA)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = site.rules,
                        fontSize = 14.sp,
                        color = Color.DarkGray
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Availability
                if (site.availableDates.isNotEmpty()) {
                    Text(
                        text = "Available Nights",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF715CAA)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatAvailableDates(site.availableDates),
                        fontSize = 14.sp,
                        color = Color.DarkGray
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Owner section
                Text(
                    text = "Owner",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF715CAA)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = ownerName ?: "Campsite owner",
                    fontSize = 14.sp,
                    color = Color.DarkGray
                )
                Spacer(modifier = Modifier.height(16.dp))

                if (reviewRepository != null) {
                    CampsiteReviewsSection(
                        campsiteId = site.id,
                        repository = reviewRepository
                    )
                }
            }
        }
    }
}

/** Preview of [CampsiteDetailScreen] for Android Studio's design view. */
@Preview(showBackground = true)
@Composable
fun CampsiteDetailScreenPreview() {
    CampsiteDetailScreen(
        campsiteId = "camp-01",
        navController = rememberNavController()
    )
}
