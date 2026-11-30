// Displays entrant and owner profiles with removal controls for administrators.
package com.example.camp_serve.ui.admin.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController

/**
 * Admin "Profiles" tab: entrant and campsite owner profiles, which the admin can remove.
 *
 * @param navController the admin app's navigation controller
 * @param vm loads and removes the profiles
 */
@Composable
fun ProfileScreen(navController: NavController, vm: AdminProfilesViewModel = viewModel()) {
    var showOwners by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Show the message, then clear it so it isn't shown again.
    LaunchedEffect(vm.message) {
        val text = vm.message
        if (text != null) {
            snackbarHostState.showSnackbar(text)
            vm.messageShown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                text = "Profiles",
                fontSize = 30.sp,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp),
                color = Color(0xFF715CAA)
            )

            Row(modifier = Modifier.padding(16.dp)) {
                FilterChip(
                    onClick = { showOwners = false },
                    label = { Text("Entrants") },
                    selected = !showOwners
                )

                Spacer(modifier = Modifier.width(8.dp))

                FilterChip(
                    onClick = { showOwners = true },
                    label = { Text("Owners") },
                    selected = showOwners
                )
            }
            if (!showOwners) {
                LazyColumn {
                    if (vm.isLoading) {
                        item { StatusText("Loading profiles...") }
                    } else if (vm.entrants.isEmpty()) {
                        item { StatusText("No entrant profiles.") }
                    } else {
                        items(vm.entrants) { entrant ->
                            ProfileRow(
                                name = entrant.name,
                                email = entrant.email,
                                dialogTitle = "Remove this Profile?",
                                dialogText = "This removes the users profile. This can't be undone",
                                showRemove = true,
                                removeEnabled = true,
                                onRemove = { vm.removeEntrant(entrant) }
                            )
                        }
                    }
                }
            } else {
                LazyColumn {
                    if (vm.isLoading) {
                        item { StatusText("Loading profiles...") }
                    } else if (vm.owners.isEmpty()) {
                        item { StatusText("No owner profiles.") }
                    } else {
                        items(vm.owners) { owner ->
                            ProfileRow(
                                name = owner.name,
                                email = owner.email,
                                dialogTitle = "Remove this owner?",
                                dialogText = "This removes the owner's account, cancels their " +
                                        "lotteries and active or upcoming reservations, and deletes " +
                                        "their campsites. This can't be undone",
                                showRemove = owner.id !in vm.adminIds,
                                removeEnabled = !vm.isRemoving,
                                onRemove = { vm.removeOwner(owner) }
                            )
                        }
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
private fun StatusText(text: String) {
    Text(text, modifier = Modifier.padding(16.dp))
}

@Composable
private fun ProfileRow(
    name: String,
    email: String,
    dialogTitle: String,
    dialogText: String,
    showRemove: Boolean,
    removeEnabled: Boolean,
    onRemove: () -> Unit
) {
    var removeAlert by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFEF7FF))
            .border(1.dp, Color(0xFF000000))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.Bold)
            Text(email, fontSize = 12.sp)
        }
        if (showRemove) {
            Button(onClick = { removeAlert = true }, enabled = removeEnabled) {
                Text("Remove")
            }
        } else {
            Text("Admin account", fontSize = 12.sp)
        }

        if (removeAlert) {
            AlertDialog(
                onDismissRequest = { removeAlert = false },
                title = { Text(dialogTitle) },
                text = { Text(dialogText) },
                confirmButton = {
                    TextButton(onClick = {
                        removeAlert = false
                        onRemove()
                    }) {
                        Text("Remove")
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        removeAlert = false
                    }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}