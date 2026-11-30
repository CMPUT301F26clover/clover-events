// Hosts the administrator interface in an Android activity.
package com.example.camp_serve.ui.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.camp_serve.ui.theme.CampserveTheme

/** Hosts the administrator interface. */
class AdminActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CampserveTheme {
                AdminApp()
            }
        }
    }
}