package com.aritxonly.bdfun

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.LyricsSettingsScreen
import com.aritxonly.bdfun.ui.TeakActivityScaffold

/** 从播放器歌词页右上角进入的独立歌词设置页，返回后回到正在播放。 */
class LyricsSettingsActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        val settings = AppGraph.settings
        setContent {
            TeakActivityScaffold(
                settings = settings,
                onBack = { finish() },
                options = ActivityPageOptions(title = "歌词"),
            ) {
                LyricsSettingsScreen()
            }
        }
    }
}
