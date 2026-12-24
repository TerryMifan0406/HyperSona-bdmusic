package com.aritxonly.bdfun.ui

import android.content.Context
import android.content.Intent
import com.aritxonly.bdfun.data.LogCollector
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.icons.TeakIcons
import com.aritxonly.teakui.icons.lucide.Aperture
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Contacts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.teakui.material.TeakSlotButton
import com.aritxonly.teakui.modal.MiuixBottomSheet
import com.aritxonly.teakui.settings.TeakCheckbox
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class ShareContent(val text: String, val aid: Long, val epId: Long)

internal class SharePanel {
    var content by mutableStateOf<ShareContent?>(null)
        private set
    fun open(text: String, aid: Long = 0, epId: Long = 0) {
        content = ShareContent(text, aid, epId)
    }
    fun close() { content = null }
}

@Composable
internal fun rememberSharePanel(): SharePanel {
    val panel = remember { SharePanel() }
    ShareOverlay(panel)
    return panel
}

@Composable
private fun ShareOverlay(panel: SharePanel) {
    val content = panel.content ?: return
    TeakBareTheme(AppGraph.settings) { _, _ ->
        val context = LocalContext.current
        val owner = AppGraph.session.value?.mid ?: 0L
        var friends by remember(content) { mutableStateOf(false) }
        var closing by remember(content) { mutableStateOf(false) }
        var pendingSystemShare by remember(content) { mutableStateOf(false) }
        val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        MiuixBottomSheet(
            show = !friends && !closing, title = "分享", maxBodyHeight = 174.dp + inset,
            contentFadeHeight = 0.dp, onDismissRequest = { closing = true },
            onDismissFinished = {
                if (!friends && closing) {
                    val launch = pendingSystemShare
                    pendingSystemShare = false
                    panel.close()
                    if (launch) launchSystemShare(context, content.text)
                }
            },
        ) { padding ->
            val systemColor = when (LocalTeakThemeMode.current) {
                ThemeMode.Color -> Color.Black
                ThemeMode.Origin -> Color(0xFF3478F6)
                else -> Color(0xFFFF831A)
            }
            Row(Modifier.fillMaxWidth().padding(padding), horizontalArrangement = Arrangement.SpaceEvenly) {
                ShareOption("好友", MiuixIcons.Regular.Contacts, Color(0xFF24B96B)) {
                    if (owner > 0) friends = true else context.showToast("请先登录")
                }
                ShareOption("系统", TeakIcons.Aperture, systemColor) {
                    if (!closing && !friends) {
                        pendingSystemShare = true
                        closing = true
                    }
                }
            }
        }
        if (friends) key(AppGraph.session.identity) {
            if (owner <= 0) LaunchedEffect(Unit) { panel.close() }
            else FriendSheet(owner, content, panel::close)
        }
    }
}

// 等弹层完成退出，再从宿主窗口打开系统选择器，避免分享时触发播放器的自动画中画。
private fun launchSystemShare(context: Context, text: String) {
    val activity = context.findHostActivity()
    if (activity == null) {
        context.showToast("当前页面无法打开系统分享")
        return
    }
    activity.window.decorView.post {
        if (activity.isFinishing || activity.isDestroyed) return@post
        try {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text)
            val chooser = Intent.createChooser(send, "分享")
                .addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            activity.startActivity(chooser)
        } catch (error: RuntimeException) {
            LogCollector.record("SHARE", "chooser: ${error.javaClass.simpleName}")
            activity.showToast("无法打开系统分享")
        }
    }
}

@Composable
private fun ShareOption(label: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
    Column(
        Modifier.width(96.dp).clickable(interactionSource = null, indication = null,
            role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(54.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp), tint = Color.White)
        }
        Text(label, color = MiuixTheme.colorScheme.onSurface, fontSize = 14.sp, modifier = Modifier.padding(top = 7.dp))
    }
}

private data class Friend(val mid: Long, val name: String, val avatar: String)

