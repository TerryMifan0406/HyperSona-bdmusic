package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.systemMaterial
import com.aritxonly.teakui.theme.TeakUiStyle
import coil.compose.AsyncImage
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 顶部头像：圆形裁切 + 细圈；未登录给占位图标。 */
@Composable
fun TeakAvatar(
    faceUrl: String?,
    fallbackRes: Int? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val colors = MiuixTheme.colorScheme
    val fallbackPainter = fallbackRes?.let { painterResource(it) }
    val isDark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    val surface = if (LocalTeakThemeMode.current == ThemeMode.Color && !TeakUiStyle.isClassic) {
        Modifier.systemMaterial().clip(CircleShape)
    } else {
        Modifier.clip(CircleShape).background(colors.surfaceContainerHigh)
            .border(1.dp, if (isDark) Color(0x22FFFFFF) else Color(0x66FFFFFF), CircleShape)
    }
    Box(
        modifier = modifier
            .size(size)
            .then(surface)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (!faceUrl.isNullOrBlank()) {
            AsyncImage(
                model = rememberImageRequest(faceUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = fallbackPainter,
                error = fallbackPainter,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (fallbackRes != null) {
            androidx.compose.foundation.Image(
                painter = painterResource(fallbackRes),
                contentDescription = "当前平台账号",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = teakIcons.ContactsCircle,
                contentDescription = "未登录",
                tint = colors.onBackgroundVariant,
                modifier = Modifier.size(size * 0.58f),
            )
        }
    }
}
