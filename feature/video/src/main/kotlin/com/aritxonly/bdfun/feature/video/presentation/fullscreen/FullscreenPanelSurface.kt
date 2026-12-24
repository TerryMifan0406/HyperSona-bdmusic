package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

val FullscreenOptionPanelFill = Color.White.copy(alpha = 0.055f)
internal val PanelContentHorizontalInset = 12.dp
internal val PanelContentVerticalInset = 10.dp

@Composable
internal fun PanelHeader(title: String, onClose: () -> Unit) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(interactionSource = null, indication = null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            CloseGlyph()
        }
    }
}

@Composable
internal fun PanelCard(
    title: String,
    maxContentHeight: androidx.compose.ui.unit.Dp? = null,
    centerVertically: Boolean = false,
    modifier: Modifier = Modifier.fillMaxSize(),
    edgeToEdgeContent: Boolean = false,
    headerActions: @Composable () -> Unit = {},
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {

    Column(modifier = modifier) {
        if (centerVertically) Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White.copy(alpha = 0.92f), fontSize = 16.sp,
                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            headerActions()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (maxContentHeight == null) Modifier.weight(1f) else Modifier.heightIn(max = maxContentHeight))
                .clip(RoundedCornerShape(16.dp))
                .background(FullscreenOptionPanelFill)
                .then(
                    if (edgeToEdgeContent) Modifier
                    else Modifier.padding(horizontal = PanelContentHorizontalInset, vertical = PanelContentVerticalInset),
                ),
            content = content,
        )
        if (centerVertically) Spacer(Modifier.weight(1f))
    }
}
