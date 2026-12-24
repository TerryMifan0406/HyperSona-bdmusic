package com.musicfusion.ui.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.teak.TeakDarkColors
import com.musicfusion.ui.teak.TeakHyperOsBlue
import com.musicfusion.ui.teak.TeakHyperOsBlueBright
import com.musicfusion.ui.teak.TeakLightColors

@Immutable
data class MfSpacing(
    val xxs: Int = 2,
    val xs: Int = 4,
    val sm: Int = 8,
    val md: Int = 12,
    val lg: Int = 16,
    val xl: Int = 24,
    val xxl: Int = 32,
    val huge: Int = 48
)

@Immutable
data class MfRadius(
    val small: Int = 8,
    val medium: Int = 12,
    val large: Int = 18,
    val xlarge: Int = 24,
    val pill: Int = 999
)

@Immutable
data class MfDimensions(
    val miniPlayerHeight: Int = 68,
    val bottomBarHeight: Int = 76,
    val sidebarWidth: Int = 232,
    val playerBarHeight: Int = 92,
    val queueWidth: Int = 320,
    val artworkSmall: Int = 44,
    val artworkMedium: Int = 72,
    val artworkLarge: Int = 320
)

object MfMotion {
    const val shortMs = 140
    const val mediumMs = 240
    const val longMs = 380
    const val lyricScrollMs = 260
}

object MfIconSize {
    val small = 18.dp
    val medium = 22.dp
    val large = 28.dp
    val player = 34.dp
}

private val LightColors = lightColorScheme(
    primary = TeakHyperOsBlue,
    onPrimary = Color.White,
    primaryContainer = TeakLightColors.primaryContainer,
    onPrimaryContainer = TeakLightColors.onPrimaryContainer,
    secondary = TeakHyperOsBlue,
    onSecondary = Color.White,
    secondaryContainer = TeakLightColors.primaryContainer,
    onSecondaryContainer = TeakLightColors.onPrimaryContainer,
    tertiary = TeakHyperOsBlueBright,
    onTertiary = Color.White,
    background = Color(0xFFF7F7FB),
    onBackground = Color(0xFF1B1D28),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1D28),
    surfaceVariant = Color(0xFFEEF0F7),
    onSurfaceVariant = Color(0xFF5E6272),
    outline = Color(0xFFC5C8D6),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val DarkColors = darkColorScheme(
    primary = TeakHyperOsBlue,
    onPrimary = Color.White,
    primaryContainer = TeakDarkColors.primaryContainer,
    onPrimaryContainer = TeakDarkColors.onPrimaryContainer,
    secondary = TeakHyperOsBlue,
    onSecondary = Color.White,
    secondaryContainer = TeakDarkColors.primaryContainer,
    onSecondaryContainer = TeakDarkColors.onPrimaryContainer,
    tertiary = TeakHyperOsBlueBright,
    onTertiary = Color(0xFF062555),
    background = Color(0xFF0E1018),
    onBackground = Color(0xFFE6E8F2),
    surface = Color(0xFF161925),
    onSurface = Color(0xFFE6E8F2),
    surfaceVariant = Color(0xFF232738),
    onSurfaceVariant = Color(0xFFB9BDCE),
    outline = Color(0xFF464B60),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val MfSuccessLight = Color(0xFF166534)
val MfSuccessDark = Color(0xFF86EFAC)
val MfWarningLight = Color(0xFF8A5A00)
val MfWarningDark = Color(0xFFFDE68A)

private val MfTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 52.sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 42.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
)

val LocalMfSpacing = staticCompositionLocalOf { MfSpacing() }
val LocalMfRadius = staticCompositionLocalOf { MfRadius() }
val LocalMfDimensions = staticCompositionLocalOf { MfDimensions() }
val LocalMfDark = staticCompositionLocalOf { false }

@Composable
fun MfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    com.musicfusion.ui.teak.TeakTheme(darkTheme = darkTheme) {
        CompositionLocalProvider(
            LocalMfSpacing provides MfSpacing(),
            LocalMfRadius provides MfRadius(),
            LocalMfDimensions provides MfDimensions(),
            LocalMfDark provides darkTheme
        ) {
            content()
        }
    }
}

object MfThemeDefaults {
    val lightPrimary = TeakHyperOsBlue
    val darkPrimary = TeakHyperOsBlue
}

object AlbumArtworkPalette {
    private val palettes = listOf(
        listOf(TeakHyperOsBlue, TeakHyperOsBlueBright),
        listOf(Color(0xFF0F766E), Color(0xFF06B6D4)),
        listOf(Color(0xFFBE185D), Color(0xFFF97316)),
        listOf(Color(0xFF1D4ED8), Color(0xFF0EA5E9)),
        listOf(Color(0xFF7C3AED), Color(0xFFEC4899)),
        listOf(Color(0xFF047857), Color(0xFF84CC16))
    )

    fun forId(id: String): List<Color> {
        var hash = 0
        id.forEach { hash = (hash * 31 + it.code) and 0x7FFFFFFF }
        return palettes[hash % palettes.size]
    }
}
