// Provides the entrant bottom navigation bar.
package com.example.camp_serve.ui.entrant

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.camp_serve.ui.admin.adminnavbar.NavigationItem

/**
 * Navigation bar for the entrant's campsite search, reservations, notifications, and profile.
 * Related detail screens keep their parent destination selected.
 *
 * @param navController controller used to switch between entrant destinations
 */
@Composable
fun BottomNavBar(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val items = listOf(
        NavigationItem("campsites", "Campsites", Icons.Filled.Search),
        NavigationItem("my_reservations", "Reservations", Icons.AutoMirrored.Filled.List),
        NavigationItem("alerts", "Notifications", Icons.Filled.Mail),
        NavigationItem("profile", "Profile", Icons.Filled.Person),
        NavigationItem("my_wins", "My Wins", Icons.Filled.Star)
    )

    NavigationBar {
        items.forEach { item ->
            NavigationBarItem(
                selected = currentRoute == item.route ||
                        (item.route == "campsites" && currentRoute in setOf("campsite_detail/{campsiteId}", "scan_campsite")) ||
                        (item.route == "my_reservations" && currentRoute in setOf("review/{reservationId}", "confirmation/{reservationId}")) ||
                        (item.route == "my_wins" && currentRoute == "reserve/{lotteryId}"),
                onClick = {
                    if (currentRoute != item.route) {
                        navController.navigate(item.route) {
                            launchSingleTop = true
                            restoreState = true
                            popUpTo("campsites") { saveState = true }
                        }
                    }
                },
                icon = { Icon(item.icon, contentDescription = item.label) },
                label = { Text(item.label, fontSize = 9.sp, maxLines = 1) }
            )
        }
    }
}
