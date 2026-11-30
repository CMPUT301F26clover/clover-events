// Provides navigation between the administrator's main screens.
package com.example.camp_serve.ui.admin.adminnavbar

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState


/**
 * The admin app's bottom bar with the Campsites, Profiles, Images and Logs tabs.
 * The current tab is highlighted.
 *
 * @param navController controller used to switch tabs
 */
@Composable
fun BottomNavBar(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val items = listOf(
        NavigationItem("campsites", "Campsites", Icons.Filled.Home),
        NavigationItem("profiles", "Profiles", Icons.Filled.Person),
        NavigationItem("images", "Images", Icons.Filled.Info),
        NavigationItem("logs", "Logs", Icons.Filled.Notifications)
    )

    NavigationBar {
        items.forEach { item ->
            NavigationBarItem(
                selected = currentRoute == item.route,
                onClick = {
                    navController.navigate(item.route) {
                        launchSingleTop = true
                        restoreState = true
                        popUpTo("campsites") { saveState = true }
                    }
                },
                icon = { Icon(item.icon, contentDescription = item.label) },
                label = { Text(item.label) }
            )
        }
    }
}