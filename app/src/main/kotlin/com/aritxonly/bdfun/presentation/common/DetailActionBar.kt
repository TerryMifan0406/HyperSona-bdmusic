package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.material.TeakGlassRecipes
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.systemMaterial
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun DetailActionBar(content: @Composable RowScope.() -> Unit) {
    val shape = ContinuousCornerShape(23.dp)
    val recipe = TeakGlassRecipes.floatingNavigation(LocalTeakMaterialSpec.current.fineTuning)
    TeakGlassSurface(
        modifier = Modifier.width(164.dp).height(46.dp).systemMaterial(),
        shape = shape, recipe = recipe, backdrop = LocalTeakBackdrop.current,
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            content()
        }
    }
}

@Composable
internal fun RowScope.DetailBarAction(
    label: String, value: String, selected: Boolean = false, enabled: Boolean = true,
    icon: @Composable (Color) -> Unit, onClick: () -> Unit,
) {
    val haptics = rememberTeakHaptics()
    val colors = MiuixTheme.colorScheme
    val tint = if (selected) colors.primary else colors.onBackground
    Column(
        Modifier.weight(1f).fillMaxHeight().clickable(
            interactionSource = null, indication = null, enabled = enabled,
            onClickLabel = label, role = Role.Button,
        ) { haptics.tap(); onClick() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { icon(tint) }
        Text(value, color = tint, fontSize = 10.sp, lineHeight = 11.sp, maxLines = 1)
    }
}
