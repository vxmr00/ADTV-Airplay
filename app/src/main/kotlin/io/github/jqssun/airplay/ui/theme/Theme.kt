package io.github.jqssun.airplay.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import io.github.jqssun.airplay.ui.SleeveText
import io.github.jqssun.airplay.ui.isTvDevice

// TV: the app's default record sleeve (plum ground, peach ink, orange accent), flat surfaces
private val TvColorScheme = darkColorScheme(
    primary = Color(0xFFFF7A2F),
    onPrimary = Color(0xFF2B1640),
    primaryContainer = Color(0xFFFF7A2F),
    onPrimaryContainer = Color(0xFF2B1640),
    secondary = Color(0xFFF6D6B4),
    onSecondary = Color(0xFF2B1640),
    secondaryContainer = Color(0xFF452A5A),
    onSecondaryContainer = Color(0xFFF6D6B4),
    tertiary = Color(0xFFFF7A2F),
    background = Color(0xFF2B1640),
    onBackground = Color(0xFFF6D6B4),
    surface = Color(0xFF2B1640),
    onSurface = Color(0xFFF6D6B4),
    surfaceVariant = Color(0xFF3A2150),
    onSurfaceVariant = Color(0xFFA98D88),
    surfaceContainerLowest = Color(0xFF2B1640),
    surfaceContainerLow = Color(0xFF331B4A),
    surfaceContainer = Color(0xFF3A2150),
    surfaceContainerHigh = Color(0xFF3A2150),
    surfaceContainerHighest = Color(0xFF452A5A),
    outline = Color(0xFF7A6074),
    outlineVariant = Color(0xFF4E3560),
    error = Color(0xFFFF8A80),
)

// every text style of the TV theme in the sleeve text face (Archivo)
private val TvTypography = Typography().let { t ->
    fun TextStyle.sleeve() = copy(fontFamily = SleeveText)
    t.copy(
        displayLarge = t.displayLarge.sleeve(), displayMedium = t.displayMedium.sleeve(), displaySmall = t.displaySmall.sleeve(),
        headlineLarge = t.headlineLarge.sleeve(), headlineMedium = t.headlineMedium.sleeve(), headlineSmall = t.headlineSmall.sleeve(),
        titleLarge = t.titleLarge.sleeve(), titleMedium = t.titleMedium.sleeve(), titleSmall = t.titleSmall.sleeve(),
        bodyLarge = t.bodyLarge.sleeve(), bodyMedium = t.bodyMedium.sleeve(), bodySmall = t.bodySmall.sleeve(),
        labelLarge = t.labelLarge.sleeve(), labelMedium = t.labelMedium.sleeve(), labelSmall = t.labelSmall.sleeve(),
    )
}

// flat, printed look: barely rounded corners on dialogs, fields and menus
private val TvShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(6.dp),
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

    if (tv) MaterialTheme(colorScheme = colorScheme, typography = TvTypography, shapes = TvShapes, content = content)
    else MaterialTheme(colorScheme = colorScheme, content = content)
}
