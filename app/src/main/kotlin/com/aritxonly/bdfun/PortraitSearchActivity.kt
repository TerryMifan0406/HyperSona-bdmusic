package com.aritxonly.bdfun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.HomeTopBar
import com.aritxonly.bdfun.ui.HomeTopBarActions
import com.aritxonly.bdfun.ui.HomeTopBarContent
import com.aritxonly.bdfun.ui.HomeTopBarSearch
import com.aritxonly.bdfun.ui.SearchOverlay
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.teakui.chrome.LocalTopBarScrollProgress
import com.aritxonly.teakui.chrome.LocalTeakPageScrollState
import com.aritxonly.teakui.chrome.ProgressiveTopBarMaterial
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState
import com.aritxonly.teakui.material.LocalTeakBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 竖屏模式里的搜索页：和首页进入的搜索页同一套结构——
 * 正文（落地页/结果页）铺满整屏并在顶栏下面，顶栏用同一条 [HomeTopBar]，
 * 外面包同一层 [ProgressiveTopBarMaterial]，所以返回键的玻璃只随正文滚动出现。
 */
class PortraitSearchActivity : VendorTransitionActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        // 竖屏模式原入口继续受设置控制；首页原生锚点转场可独立打开此搜索页。
        if (AppGraph.settings.portraitModeDisabled && !intent.getBooleanExtra(EXTRA_HOME_TRANSITION, false)) {
            finish()
            return
        }
        val settings = AppGraph.settings
        setContent {
            TeakBareTheme(settings) { _, _ -> PortraitSearch(settings, ::finish) }
        }
    }

    companion object {
        const val EXTRA_HOME_TRANSITION = "search_home_transition"
    }
}

@Composable
private fun PortraitSearch(settings: SettingsBindings, dismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf<String?>(null) }
    val pageScroll = rememberTeakPageScrollState()
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = {
        val word = query.trim()
        if (word.isNotEmpty()) {
            settings.addSearchHistory(word)
            submitted = word
            keyboard?.hide()
        }
    }
    Box(Modifier.fillMaxSize().background(colors.background)) {
        // 正文铺满整屏：落地页/结果页的顶部留白本来就按「顶栏盖在上面」算，
        // 不能把它塞到顶栏下面的 Column 里，否则上面会空出整条顶栏的高度。
        CompositionLocalProvider(
            LocalTeakBackdrop provides null,
            LocalTeakPageScrollState provides pageScroll,
            LocalTopBarScrollProgress provides pageScroll.materialProgress,
        ) {
            SearchOverlay(
                settings = settings,
                submitted = submitted,
                query = query,
                reveal = 1f,
                onPickKeyword = { word -> query = word; submitted = word },
                onOpenVideo = { navigateToVideo(context, it) },
                onOpenUser = { navigateToSpace(context, it.mid) },
                controllerFactory = AppGraph::searchStateHolder,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // 顶栏最后画、盖在正文上：材质进度取自正文滚动，静止时返回键只有箭头。
        ProgressiveTopBarMaterial(scrollProgress = pageScroll.materialProgress) {
            HomeTopBar(
                content = HomeTopBarContent(profile = null),
                search = HomeTopBarSearch(
                    active = true,
                    query = query,
                    reveal = 1f,
                    resultsVisible = submitted != null,
                    autoFocus = true,
                ),
                actions = HomeTopBarActions(
                    onSearch = {},
                    onOpenMessages = {},
                    onOpenProfile = {},
                    onQueryChange = { query = it; submitted = null },
                    onSubmitSearch = { submit() },
                    onCancelSearch = dismiss,
                    onClearQuery = { query = ""; submitted = null },
                    onOpenSearchPage = { submitted = null },
                ),
                tabs = null,
                modifier = Modifier,
            )
        }
    }
}
