// Applies the app's Material color scheme and typography.
package com.example.camp_serve.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = CampPurpleDark,
    secondary = CampPurpleSecondaryDark,
)

private val LightColorScheme = lightColorScheme(
    primary = CampPurple,
    secondary = CampPurpleSecondary,
    background = CampBackground,
    surface = CampBackground,
    surfaceVariant = CampSurfaceVariant,
)

/**
 * The app's Material theme, using the camp-serve purple colors.
 *
 * @param darkTheme whether to use the dark colors; follows the device setting by default
 * @param dynamicColor whether to use the device's wallpaper colors (Android 12+)
 * @param content the screens drawn with this theme
 */
@Composable
fun CampserveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
){
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}