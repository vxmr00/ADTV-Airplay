package io.github.jqssun.airplay.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.jqssun.airplay.ui.isTvDevice

// navy + electric blue, matching the TV home screen
private val TvColorScheme = darkColorScheme(
    primary = Color(0xFF3D7BFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1C3A80),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF7AA7FF),
    onSecondary = Color(0xFF06122E),
    secondaryContainer = Color(0xFF1B2A55),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF34D399),
    background = Color(0xFF060A18),
    onBackground = Color.White,
    surface = Color(0xFF0B1226),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF16213F),
    onSurfaceVariant = Color(0xFFB4C0DE),
    surfaceContainerLowest = Color(0xFF070C1C),
    surfaceContainerLow = Color(0xFF0C1429),
    surfaceContainer = Color(0xFF111A33),
    surfaceContainerHigh = Color(0xFF16213F),
    surfaceContainerHighest = Color(0xFF1D2A4D),
    outline = Color(0xFF3A4A70),
    outlineVariant = Color(0xFF24304F),
    error = Color(0xFFF87171),
)

@Composable
fun AirPlayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val ctx = LocalContext.current
    val tv = remember(ctx) { ctx.isTvDevice() }
    val colorScheme = when {
        tv -> TvColorScheme
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> darkColorScheme()
        else -> lightColorScheme()
    }

    MaterialTheme(colorScheme = colorScheme, content = content)
}
