package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.feature.settings.application.CdnSettingsStateHolder
import com.aritxonly.bdfun.feature.settings.application.CdnSettingsUiState

internal enum class SettingsDestination { Update, Discussion, QqGroup, Changelog, Help, Onboarding, Donation, Credits, UserNotice, Project, Logs, LivePreview, Lyrics, Quality }
internal class SettingsNavigation(
    val onBack: () -> Unit, val onLogout: () -> Unit,
    val onAbout: (SettingsDestination) -> Unit, val onDeveloper: (String) -> Unit, val onNotify: (String) -> Unit,
)
internal class SettingsDependencies(val createCdn: () -> CdnSettingsStateHolder,
    val mineLayout: com.aritxonly.bdfun.core.application.MineLayoutStateHolder,
    val recommendation: com.aritxonly.bdfun.core.application.RecommendationOptimizer)
internal class SettingsPageRuntime(
    val settings: SettingsBindings, val cdn: CdnSettingsStateHolder, val cdnState: CdnSettingsUiState,
    val navigation: SettingsNavigation, val scope: kotlinx.coroutines.CoroutineScope, val onPickWallpaper: () -> Unit,
    val mineLayout: com.aritxonly.bdfun.core.application.MineLayoutStateHolder,
    val extensions: Map<String, @androidx.compose.runtime.Composable (com.aritxonly.bdfun.core.model.settings.Setting) -> Unit> = emptyMap(),
)
