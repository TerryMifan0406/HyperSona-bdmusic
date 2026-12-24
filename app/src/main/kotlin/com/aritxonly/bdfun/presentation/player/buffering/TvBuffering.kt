package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TvBuffering(modifier: Modifier = Modifier, tvSize: Dp = 66.dp, showedText: Boolean = true, transferredBytes: () -> Long = { 0L }) {
    val ui = remember { TvBufferingPresentationStateHolder() }
    var bytesPerSecond by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val readBytes by androidx.compose.runtime.rememberUpdatedState(transferredBytes)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        var previous = readBytes()
        var previousTime = android.os.SystemClock.elapsedRealtime()
        while (true) {
            kotlinx.coroutines.delay(1000)
            val now = android.os.SystemClock.elapsedRealtime()
            val current = readBytes()
            bytesPerSecond = ((current - previous).coerceAtLeast(0) * 1000 / (now - previousTime).coerceAtLeast(1))
            previous = current
            previousTime = now
        }
    }
    BindTvBufferingDots(ui)
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TvBufferingVector(tvSize, ui)
        if (showedText) TvBufferingText(bytesPerSecond)
    }
}
@Composable
private fun TvBufferingText(bytesPerSecond: Long) {
    Spacer(Modifier.height(0.dp))
    Text(
        text = "正在缓冲... " + if (bytesPerSecond >= 1024 * 1024)
            String.format(java.util.Locale.US, "%.1f MB/S", bytesPerSecond / 1048576.0)
        else String.format(java.util.Locale.US, "%.1f KB/S", bytesPerSecond / 1024.0),
        color = Color.White,
        fontSize = 11.sp,
        style = androidx.compose.ui.text.TextStyle(
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.5f),
                offset = Offset(0f, 1.5f),
                blurRadius = 3f,
            ),
        ),
        modifier = Modifier.offset(y = 0.dp),
    )
}
