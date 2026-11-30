// Shows the app policy and guidelines to an entrant (US 01.11.01).
// Outstanding issues: the wording is a draft and should be checked by the team.
package com.example.camp_serve.ui.entrant.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * One part of the policy.
 *
 * @property title short heading
 * @property body the rules under that heading
 */
data class PolicySection(val title: String, val body: String)

/** The app policy and guidelines, in the order they are shown. */
val appPolicySections: List<PolicySection> = listOf(
    PolicySection(
        "Fair lotteries",
        "Join each campsite lottery once. Winners are drawn at random when the registration " +
                "period ends, so joining earlier does not help. Winning gives you the chance to " +
                "reserve, not a guaranteed booking."
    ),
    PolicySection(
        "Reservations",
        "Reserve within the booking period and read the campsite's rules and policies before " +
                "you confirm. If you cannot go, decline the offer or cancel the reservation from " +
                "My Reservations as soon as you can. A campsite owner may reject a reservation, " +
                "for example when conditions at the campsite are unsafe."
    ),
    PolicySection(
        "Messages",
        "Use messages to ask the owner about a reservation you have. Be respectful. Messages " +
                "from owners are logged so administrators can review them."
    ),
    PolicySection(
        "Ratings, reviews and pictures",
        "Keep ratings, reviews and pictures honest and appropriate. Do not post offensive, " +
                "unlawful or misleading content, or pictures of other people without their consent."
    ),
    PolicySection(
        "Your information",
        "You are identified by your device, so there is no password. Your name, email and " +
                "phone number are only used for reservations and notifications. You can edit or " +
                "delete your profile at any time, and turn off notifications on your profile."
    ),
    PolicySection(
        "Breaking the rules",
        "Administrators may remove campsites, ratings, reviews, pictures or profiles that " +
                "break these guidelines."
    )
)

/**
 * The app policy and guidelines.
 *
 * @param onBack called when "< Back" is tapped, to return to the profile
 */
@Composable
fun AppPolicyScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("< Back")
        }
        Text(
            text = "App Policy and Guidelines",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        for (section in appPolicySections) {
            Text(
                text = section.title,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(text = section.body)
        }
    }
}