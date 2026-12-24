package com.aritxonly.bdfun

import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.compose.ui.graphics.toArgb

/** 为厂商 Activity 转场维护窗口背景和退出状态。 */
abstract class VendorTransitionActivity : BdFunActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.ensure(applicationContext)
        syncOneTakeWindowBackground()
    }

    override fun onResume() {
        super.onResume()
        syncOneTakeWindowBackground()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        syncOneTakeWindowBackground()
    }

    internal fun usesDarkPageTheme(): Boolean = when (AppGraph.settings.darkMode) {
        1 -> false
        2 -> true
        else -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }

    internal fun oneTakeWindowBackgroundColor(): Int = appPageBackground(usesDarkPageTheme()).toArgb()

    internal fun syncOneTakeWindowBackground() {
        // 厂商合成器可能在 Compose 页面之外露出窗口底色。
        val color = oneTakeWindowBackgroundColor()
        if ((window.decorView.background as? ColorDrawable)?.color != color) {
            window.setBackgroundDrawable(ColorDrawable(color))
        }
    }

    override fun finish() {
        syncOneTakeWindowBackground()
        OplusOneTake.prepareFinish(this)
        super.finish()
    }

    override fun onDestroy() {
        OplusOneTake.targetDestroyed(this)
        super.onDestroy()
    }

    internal fun finishWithoutVendorTransition() { finishNow() }

    private fun finishNow() {
        super.finish()
    }
}
