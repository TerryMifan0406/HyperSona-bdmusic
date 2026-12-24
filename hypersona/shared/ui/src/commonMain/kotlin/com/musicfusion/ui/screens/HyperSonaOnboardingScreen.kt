package com.musicfusion.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.teak.LocalTeakColors
import com.musicfusion.ui.teak.TeakBackdropHandle
import com.musicfusion.ui.teak.TeakBackdropSourceHost
import com.musicfusion.ui.teak.TeakButton
import com.musicfusion.ui.teak.TeakButtonStyle
import com.musicfusion.ui.teak.TeakCard
import com.musicfusion.ui.teak.TeakContinuousCornerShape
import com.musicfusion.ui.teak.TeakIconPillButton
import kotlinx.coroutines.launch

private const val OnboardingPageCount = 3

@Composable
fun HyperSonaOnboardingScreen(
    versionName: String,
    storagePermissionGranted: Boolean,
    notificationPermissionGranted: Boolean,
    onRequestStoragePermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onFinish: () -> Unit,
    backdrop: TeakBackdropHandle? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    val pagerState = rememberPagerState { OnboardingPageCount }
    val scope = rememberCoroutineScope()
    val page = pagerState.currentPage

    TeakBackdropSourceHost(
        backdrop = backdrop,
        modifier = modifier.fillMaxSize().background(colors.background),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().testTag("hypersona-onboarding-screen"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 20.dp, end = 20.dp)
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (page > 0) {
                    TeakIconPillButton(
                        icon = MfIconKind.BACK,
                        contentDescription = "上一步",
                        onClick = { scope.launch { pagerState.animateScrollToPage(page - 1) } },
                        size = 44.dp,
                    )
                } else {
                    Spacer(Modifier.size(44.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "HYPERSONA  ·  $versionName",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (page == OnboardingPageCount - 1) "跳过" else "",
                    color = colors.onBackgroundVariant,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = page == OnboardingPageCount - 1, onClick = onFinish)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("onboarding-skip"),
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                userScrollEnabled = true,
                beyondViewportPageCount = 1,
            ) { index ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.weight(0.62f))
                        when (index) {
                            0 -> WelcomeIllustration()
                            1 -> FeatureOverview()
                            else -> PermissionOverview(
                                storageGranted = storagePermissionGranted,
                                notificationGranted = notificationPermissionGranted,
                                onRequestStoragePermission = onRequestStoragePermission,
                                onRequestNotificationPermission = onRequestNotificationPermission,
                            )
                        }
                        Spacer(Modifier.weight(0.52f))
                        val title = when (index) {
                            0 -> "让喜欢的音乐\n自然地流动"
                            1 -> "你的音乐，一处听遍"
                            else -> "准备好你的听歌体验"
                        }
                        AnimatedContent(
                            targetState = title,
                            transitionSpec = {
                                (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 5 }) togetherWith
                                    (fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 6 })
                            },
                            label = "onboarding-title",
                        ) { currentTitle ->
                            Text(
                                text = currentTitle,
                                color = colors.onBackground,
                                fontSize = 30.sp,
                                lineHeight = 38.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = when (index) {
                                0 -> "欢迎使用 HyperSona。熟悉的音乐服务与本地收藏，都能在这里继续播放。"
                                1 -> "聚合在线曲库与本地音乐，查看同步歌词、整理歌单，并在设备间保持播放体验。"
                                else -> "读取本地音乐用于浏览和播放；通知权限用于显示播放控制。两项都可以稍后再开。"
                            },
                            color = colors.onBackgroundVariant,
                            fontSize = 15.sp,
                            lineHeight = 23.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        )
                        Spacer(Modifier.weight(0.8f))
                    }
                }
            }

            Row(
                modifier = Modifier.padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                repeat(OnboardingPageCount) { index ->
                    val selected = index == page
                    val width by animateFloatAsState(
                        targetValue = if (selected) 24f else 7f,
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        label = "onboarding-page-indicator-$index",
                    )
                    Box(
                        Modifier
                            .size(width = width.dp, height = 7.dp)
                            .clip(CircleShape)
                            .background(if (selected) colors.primary else colors.onBackground.copy(alpha = 0.18f)),
                    )
                }
            }

            val actionLabel = when (page) {
                0 -> "开始了解"
                1 -> "继续设置权限"
                else -> "进入 HyperSona"
            }
            TeakButton(
                text = actionLabel,
                onClick = {
                    if (page < OnboardingPageCount - 1) {
                        scope.launch { pagerState.animateScrollToPage(page + 1) }
                    } else {
                        onFinish()
                    }
                },
                style = TeakButtonStyle.Primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
                    .testTag("onboarding-primary"),
            )
        }
    }
}

