package com.musicfusion.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.teak.HyperCeilerAboutBackground
import com.musicfusion.ui.teak.LocalTeakColors
import com.musicfusion.ui.teak.TeakBackdropHandle
import com.musicfusion.ui.teak.TeakBackdropSourceHost
import com.musicfusion.ui.teak.TeakContinuousCornerShape
import com.musicfusion.ui.teak.TeakGlassRole
import com.musicfusion.ui.teak.TeakIconPillButton
import com.musicfusion.ui.teak.TeakSelectRow
import com.musicfusion.ui.teak.TeakSwitch
import com.musicfusion.ui.teak.teakGlass
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private object HyperCeilerAboutMetrics {
    val HeaderHeight = 389.dp
    val LogoSize = 90.dp
    val LogoTextHeight = 40.dp
    val LogoTextWidth = 280.dp
    val LogoTop = 80.dp
    val LogoBottom = 250.dp
    val UpdateBottom = 30.dp
    val CardMargin = 12.dp
    val CardRadius = 16.dp
}

private val HyperCeilerCubicEaseOut = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)

/**
 * HyperCeiler AboutSettingsFragment 的 Compose 移植。
 *
 * `389dp` 首屏、`90dp` Logo、`280×40dp` 字标、`20dp` 间距、`30dp` 更新卡片
 * 与 `AboutAnimationController` 的滚动公式均按原实现比例保留。
 */
