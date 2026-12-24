package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.chrome.TeakGlassBackButton

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme


@Composable
internal fun HomeTopBarLeft(content: HomeTopBarContent, search: HomeTopBarSearch, actions: HomeTopBarActions) {
    val searchActive = search.active
    val profile = content.profile
    val onCancelSearch = actions.onCancelSearch
    val onOpenProfile = actions.onOpenProfile
    Crossfade(
        targetState = searchActive,
        animationSpec = tween(durationMillis = 160),
        label = "left-slot",
    ) { searching ->
        if (searching) {
            // 搜索态和设置、收藏页共用当前主题的返回键尺寸。
            TeakGlassBackButton(
                onClick = onCancelSearch,
                revealed = true,
            )
        } else {
            val platformAvatar = content.platformAvatarUrl
            val platformLogo = content.platformLogoRes
            if (!platformAvatar.isNullOrBlank()) {
                TeakAvatar(faceUrl = platformAvatar, fallbackRes = platformLogo, onClick = onOpenProfile, size = 38.dp)
            } else if (platformLogo != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                        .clickable(onClick = onOpenProfile),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(platformLogo),
                        contentDescription = "当前平台账号",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                TeakAvatar(faceUrl = profile?.face, onClick = onOpenProfile, size = 38.dp)
            }
        }
    }
}
