package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.aritxonly.bdfun.data.SearchUser
import com.aritxonly.bdfun.data.VideoItem
import com.aritxonly.bdfun.feature.search.application.MusicSearchStateHolder
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings

@Composable
internal fun SearchOverlay(
    settings: SettingsBindings,
    submitted: String?,
    query: String = "",
    reveal: Float,
    onPickKeyword: (String) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onOpenUser: (SearchUser) -> Unit,
    controllerFactory: () -> com.aritxonly.bdfun.feature.search.application.SearchStateHolder,
    modifier: Modifier = Modifier,
    landingEntry: SearchLandingEntry = SearchLandingEntry(),
    wideResultsBar: (@Composable (@Composable () -> Unit) -> Unit)? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val controller = remember { MusicSearchStateHolder(context.applicationContext) }
    val content by controller.state.collectAsState()
    LaunchedEffect(submitted, landingEntry.retainedSubmitted) {
        controller.search(submitted ?: landingEntry.retainedSubmitted ?: "")
    }
    SearchRevealFrame(submitted, reveal, modifier) {
        MusicSearchOverlayContent(
            settings = settings,
            submitted = submitted,
            query = query,
            holder = controller,
            content = content,
            onPickKeyword = onPickKeyword,
            landingEntry = landingEntry,
        )
    }
}
