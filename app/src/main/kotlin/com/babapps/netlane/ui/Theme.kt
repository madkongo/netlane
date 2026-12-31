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

/** "Clean blue", the app's own colours. */
private val BlueLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF0A6CFF), onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E7FF), onPrimaryContainer = Color(0xFF00317F),
    secondary = Color(0xFF3F5B8C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EEFF), onSecondaryContainer = Color(0xFF0047B3),
    tertiary = Color(0xFF5E5E66), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFECECF1), onTertiaryContainer = Color(0xFF3A3A44),
    background = Color(0xFFF2F2F7), onBackground = Color(0xFF0B0B0F),
    surface = Color(0xFFF2F2F7), onSurface = Color(0xFF0B0B0F),
    surfaceVariant = Color(0xFFE5E5EA), onSurfaceVariant = Color(0xFF5E5E66),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE5E5EA),
    outline = Color(0xFF8E8E96), outlineVariant = Color(0xFFD1D1D6),
    error = Color(0xFFC62828), onError = Color.White,
    errorContainer = Color(0xFFFDE3E1), onErrorContainer = Color(0xFF8C1D18),
)

private val BlueDark: ColorScheme = darkColorScheme(
    primary = Color(0xFF1A6BFF), onPrimary = Color.White,
    primaryContainer = Color(0xFF13284D), onPrimaryContainer = Color(0xFFB9D3FF),
    secondary = Color(0xFFB9D3FF), onSecondary = Color(0xFF0B1F40),
    secondaryContainer = Color(0xFF13284D), onSecondaryContainer = Color(0xFFB9D3FF),
    tertiary = Color(0xFFA1A1AA), onTertiary = Color(0xFF1C1C22),
    tertiaryContainer = Color(0xFF2A2A31), onTertiaryContainer = Color(0xFFD4D4DC),
    background = Color(0xFF0B0B0F), onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF0B0B0F), onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF2A2A31), onSurfaceVariant = Color(0xFFA1A1AA),
    surfaceContainerLowest = Color(0xFF0B0B0F), surfaceContainerLow = Color(0xFF1C1C22), surfaceContainer = Color(0xFF1C1C22),
    surfaceContainerHigh = Color(0xFF24242B), surfaceContainerHighest = Color(0xFF2C2C34),
    outline = Color(0xFF6E6E78), outlineVariant = Color(0xFF3A3A44),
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
        dark -> BlueDark
        else -> BlueLight
    }
    MaterialTheme(colorScheme = colors, content = content)
}
