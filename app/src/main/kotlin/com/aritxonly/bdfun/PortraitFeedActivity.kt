package com.aritxonly.bdfun

/** 独立任务栈条目，复用视频页的生命周期、音频焦点和画中画管理。 */
class PortraitFeedActivity : VideoActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        // 屏蔽竖屏模式后这条入口不可达：立刻退出，不再创建信息流。
        if (AppGraph.settings.portraitModeDisabled) finish()
    }
}
