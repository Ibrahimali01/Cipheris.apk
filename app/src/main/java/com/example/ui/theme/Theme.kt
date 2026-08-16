package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val SecureDarkColorScheme = darkColorScheme(
    primary = SecureGreen,
    onPrimary = ObsidianBlack,
    primaryContainer = SecureGreenDark,
    onPrimaryContainer = SecureGreen,
    secondary = SecureCyan,
    onSecondary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = Color.White,
    surface = TitaniumDark,
    onSurface = Color.White,
    surfaceVariant = TitaniumLight,
    onSurfaceVariant = Color.White,
    error = DangerRed,
    onError = Color.White
)

// Standard light scheme for fallback, but styled with emerald colors
private val SecureLightColorScheme = lightColorScheme(
    primary = SecureGreenDim,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8F5E9),
    onPrimaryContainer = SecureGreenDark,
    secondary = Color(0xFF00ACC1),
    onSecondary = Color.White,
    background = Color(0xFFF4F6F8),
    onBackground = Color(0xFF11171E),
    surface = Color.White,
    onSurface = Color(0xFF11171E),
    surfaceVariant = Color(0xFFECEFF1),
    onSurfaceVariant = Color(0xFF37474F)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Force dark theme by default for stealthy privacy feel
    dynamicColor: Boolean = false, // Disable dynamic colors to maintain signature secure branding
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SecureDarkColorScheme else SecureLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
