package com.aritxonly.bdfun.feature.home.presentation

import com.aritxonly.teakui.chrome.TeakGlass
import com.aritxonly.teakui.chrome.TeakLoadingIndicator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.HomeFeedStatus(
    state: HomeFeedState, scope: kotlinx.coroutines.CoroutineScope, host: HomePresentationHost,
) {
    val colors = MiuixTheme.colorScheme
    // 首屏指示器在网格之外，Compose 不会用加载占位项来计算第一张卡的位置。
    if (state.loading && state.videos.isEmpty()) {
        Box(Modifier.align(Alignment.Center)) { TeakLoadingIndicator(label = "正在加载…") }
        return
    }

        state.error?.let { message ->
            if (state.videos.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(text = message, color = colors.onBackgroundVariant, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    TeakGlass(
                        modifier = Modifier.height(34.dp),
                        shape = Capsule(),
                        onClick = { scope.launch { state.refresh() } },
                    ) {
                        Text(
                            text = "重试",
                            color = colors.primary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 18.dp).align(Alignment.Center),
                        )
                    }
                }
            }
        }
}
