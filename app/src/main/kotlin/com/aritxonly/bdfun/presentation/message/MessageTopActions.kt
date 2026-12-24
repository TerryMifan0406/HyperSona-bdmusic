package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.navigation.TeakMorphMenuAnchor
import com.aritxonly.teakui.navigation.TeakMorphMenuHost
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.aritxonly.teakui.chrome.TeakTopGlassButton

/** 右上角操作放在 Activity 的 overlay 里：真玻璃必须在 backdrop 采集层之外，否则会 SIGSEGV。 */
@Composable
fun MessageTopActions(showContacts: Boolean = false) = com.aritxonly.teakui.chrome.TeakToolGroup {
    val MessagePageBus = LocalPageChromeState.current

    if (showContacts) {
        val navigate = messageRouteAction()
        TeakTopGlassButton(
            onClick = { navigate(Route.MessageTools("contacts")) },
            modifier = Modifier.semantics { contentDescription = "联系人" },
        ) { AppGlyph(teakIcons.ContactsBook, teakGlassGlyphColor(), size = TeakChromeDefaults.currentTopBarIconSize) }
    }
    TeakTopGlassButton(onClick = { MessagePageBus.requestReadAll() },
        modifier = Modifier.semantics { contentDescription = "全部已读" }) { MarkReadGlyph() }
    // 省略号改成收藏页同款的玻璃形变菜单：按钮矩形被吸进玻璃，菜单从按钮位置长出来。
    MessageMoreAnchor("更多消息操作")
}

@Composable
internal fun MessageMoreAnchor(label: String = "更多设置") {
    TeakMorphMenuAnchor(LocalPageChromeState.current.moreMenu) { onClick ->
        TeakTopGlassButton(
            onClick = onClick,
            modifier = Modifier.semantics { contentDescription = label },
        ) { ThreeDotsGlyph() }
    }
}
/**
 * 消息页“更多”的形变菜单宿主，必须放在 Activity 的 menuOverlay 槽里。
 *
 * 页面内容在 backdrop 采集树内，宿主必须在采集树外才能安全采样玻璃；菜单内容由页面
 * 通过 [PageChromePresentationState.moreMenuContent] 登记，撤场动画期间也一直留在组合里。
 */
@Composable
internal fun MessageInboxMorphMenuHost() {
    val chrome = LocalPageChromeState.current
    TeakMorphMenuHost(chrome.moreMenu) { dismiss ->
        val content = chrome.moreMenuContent
        if (content != null) content(dismiss)
    }
}
