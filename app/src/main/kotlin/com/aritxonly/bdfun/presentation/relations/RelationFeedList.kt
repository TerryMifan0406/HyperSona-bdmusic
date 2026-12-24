package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.theme.TeakUiStyle

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.ui.*
import com.aritxonly.teakui.chrome.*
import com.aritxonly.teakui.chrome.TeakListDivider
import com.aritxonly.teakui.navigation.TeakPagerTabs
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

import com.aritxonly.bdfun.feature.relations.application.*

@Composable
internal fun RelationFeedList(runtime: RelationScreenRuntime) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val controller = runtime.controller
    val state = runtime.state
    val listState = runtime.listState
    val scope = runtime.scope
    val title = runtime.title
    val fans = runtime.fans
    val order = runtime.order
    val frequent = order.frequent
    val currentMid = runtime.currentMid
    val onOpenSpace = runtime.onOpenSpace
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
        // 和消息页会话列表一致：左右 16dp 由列表统一给，行内不再加边距。
        contentPadding = PaddingValues(start = TeakUiStyle.design.contentInset(16.dp), end = TeakUiStyle.design.contentInset(16.dp),
            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 8.dp,
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp),
    ) {
        item("title") { TeakLargeTitle(title = title); Spacer(Modifier.height(16.dp)) }
        if (!fans) item("order") {
            TeakPagerTabs(options = listOf("最近关注", "最常访问"), selected = if (frequent) 1 else 0,
                onSelect = { order.frequent = it == 1 }, itemWidth = 96.dp,
                plain = false, backdrop = null,
                modifier = Modifier.padding(bottom = 12.dp))
        }
        if (state.total > 0) item("total") {
            Text("共 ${state.total} 人", color = colors.onBackgroundVariant, fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 12.dp))
        }
        itemsIndexed(state.items, key = { _, user -> user.mid }) { index, user ->
            if (!fans && user.attribute == null && user.mid != currentMid) {
                LaunchedEffect(controller, user.mid, state.loading) {
                    if (!state.loading) controller.resolveMissingRelation(user.mid)
                }
            }
            Column(Modifier.fillMaxWidth()) {
                RelationUserRow(user, user.mid in state.busyUsers, showAction = user.mid != currentMid,
                        onOpen = {
                            onOpenSpace(user.mid)
                        },
                        onFollow = {
                            scope.launch { controller.changeFollow(user)?.let(context::showToast) }
                        })
                if (index < state.items.lastIndex) {
                    TeakListDivider(Modifier.fillMaxWidth())
                }
            }
        }
        item("footer") { RelationFooter(controller, state, fans, scope) }
    }
}
