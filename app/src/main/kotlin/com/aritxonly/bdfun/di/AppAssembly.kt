package com.aritxonly.bdfun.di

import android.content.Context
import com.aritxonly.bdfun.data.BiliApi
import com.aritxonly.bdfun.data.SettingsStore

internal fun createAppContainer(context: Context): AppContainer {
    val app = context.applicationContext
    return AppContainer(BiliApi(app), SettingsStore(app), app)
}