@Composable
fun HyperSonaAboutScreen(
    versionName: String,
    deviceInfo: HyperSonaDeviceInfo,
    darkTheme: Boolean,
    glassEnabled: Boolean,
    onGlassEnabledChange: (Boolean) -> Unit,
    onReplayOnboarding: () -> Unit,
    onOpenLink: (String) -> Unit,
    onBack: () -> Unit,
    backdrop: TeakBackdropHandle? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val statusBarPx = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerPx = with(density) { HyperCeilerAboutMetrics.HeaderHeight.toPx() }
    val logoHeightPx = with(density) { HyperCeilerAboutMetrics.LogoTextHeight.toPx() }
    val logoPaddingPx = with(density) {
        (HyperCeilerAboutMetrics.LogoBottom - HyperCeilerAboutMetrics.UpdateBottom - 30.dp).toPx()
    }
    val updatePaddingPx = with(density) { HyperCeilerAboutMetrics.UpdateBottom.toPx() }
    val scrollY = scrollState.value.toFloat()
    val minScroll = (scrollY.coerceAtLeast(0f) / headerPx).coerceIn(0f, 1f)
    val generalScale = 1f - minScroll * 0.1f
    val logoScrollProgress =
        ((scrollY - logoPaddingPx) / logoHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val logoAlpha = 1f - logoScrollProgress
    val logoScale = 1f - logoScrollProgress * 0.1f
    val versionAlpha = (1f - (headerPx / logoPaddingPx.coerceAtLeast(1f)) * minScroll)
        .coerceIn(0f, 1f)
    val updateAlpha = (1f - (headerPx / updatePaddingPx.coerceAtLeast(1f)) * minScroll)
        .coerceIn(0f, 1f)
    val actionBarTitleTarget = if (logoScrollProgress >= 0.999f) 1f else 0f
    val actionBarTitleAlpha by animateFloatAsState(
        targetValue = actionBarTitleTarget,
        animationSpec = tween(durationMillis = 160),
        label = "about_actionbar_alpha",
    )
    val backgroundAlpha = 1f - minScroll

    val enterTranslation = remember { Animatable(0f) }
    val enterAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                enterAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 800,
                        easing = CubicBezierEasing(0.0f, 0.0f, 1f, 1f),
                    ),
                )
            }
            launch {
                enterTranslation.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 1000,
                        delayMillis = 100,
                        easing = HyperCeilerCubicEaseOut,
                    ),
                )
            }
        }
    }

    var backgroundMode by rememberSaveable { mutableIntStateOf(0) }
    val backgroundOptions = listOf("默认", "关闭", "隐藏")
    val backgroundAnimated = backgroundMode == 0
    val showDynamicBackground = backgroundMode != 2

    BoxWithConstraints(modifier.fillMaxSize().background(colors.background)) {
        val tablet = maxWidth >= 840.dp
        TeakBackdropSourceHost(
            backdrop = backdrop,
            modifier = Modifier.fillMaxSize().background(colors.background),
        ) {
            Box(Modifier.fillMaxSize().testTag("about-screen")) {
                if (showDynamicBackground) {
                    HyperCeilerAboutBackground(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("about-dynamic-background")
                            .graphicsLayer { alpha = backgroundAlpha },
                        darkTheme = darkTheme,
                        tablet = tablet,
                        animated = backgroundAnimated,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState),
                ) {
                    Spacer(Modifier.height(statusBarPx + HyperCeilerAboutMetrics.HeaderHeight))
                    DeviceInfoCard(info = deviceInfo)
                    Spacer(Modifier.height(16.dp))
                    AboutSectionLabel("体验")
                    AboutCard {
                        TeakSelectRow(
                            title = "动态背景",
                            value = backgroundOptions[backgroundMode],
                            options = backgroundOptions,
                            selectedIndex = backgroundMode,
                            onSelect = { backgroundMode = it },
                            supportingText = "HyperCeiler 四光球 AGSL 背景",
                        )
                        AboutSwitchRow(
                            title = "玻璃材质",
                            summary = "底栏、页签与弹窗实时采样背景",
                            checked = glassEnabled,
                            onCheckedChange = onGlassEnabledChange,
                        )
                        AboutActionRow(
                            title = "重新查看首次引导",
                            summary = "七步 HyperLight 风格欢迎流程",
                            icon = MfIconKind.REFRESH,
                            onClick = onReplayOnboarding,
                            showDivider = false,
                            modifier = Modifier.testTag("about-replay-onboarding"),
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    AboutSectionLabel("开源与致谢")
                    AboutCard {
                        AboutLinkRow(
                            title = "HyperLight",
                            summary = "首次安装引导与柔光玻璃动效",
                            icon = MfIconKind.PALETTE,
                            onClick = { onOpenLink("https://github.com/KiminonawaResa/HyperLight") },
                        )
                        AboutLinkRow(
                            title = "HyperCeiler",
                            summary = "关于页背景与 Miuix 弹出菜单实现",
                            icon = MfIconKind.CODE,
                            onClick = { onOpenLink("https://github.com/ReChronoRain/HyperCeiler") },
                        )
                        AboutLinkRow(
                            title = "开源许可",
                            summary = "AGPL-3.0 / MIT · 保留上游实现署名",
                            icon = MfIconKind.SHIELD,
                            onClick = { onOpenLink("https://github.com/ReChronoRain/HyperCeiler/blob/main/LICENSE") },
                            showDivider = false,
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    AboutSectionLabel("应用信息")
                    AboutCard {
                        AboutInfoRow(
                            title = "HyperSona",
                            summary = "版本 $versionName",
                            icon = MfIconKind.MUSIC,
                        )
                        AboutInfoRow(
                            title = "界面语言",
                            summary = "简体中文",
                            icon = MfIconKind.MESSAGE,
                        )
                        AboutInfoRow(
                            title = "设备",
                            summary = "${deviceInfo.model} · Android ${deviceInfo.androidVersion}",
                            icon = MfIconKind.DEVICE,
                            showDivider = false,
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = "HyperSona · 为音乐而生的 HyperOS 风格客户端",
                        color = colors.onBackgroundVariant,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                    )
                    Spacer(
                        Modifier.height(
                            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 42.dp,
                        ),
                    )
                }

                // HyperCeiler VersionCard 固定在列表之上，随 AboutAnimationController 缩放淡出。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusBarPx + HyperCeilerAboutMetrics.HeaderHeight)
                        .statusBarsPadding(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = HyperCeilerAboutMetrics.LogoTop),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        HyperSonaLogoMark(
                            size = HyperCeilerAboutMetrics.LogoSize,
                            modifier = Modifier
                                .graphicsLayer {
                                    alpha = enterAlpha.value * logoAlpha
                                    scaleX = logoScale
                                    scaleY = logoScale
                                    translationY = -30.dp.toPx() * enterTranslation.value
                                }
                                .testTag("about-logo"),
                        )
                        Spacer(Modifier.height(20.dp))
                        Box(
                            modifier = Modifier
                                .width(HyperCeilerAboutMetrics.LogoTextWidth)
                                .height(HyperCeilerAboutMetrics.LogoTextHeight)
                                .graphicsLayer {
                                    alpha = enterAlpha.value * logoAlpha
                                    scaleX = logoScale
                                    scaleY = logoScale
                                    translationY = -30.dp.toPx() * enterTranslation.value
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "HyperSona",
                                style = TextStyle(
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.sp,
                                    brush = Brush.linearGradient(
                                        listOf(
                                            colors.onBackground,
                                            colors.primary,
                                            Color(0xFF12B8C8),
                                        ),
                                    ),
                                ),
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.height(20.dp))
                        Text(
                            text = "版本 $versionName",
                            color = colors.onBackground.copy(alpha = 0.60f),
                            fontSize = 14.sp,
                            modifier = Modifier.graphicsLayer {
                                alpha = enterAlpha.value * versionAlpha
                                scaleX = generalScale
                                scaleY = generalScale
                                translationY = -30.dp.toPx() * enterTranslation.value
                            },
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = HyperCeilerAboutMetrics.UpdateBottom)
                            .widthIn(min = 248.dp, max = 312.dp)
                            .height(50.dp)
                            .graphicsLayer {
                                alpha = enterAlpha.value * updateAlpha * 0.99f
                                scaleX = generalScale
                                scaleY = generalScale
                            }
                            .clip(TeakContinuousCornerShape(25.dp))
                            .teakGlass(
                                shape = TeakContinuousCornerShape(25.dp),
                                colors = colors,
                                tint = if (colors.isDark) {
                                    Color.White.copy(alpha = 0.12f)
                                } else {
                                    Color.White.copy(alpha = 0.58f)
                                },
                                shadowElevation = 14.dp,
                                glassRadius = 25.dp,
                                glassRole = TeakGlassRole.Control,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "已是最新版本",
                            color = colors.onBackground,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                TeakIconPillButton(
                    icon = MfIconKind.BACK,
                    contentDescription = "返回",
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 12.dp, top = 8.dp)
                        .testTag("about-back"),
                    tint = colors.onBackground,
                    size = 42.dp,
                    iconSize = 22.dp,
                    glass = true,
                )
                Text(
                    text = "关于",
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 15.dp)
                        .graphicsLayer {
                            alpha = actionBarTitleAlpha
                            translationY = (1f - actionBarTitleAlpha) * 7.dp.toPx()
                        },
                )
            }
        }
    }
}

@Composable
private fun DeviceInfoCard(info: HyperSonaDeviceInfo) {
    val colors = LocalTeakColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HyperCeilerAboutMetrics.CardMargin)
            .clip(TeakContinuousCornerShape(HyperCeilerAboutMetrics.CardRadius))
            .background(colors.surfaceContainer)
            .padding(bottom = 10.dp),
    ) {
        Text(
            text = info.deviceName,
            color = colors.onBackground,
            fontSize = 24.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
        )
        DeviceInfoLine(label = info.model, summary = "设备型号")
        DeviceInfoLine(label = info.androidVersion, summary = "Android 版本")
        DeviceInfoLine(label = info.osLabel, summary = "系统版本", bottomPadding = 10.dp)
    }
}

@Composable
private fun DeviceInfoLine(
    label: String,
    summary: String,
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val colors = LocalTeakColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 18.dp,
                end = 18.dp,
                top = 4.dp,
                bottom = 10.dp + bottomPadding,
            ),
    ) {
        Text(
            text = label,
            color = colors.onBackground,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = summary,
            color = colors.onBackground.copy(alpha = 0.40f),
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun AboutSectionLabel(text: String) {
    Text(
        text = text,
        color = LocalTeakColors.current.onBackgroundVariant,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 26.dp, bottom = 7.dp),
    )
}

@Composable
private fun AboutCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val colors = LocalTeakColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HyperCeilerAboutMetrics.CardMargin)
            .clip(TeakContinuousCornerShape(HyperCeilerAboutMetrics.CardRadius))
            .background(colors.surfaceContainer),
        content = content,
    )
}

