package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.ActivityPageSlots
import com.aritxonly.bdfun.ui.CacheTopActions
import com.aritxonly.bdfun.ui.CachePageMenu
import com.aritxonly.bdfun.ui.CacheBatchState
import com.aritxonly.bdfun.ui.CacheBatchOverlay
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.input.setContent
import androidx.activity.enableEdgeToEdge
import com.aritxonly.bdfun.ui.CacheScreen
import com.aritxonly.bdfun.ui.TeakActivityScaffold

/** 离线缓存列表。 */
class CacheActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        val settings = AppGraph.settings
        setContent {
            com.aritxonly.teakui.navigation.TeakMorphMenuProvider {
            val batch = androidx.compose.runtime.remember { CacheBatchState() }
            TeakActivityScaffold(
                settings = settings,
                onBack = { finish() },
                options = ActivityPageOptions(
                    title = "离线缓存",
                ),
                slots = ActivityPageSlots(topBarActions = { CacheTopActions() }, overlay = { CacheBatchOverlay(batch) }, menuOverlay = { CachePageMenu { batch.visible = true } }),
            ) {
                CacheScreen(AppGraph.videoCache, batch) { navigateToVideo(this@CacheActivity, it) }
            }
            }
        }
    }
}
