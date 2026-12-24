package com.musicfusion.ui.teak

import androidx.compose.material3.ColorScheme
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

/**
 * TeakUI 的宿主色板。
 *
 * 数值取自 bdFun `presentation/shell/AppTheme.kt` 的 HyperOS 中性色层级：
 * 浅色页面 F3F3F3 / 卡片 FFFFFF，深色页面 000000 / 卡片 242424。
 * 强调色统一使用 HyperOS 开关蓝 #277AF5，不再按浅色/深色拆成两套蓝。
 */
val TeakHyperOsBlue = Color(0xFF277AF5)
val TeakHyperOsBlueBright = Color(0xFF4A9DFF)
val TeakHyperOsBlueDeep = Color(0xFF1B62D8)

@Immutable
data class TeakColors(
    val isDark: Boolean,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val background: Color,
    val onBackground: Color,
    val onBackgroundVariant: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceContainer: Color,
    val onSurfaceContainer: Color,
    val onSurfaceContainerVariant: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val outline: Color,
    val dividerLine: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val disabled: Color,
    val glassTint: Color,
    val glassHighlight: Color,
    val glassEdge: Color,
    val scrim: Color,
    val shadow: Color,
    val success: Color,
    val warning: Color,
)

val TeakLightColors = TeakColors(
    isDark = false,
    primary = TeakHyperOsBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E6FF),
    onPrimaryContainer = Color(0xFF0B2F6B),
    background = Color(0xFFF3F3F3),
    onBackground = Color(0xFF191919),
    onBackgroundVariant = Color(0xFF6F6F6F),
    surface = Color(0xFFF3F3F3),
    surfaceVariant = Color(0xFFECECEC),
    surfaceContainer = Color(0xFFFFFFFF),
    onSurfaceContainer = Color(0xFF191919),
    onSurfaceContainerVariant = Color(0xFF6F6F6F),
    surfaceContainerHigh = Color(0xFFE8E8E8),
    surfaceContainerHighest = Color(0xFFE8E8E8),
    outline = Color(0xFFD9D9D9),
    dividerLine = Color(0xFFE0E0E0),
    error = Color(0xFFD92D20),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E1),
    onErrorContainer = Color(0xFF5C0A06),
    disabled = Color(0xFF6F6F6F).copy(alpha = 0.5f),
    // TeakGlassSurface: light gray 1.0 at navigationTintAlpha 0.72.
    glassTint = Color(0xFFFFFFFF).copy(alpha = 0.72f),
    glassHighlight = Color.White.copy(alpha = 0.46f),
    glassEdge = Color.White.copy(alpha = 0.55f),
    scrim = Color.Black.copy(alpha = 0.40f),
    shadow = Color.Black,
    success = Color(0xFF166534),
    warning = Color(0xFF8A5A00),
)

val TeakDarkColors = TeakColors(
    isDark = true,
    primary = TeakHyperOsBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF153B79),
    onPrimaryContainer = Color(0xFFD8E6FF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F2F2),
    onBackgroundVariant = Color(0xFFA6A6A6),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF333333),
    surfaceContainer = Color(0xFF242424),
    onSurfaceContainer = Color(0xFFF2F2F2),
    onSurfaceContainerVariant = Color(0xFFA6A6A6),
    surfaceContainerHigh = Color(0xFF242424),
    surfaceContainerHighest = Color(0xFF2D2D2D),
    outline = Color(0xFF404040),
    dividerLine = Color(0xFF393939),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    disabled = Color(0xFFA6A6A6).copy(alpha = 0.5f),
    // TeakMaterialFineTuning.glassTintDarkGray = 0.12 at navigationTintAlpha 0.72.
    glassTint = Color(0xFF1F1F1F).copy(alpha = 0.72f),
    glassHighlight = Color.White.copy(alpha = 0.08f),
    glassEdge = Color.White.copy(alpha = 0.10f),
    scrim = Color.Black.copy(alpha = 0.55f),
    shadow = Color.Black,
    success = Color(0xFF86EFAC),
    warning = Color(0xFFFDE68A),
)

val LocalTeakColors = staticCompositionLocalOf { TeakLightColors }
val LocalTeakDark = staticCompositionLocalOf { false }

/**
 * bdFun/AdaptiveTeakUI compatible interface presets.
 *
 * MusicFusion defaults to [HyperOs4], preserving the current floating chrome,
 * card geometry and search transition while keeping the scaffold contract
 * explicit at the theme boundary.
 */
enum class TeakInterfaceStyle(val storedValue: Int) {
    Official(0),
    Classic(1),
    HyperOs4(2),
    ;

    companion object {
        fun fromStoredValue(value: Int): TeakInterfaceStyle =
            entries.firstOrNull { it.storedValue == value } ?: Official
    }
}

object TeakScaffoldContract {
    const val adaptiveTeakUiRevision = "acc79d339a0ad9e71a275719c0ab1d87f58cc48a"
    const val host = "bdFun-compatible-kmp"
}