@Composable
private fun AboutSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean = true,
) {
    val colors = LocalTeakColors.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.onBackground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = summary,
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            TeakSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag("about-glass-switch"),
            )
        }
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp)
                    .height(0.5.dp)
                    .background(colors.dividerLine),
            )
        }
    }
}

@Composable
private fun AboutActionRow(
    title: String,
    summary: String,
    icon: MfIconKind,
    onClick: () -> Unit,
    showDivider: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 18.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(TeakContinuousCornerShape(12.dp))
                    .background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                MfIcon(icon, null, tint = colors.primary, size = 20.dp)
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.onBackground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = summary,
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                )
            }
            MfIcon(
                MfIconKind.CHEVRON_RIGHT,
                null,
                tint = colors.onBackgroundVariant,
                size = 18.dp,
            )
        }
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 69.dp)
                    .height(0.5.dp)
                    .background(colors.dividerLine),
            )
        }
    }
}

@Composable
private fun AboutLinkRow(
    title: String,
    summary: String,
    icon: MfIconKind,
    onClick: () -> Unit,
    showDivider: Boolean = true,
) = AboutActionRow(
    title = title,
    summary = summary,
    icon = icon,
    onClick = onClick,
    showDivider = showDivider,
)

@Composable
private fun AboutInfoRow(
    title: String,
    summary: String,
    icon: MfIconKind,
    showDivider: Boolean = true,
) {
    val colors = LocalTeakColors.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(TeakContinuousCornerShape(12.dp))
                    .background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                MfIcon(icon, null, tint = colors.primary, size = 20.dp)
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.onBackground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = summary,
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                )
            }
        }
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 69.dp)
                    .height(0.5.dp)
                    .background(colors.dividerLine),
            )
        }
    }
}

@Composable
fun HyperSonaLogoMark(
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(TeakContinuousCornerShape(size * 0.29f))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF2F7CFF),
                        Color(0xFF21A7F5),
                        Color(0xFF16C6C0),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        MfIcon(
            kind = MfIconKind.MUSIC,
            contentDescription = "HyperSona",
            tint = Color.White,
            size = size * 0.54f,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(size * 0.15f)
                .size(size * 0.12f)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(Color(0xFFFFB55C)),
        )
    }
}
