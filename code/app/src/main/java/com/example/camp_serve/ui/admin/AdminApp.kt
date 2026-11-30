// Hosts the administrator navigation and screens.
package com.example.camp_serve.ui.admin

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.camp_serve.ui.admin.adminnavbar.BottomNavBar
import com.example.camp_serve.ui.admin.campsites.CampsitesScreen
import com.example.camp_serve.ui.admin.images.ImagesScreen
import com.example.camp_serve.ui.admin.logs.LogScreen
import com.example.camp_serve.ui.admin.profiles.ProfileScreen
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.example.camp_serve.ui.admin.campsites.CampsiteReviewsScreen

/**
 * The admin view.
 *
 * @param onSwitchRoles opens the role chooser. Null when the admin has no other role,
 *   so the "Switch roles" button is hidden.
 */
@Composable
fun AdminApp(onSwitchRoles: (() -> Unit)? = null) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()

    Scaffold(
        topBar = {
            // Same rule as the entrant and owner views: only on the first tab.
            if (backStackEntry?.destination?.route == "campsites" && onSwitchRoles != null) {
                TextButton(
                    onClick = onSwitchRoles,
                    modifier = Modifier.statusBarsPadding()
                ) { Text("Switch roles") }
            }
        },
        bottomBar = { BottomNavBar(navController) }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "campsites",
            modifier = Modifier.padding(padding)
        ) {
            composable("campsites") { CampsitesScreen(navController) }
            composable(
                route = "campsites/{campsiteId}/reviews",
                arguments = listOf(navArgument("campsiteId") { type = NavType.StringType })
            ) { entry ->
                val campsiteId = entry.arguments?.getString("campsiteId") ?: return@composable
                CampsiteReviewsScreen(navController = navController, campsiteId = campsiteId)
            }
            composable("profiles") { ProfileScreen(navController) }
            composable("images") { ImagesScreen(navController) }
            composable("logs") { LogScreen(navController) }
        }
    }
}