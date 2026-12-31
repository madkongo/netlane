package com.babapps.netlane.ui

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import com.babapps.netlane.core.model.ThemeMode
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.babapps.netlane.data.AppGraph

/** The logo's ground colours, with its blue for controls. What coral, amber and blue say about a server: see Lanes.kt. */
private val LanesLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF2A62D6), onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE7FF), onPrimaryContainer = Color(0xFF113C90),
    secondary = Color(0xFF565B67), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBE7FF), onSecondaryContainer = Color(0xFF113C90),
    tertiary = Color(0xFF565B67), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE8E9ED), onTertiaryContainer = Color(0xFF3A3E49),
    background = Color(0xFFF3F4F6), onBackground = Color(0xFF1A1D25),
    surface = Color(0xFFF3F4F6), onSurface = Color(0xFF1A1D25),
    surfaceVariant = Color(0xFFE3E5EA), onSurfaceVariant = Color(0xFF565B67),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFDDE0E6),
    outline = Color(0xFF7D828E), outlineVariant = Color(0xFFC6C9D1),
    error = Color(0xFFC62828), onError = Color.White,
    errorContainer = Color(0xFFFDE3E1), onErrorContainer = Color(0xFF8C1D18),
)

private val LanesDark: ColorScheme = darkColorScheme(
    primary = Color(0xFF8DB4FF), onPrimary = Color(0xFF0F2149),
    primaryContainer = Color(0xFF1D3565), onPrimaryContainer = Color(0xFFC2D7FF),
    secondary = Color(0xFFC3C8D3), onSecondary = Color(0xFF22252E),
    secondaryContainer = Color(0xFF1D3565), onSecondaryContainer = Color(0xFFC2D7FF),
    tertiary = Color(0xFFB0B5C1), onTertiary = Color(0xFF22252E),
    tertiaryContainer = Color(0xFF353A46), onTertiaryContainer = Color(0xFFDADDE5),
    background = Color(0xFF1F2229), onBackground = Color(0xFFF5F3EF),
    surface = Color(0xFF1F2229), onSurface = Color(0xFFF5F3EF),
    surfaceVariant = Color(0xFF363B47), onSurfaceVariant = Color(0xFFB0B5C1),
    surfaceContainerLowest = Color(0xFF1A1D24), surfaceContainerLow = Color(0xFF262A34), surfaceContainer = Color(0xFF262A34),
    surfaceContainerHigh = Color(0xFF2E323D), surfaceContainerHighest = Color(0xFF3A3F4C),
    outline = Color(0xFF7F8592), outlineVariant = Color(0xFF4A505E),
    error = Color(0xFFFF8A80), onError = Color(0xFF3B0907),
    errorContainer = Color(0xFF5C1A16), onErrorContainer = Color(0xFFFFDAD6),
)

/** The same scrims enableEdgeToEdge() uses by default. */
private val LIGHT_NAV_SCRIM = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DARK_NAV_SCRIM = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

@Composable
fun BabaTheme(content: @Composable () -> Unit) {
    val config by AppGraph.config.config.collectAsStateWithLifecycle()
    val dark = when (config.theme) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val context = LocalContext.current
    // The status and navigation bar icons must follow the app's theme, not the phone's.
    val activity = context as? ComponentActivity
    DisposableEffect(activity, dark) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(LIGHT_NAV_SCRIM, DARK_NAV_SCRIM) { dark },
        )
        onDispose {}
    }
    val colors = when {
        config.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> LanesDark
        else -> LanesLight
    }
    MaterialTheme(colorScheme = colors, content = content)
}
