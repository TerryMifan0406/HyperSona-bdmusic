package com.aritxonly.bdfun.ui

import android.content.Context

internal fun libraryAutoContinue(context: Context, mode: Int): Boolean =
    context.getSharedPreferences("library_playback", Context.MODE_PRIVATE)
        .getBoolean("auto_continue_$mode", true)

internal fun setLibraryAutoContinue(context: Context, mode: Int, enabled: Boolean) {
    context.getSharedPreferences("library_playback", Context.MODE_PRIVATE).edit()
        .putBoolean("auto_continue_$mode", enabled).apply()
}