val LocalTeakInterfaceStyle = staticCompositionLocalOf { TeakInterfaceStyle.HyperOs4 }

@Immutable
data class TeakSpacing(
    val xxs: Int = 2,
    val xs: Int = 4,
    val sm: Int = 8,
    val md: Int = 12,
    val lg: Int = 16,
    val xl: Int = 24,
    val xxl: Int = 32,
    val huge: Int = 48,
)

@Immutable
data class TeakRadius(
    val control: Int = 20,
    val card: Int = 22,
    val artwork: Int = 14,
    val artworkLarge: Int = 26,
    val sheet: Int = 36,
    val dialog: Int = 40,
    val pill: Int = 999,
)

val LocalTeakSpacing = staticCompositionLocalOf { TeakSpacing() }
val LocalTeakRadius = staticCompositionLocalOf { TeakRadius() }

/** TeakUI `TeakChromeDefaults` 的逐项移植；页面不要另写魔法数字。 */
object TeakChromeDefaults {
    val TopBarHeight = 64.dp
    val ContentHorizontalPadding = 16.dp
    val ContentTopPadding = 8.dp
    val ContentBottomPadding = 40.dp
    val LargeTitleTopSpacer = 52.dp
    val LargeTitleStartPadding = 10.dp
    val SubtitleStartPadding = 12.dp
    val TitleSubtitleGap = 6.dp
    val LargeTitleFontSize = 30.sp
    val CompactLargeTitleFontSize = 32.sp
    // 32sp 的紧凑大标题实际行高约 46dp，占位不能用宽屏的 40dp，否则副标题会压到第一张卡片。
    val LargeTitleReserve = 40.dp
    val CompactLargeTitleReserve = 48.dp
    val SubtitleReserve = 24.dp
    val SmallTitleFontSize = 16.sp
    val CompactSmallTitleFontSize = 18.sp
    val SubtitleFontSize = 11.5.sp
    val CompactSubtitleFontSize = 13.sp
    val TopBarButtonSize = 42.dp
    val TopBarIconSize = 22.dp
    val TopOverlayHorizontalPadding = 12.dp
    val TopOverlayVerticalPadding = 8.dp
    val TopOverlayHeight = TopBarButtonSize + TopOverlayVerticalPadding * 2
    val TopOverlayItemSpacing = 8.dp
    const val CollapseFadeFraction = 0.65f
    val CollapseBlurRadius = 12.dp
    const val SmallTitleThreshold = 0.35f
    const val SmallTitleRevealDurationMs = 260f
    val SmallTitleBlurRadius = 4.dp
    val SmallTitleRise = 7.dp
    val SmallTitleLift = 3.dp
    const val BarBlurRadius = 8f
    const val BarTintAlpha = 0.94f
    const val BarBlurStartFraction = 0.60f
    val RaisedBottomBarExtra = 16.dp
    val ContentMaxWidth = 680.dp
    val WideContentFraction = 0.7f
}

object TeakMotion {
    const val shortMs = 160f
    const val mediumMs = 240f
    const val longMs = 380f
    const val chromeRevealMs = 300f
    const val smallTitleRevealMs = TeakChromeDefaults.SmallTitleRevealDurationMs
    const val lyricScrollMs = 320
    const val pressScale = 0.95f
    const val pressedTabScale = 52f / 56f
    const val selectedIconPressedScale = 0.90f
    const val tabMaximumStretch = 0.18f
    const val tabIndicatorStiffness = 400f
    const val tabIndicatorDamping = 30f
    const val sheetEnterMs = 320
    const val sheetExitMs = 240
    const val dialogEnterMs = 220
}

/** Miuix 的字号层级；TeakUI 组件按需取用。 */
private val TeakTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 44.sp,
        lineHeight = 52.sp,
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 42.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 30.sp,
        lineHeight = 38.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 31.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 27.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
    ),
)

private fun TeakColors.toColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = primaryContainer,
        onSecondaryContainer = onPrimaryContainer,
        tertiary = primary,
        onTertiary = onPrimary,
        background = background,
        onBackground = onBackground,
        surface = surfaceContainer,
        onSurface = onSurfaceContainer,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onBackgroundVariant,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outline = outline,
        outlineVariant = dividerLine,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        scrim = scrim,
    )
}

@Composable
fun TeakTheme(
    darkTheme: Boolean,
    interfaceStyle: TeakInterfaceStyle = TeakInterfaceStyle.HyperOs4,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) TeakDarkColors else TeakLightColors
    CompositionLocalProvider(
        LocalTeakColors provides colors,
        LocalTeakDark provides darkTheme,
        LocalTeakInterfaceStyle provides interfaceStyle,
        LocalTeakSpacing provides TeakSpacing(),
        LocalTeakRadius provides TeakRadius(),
    ) {
        MaterialTheme(
            colorScheme = colors.toColorScheme(),
            typography = TeakTypography,
            content = content,
        )
    }
}
