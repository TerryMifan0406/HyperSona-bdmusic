package com.aritxonly.bdfun

import android.os.Bundle
import com.aritxonly.bdfun.input.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import com.aritxonly.bdfun.ui.syncSystemBarIcons

class SettingsActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        setContent {
            val dark = when (AppGraph.settings.darkMode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) { syncSystemBarIcons(dark) }
            SettingsScreenRoute(this)
        }
    }
}
