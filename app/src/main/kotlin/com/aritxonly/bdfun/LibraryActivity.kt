package com.aritxonly.bdfun

import android.os.Bundle
import com.aritxonly.bdfun.setSessionContent as setContent
import androidx.activity.enableEdgeToEdge
import com.aritxonly.bdfun.ui.LibraryPageShell

class LibraryActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        val settings = AppGraph.settings
        setContent {
            com.aritxonly.teakui.navigation.TeakMorphMenuProvider {
                LibraryPageShell(
                    context = this@LibraryActivity,
                    settings = settings,
                    title = "收藏",
                    fixedMode = 0,
                    onBack = { finish() },
                )
            }
        }
    }
}
