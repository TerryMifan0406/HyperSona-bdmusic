package com.aritxonly.bdfun

import com.aritxonly.bdfun.ui.ActivityDiscOptions
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.ActivityPageSlots

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.theme.LocalTeakContentColors
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.ui.CommentEditorScrim
import com.aritxonly.bdfun.ui.CommentReplyBar
import com.aritxonly.bdfun.ui.CommentThreadBackdropLayers
import com.aritxonly.bdfun.ui.CommentThreadOverlaySlot
import com.aritxonly.bdfun.ui.LocalVideoPageState
import com.aritxonly.bdfun.ui.TeakActivityScaffold

@Composable
internal fun FeedDetailContent(
    dynamic: FeedItem, onBack: () -> Unit,
    commentRoot: Long = 0L, commentTarget: Long = 0L,
) {
    val context = LocalContext.current
    val runtime = rememberFeedDetailRuntime(dynamic)
    val controller = runtime.controller
    val snapshot by key(controller) { controller.state.collectAsState() }
    LaunchedEffect(controller) { controller.load() }
    LaunchedEffect(controller, snapshot.detail.mid, snapshot.detail.ipLocation) { controller.loadIpLocation() }
    val actions = remember(runtime, context) { FeedDetailActions(controller, runtime.scope, context) }
    var commentScrollRequest by remember { mutableIntStateOf(0) }
    val pageScope = rememberCoroutineScope()
    val pageState = remember { AppGraph.videoPageState(pageScope) }
    // 楼中楼的页面级覆盖宿主：动态详情的评论页和视频页共用同一套顶层渲染。
    val commentThreadOverlayHost = remember { com.aritxonly.bdfun.ui.CommentThreadOverlayHost() }
    CompositionLocalProvider(
        LocalVideoPageState provides pageState,
        com.aritxonly.bdfun.ui.LocalCommentThreadOverlayHost provides commentThreadOverlayHost,
    ) {
        TeakActivityScaffold(
            settings = AppGraph.settings,
            onBack = onBack,
            options = ActivityPageOptions(
                title = "动态详情",
                customMorphMenuHost = true,
            ),
            disc = ActivityDiscOptions(
                discLift = com.aritxonly.bdfun.ui.BackgroundDiscDockLift,
                discEndPadding = 0.dp,
            ),
            slots = ActivityPageSlots(
                bottomShade = false,
                topOverlay = {
                    CommentThreadBackdropLayers(pageState.commentThreadVisible, thread = { CommentThreadOverlaySlot() }) {
                        PageBottomShade(AppGraph.settings, background = LocalTeakContentColors.current.background)
                        // 编辑中铺一层全屏点击层：点页面任何位置都先收起输入框，和视频页一致。
                        CommentEditorScrim(pageState.replyEditing, pageState.replyAuxiliary) { pageState.dismissReply++ }
                        CommentReplyBar(
                            modifier = Modifier.align(Alignment.BottomCenter),
                            expandedVideoStyle = true,
                            showSyncToDynamic = false,
                            collapsedAction = { FeedDetailActionBar(snapshot, actions) { commentScrollRequest++ } },
                        )
                        com.aritxonly.teakui.navigation.LocalTeakMorphMenu.current?.let {
                            com.aritxonly.teakui.navigation.TeakMorphMenuOverlay(it)
                        }
                    }
                },
            ),
        ) {
            // 和视频详情同款平铺底色：评论区、折叠回复的分组灰都基于这份白色，
            // 不然页面会落回外壳的 grouped 灰，折叠回复和背景同色看不见。
            Box(Modifier.fillMaxSize().background(LocalTeakContentColors.current.background)) {
                FeedDetailScreen(
                    snapshot = snapshot, actions = actions, onBack = onBack,
                    commentRoot = commentRoot, commentTarget = commentTarget, commentScrollRequest = commentScrollRequest,
                )
                // 底色进入页面采样层，顶栏仍在其上绘制并渐进模糊；标题和列表位置保持不变。
                val progress = commentThreadOverlayHost.backdropProgress
                if (progress > 0f) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        translationY = (1f - progress.coerceIn(0f, 1f)) * size.height
                    }.background(LocalTeakContentColors.current.background))
                }
            }
        }
    }
}
