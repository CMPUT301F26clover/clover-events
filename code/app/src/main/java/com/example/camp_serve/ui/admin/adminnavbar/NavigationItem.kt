// Defines a destination displayed in the administrator navigation bar.
package com.example.camp_serve.ui.admin.adminnavbar

import androidx.compose.ui.graphics.vector.ImageVector

/** A destination and its label and icon in the administrator navigation bar. */
data class NavigationItem(val route: String, val label: String, val icon: ImageVector)