@Composable
private fun WelcomeIllustration() {
    val colors = LocalTeakColors.current
    var entered by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { entered = true }
    val pulse by animateFloatAsState(
        targetValue = if (entered) 1f else 0.84f,
        animationSpec = tween(950, easing = FastOutSlowInEasing),
        label = "welcome-icon-entrance",
    )
    Box(
        modifier = Modifier
            .size(216.dp)
            .graphicsLayer { scaleX = 0.88f + pulse * 0.12f; scaleY = 0.88f + pulse * 0.12f }
            .clip(TeakContinuousCornerShape(72.dp))
            .background(colors.primary.copy(alpha = 0.11f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OnboardingIconTile(MfIconKind.MUSIC, 72.dp)
                OnboardingIconTile(MfIconKind.ALBUM, 88.dp, emphasized = true)
            }
            Spacer(Modifier.height(12.dp))
            OnboardingIconTile(MfIconKind.PLAY, 48.dp)
        }
    }
}

@Composable
private fun FeatureOverview() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        FeatureRow(MfIconKind.MUSIC, "在线与本地", "常用音乐来源集中管理")
        FeatureRow(MfIconKind.LYRICS, "同步歌词", "跟随播放进度逐句呈现")
        FeatureRow(MfIconKind.PLAYLIST, "歌单与播放", "收藏、队列和多设备聆听")
    }
}

@Composable
private fun PermissionOverview(
    storageGranted: Boolean,
    notificationGranted: Boolean,
    onRequestStoragePermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        PermissionRow(
            icon = MfIconKind.LIBRARY,
            title = "本地音乐",
            detail = "浏览并播放设备中的音乐文件",
            granted = storageGranted,
            onRequest = onRequestStoragePermission,
            tag = "onboarding-storage-permission",
        )
        PermissionRow(
            icon = MfIconKind.MESSAGE,
            title = "播放通知",
            detail = "在通知栏显示播放状态和控制按钮",
            granted = notificationGranted,
            onRequest = onRequestNotificationPermission,
            tag = "onboarding-notification-permission",
        )
    }
}

@Composable
private fun PermissionRow(
    icon: MfIconKind,
    title: String,
    detail: String,
    granted: Boolean,
    onRequest: () -> Unit,
    tag: String,
) {
    val colors = LocalTeakColors.current
    TeakCard(
        color = colors.surfaceContainer.copy(alpha = if (colors.isDark) 0.72f else 0.82f),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OnboardingIconTile(icon, 46.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = colors.onBackground, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.height(3.dp))
                Text(detail, color = colors.onBackgroundVariant, fontSize = 12.sp, lineHeight = 17.sp)
            }
            if (granted) {
                Text("已允许", color = colors.primary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            } else {
                Text(
                    text = "允许",
                    color = colors.primary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onRequest)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("$tag-action"),
                )
            }
        }
    }
}

@Composable
private fun FeatureRow(icon: MfIconKind, title: String, detail: String) {
    val colors = LocalTeakColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TeakContinuousCornerShape(20.dp))
            .background(colors.surfaceContainer.copy(alpha = if (colors.isDark) 0.72f else 0.82f))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        OnboardingIconTile(icon, 46.dp)
        Column {
            Text(title, color = colors.onBackground, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(3.dp))
            Text(detail, color = colors.onBackgroundVariant, fontSize = 12.sp)
        }
    }
}

@Composable
private fun OnboardingIconTile(icon: MfIconKind, size: androidx.compose.ui.unit.Dp, emphasized: Boolean = false) {
    val colors = LocalTeakColors.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(TeakContinuousCornerShape(if (emphasized) 28.dp else 17.dp))
            .background(if (emphasized) colors.primary.copy(alpha = 0.2f) else colors.surfaceContainerHigh.copy(alpha = 0.8f)),
        contentAlignment = Alignment.Center,
    ) {
        MfIcon(
            kind = icon,
            contentDescription = null,
            tint = colors.primary,
            size = if (size >= 80.dp) 38.dp else if (size >= 64.dp) 32.dp else 22.dp,
        )
    }
}