@Composable
private fun FriendSheet(owner: Long, content: ShareContent, close: () -> Unit) {
    val chats = remember { AppGraph.messageSessionsStateHolder() }
    val follows = remember { AppGraph.relationFeedStateHolder(owner, false, false) }
    val send = remember { AppGraph.friendShareSender() }
    val inbox by chats.state.collectAsState()
    val relations by follows.state.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var selected by remember { mutableStateOf<Friend?>(null) }
    var sending by remember { mutableStateOf(false) }
    var show by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { chats.close(); follows.close() } }
    LaunchedEffect(Unit) { chats.load() }
    LaunchedEffect(Unit) { follows.fetch() }
    val friends = remember(inbox.sessions, relations.items) {
        (inbox.sessions.filter { !it.isSystem && it.sessionType == 1 }
            .map { Friend(it.talkerId, it.name, it.avatar) } +
            relations.items.filter { it.attribute == 6 }.map { Friend(it.mid, it.name, it.face) })
            .filter { it.mid > 0 && it.mid != owner }.distinctBy { it.mid }
    }
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    MiuixBottomSheet(
        show = show, title = "分享给好友", maxBodyHeight = 254.dp + inset,
        contentFadeHeight = 0.dp, allowDismiss = !sending,
        onDismissRequest = { show = false }, onDismissFinished = close,
        bottomBar = {
            FriendSendBar(selected, sending, show) { target ->
                sending = true
                scope.launch {
                    try {
                        if (send(target.mid, content.text, content.aid, content.epId)) {
                            context.showToast("已发送给${target.name}")
                            show = false
                        } else context.showToast("发送失败，请稍后重试")
                    } finally { if (show) sending = false }
                }
            }
        },
    ) { padding ->
        LazyRow(Modifier.fillMaxWidth().padding(padding), contentPadding = PaddingValues(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            items(friends, key = { it.mid }) { friend ->
                FriendCell(friend, selected?.mid == friend.mid, !sending) { checked ->
                    selected = if (checked) friend else null
                }
            }
            item {
                val busy = inbox.loading || relations.loading
                val error = inbox.error != null || relations.error != null
                val more = inbox.inboxCursor != null || relations.nextPage != null
                if (busy || error || more || friends.isEmpty()) {
                    FriendFooterCell(busy, error, more) {
                        if (inbox.error != null || inbox.inboxCursor != null) scope.launch { chats.loadFooter() }
                        if (relations.nextPage != null || relations.error != null) scope.launch { follows.fetch() }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendSendBar(selected: Friend?, sending: Boolean, show: Boolean, onSend: (Friend) -> Unit) {
    TeakSlotButton(
        enabled = selected != null && !sending && show,
        colors = if (selected == null) ButtonDefaults.buttonColors(
            disabledColor = MiuixTheme.colorScheme.surfaceContainerHigh,
        ) else ButtonDefaults.buttonColors(
            color = MiuixTheme.colorScheme.primary,
            disabledColor = MiuixTheme.colorScheme.primary,
            contentColor = MiuixTheme.colorScheme.onPrimary,
            disabledContentColor = MiuixTheme.colorScheme.onPrimary,
        ),
        cornerRadius = 20.dp,
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        onClick = { selected?.takeIf { !sending }?.let(onSend) },
    ) {
        Text(
            text = if (!show && sending) "已发送" else if (sending) "发送中…" else "发送",
            color = if (selected == null) MiuixTheme.colorScheme.onSurfaceVariantSummary
            else MiuixTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun FriendCell(friend: Friend, checked: Boolean, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Column(Modifier.width(80.dp).toggleable(
        value = checked, interactionSource = null, indication = null,
        enabled = enabled, role = Role.Checkbox,
    ) {
        onToggle(it)
    }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            MessageAvatar(friend.avatar, 56.dp)
            // 保留未选中状态，让组件能完整绘制勾选和取消动画。
            val scale = animateFloatAsState(if (checked) 1f else 0f, label = "好友勾选")
            TeakCheckbox(
                state = if (checked) ToggleableState.On else ToggleableState.Off,
                onClick = null, enabled = true, uncheckedBackground = Color.Transparent,
                modifier = Modifier.align(Alignment.BottomEnd).size(21.dp)
                    .clearAndSetSemantics {}.graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    },
            )
        }
        Text(friend.name.ifBlank { friend.mid.toString() }, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, start = 3.dp, end = 3.dp))
    }
}

@Composable
private fun FriendFooterCell(busy: Boolean, error: Boolean, more: Boolean, onClick: () -> Unit) {
    Text(
        text = when {
            busy -> "加载中…"
            error -> "重新加载"
            more -> "更多好友"
            else -> "暂无好友"
        },
        modifier = Modifier.clickable(enabled = !busy && (more || error), onClick = onClick).padding(20.dp),
    )
}
