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

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4ADE80),
    onPrimary = Color(0xFF062015),
    primaryContainer = Color(0xFF163D30),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = TeaGold,
    onSecondary = Color(0xFF1E1700),
    secondaryContainer = Color(0xFF3F3310),
    onSecondaryContainer = Color(0xFFFDE68A),
    tertiary = Color(0xFF2DD4BF),
    background = Color(0xFF0B1410),
    onBackground = Color(0xFFE6F0EC),
    surface = Color(0xFF14211C),
    onSurface = Color(0xFFE6F0EC),
    surfaceVariant = Color(0xFF1D3029),
    onSurfaceVariant = Color(0xFFA8C2B7),
    outline = Color(0xFF355145),
    error = Color(0xFFF87171),
    onError = Color(0xFF2A0707)
)

private val LightColorScheme = lightColorScheme(
    primary = TeaGreenPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6F2EC),
    onPrimaryContainer = TeaGreenDark,
    secondary = TeaGold,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = TeaGreenLight,
    background = TeaSurface,
    onBackground = Color(0xFF1E293B),
    surface = TeaCard,
    onSurface = Color(0xFF1E293B),
    surfaceVariant = Color(0xFFEEF4F0),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = TeaRed,
    onError = Color.White
)

@Composable
fun TravelKhataTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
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
