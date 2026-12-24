package com.aritxonly.bdfun.navigation

import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.util.Log

internal object VivoSharedViewTransition {
    private const val TAG = "TeakOneTake"

    val isVivoDevice: Boolean
        get() = isVivoBrand(Build.BRAND) || isVivoBrand(Build.MANUFACTURER)

    fun prepare(
        routeIntent: Intent,
        thumbnail: Bitmap,
        screenBounds: Rect,
        windowBounds: Rect,
        radiusPx: Float,
        backgroundColor: Int,
    ): Pair<Intent, ActivityOptions>? {
        // The optional vendor AAR is not part of the core build. Returning null
        // keeps the normal activity transition path intact when it is absent.
        return null
    }

    internal fun isVivoBrand(value: String): Boolean =
        value.equals("vivo", ignoreCase = true) || value.equals("iQOO", ignoreCase = true)

    internal fun usesWindowBounds(metadata: String?): Boolean {
        val token = metadata?.split('|', limit = 3)?.getOrNull(1)?.trim()
        return when {
            token.equals("WINDOW", ignoreCase = true) -> true
            token.equals("SCREEN", ignoreCase = true) -> false
            else -> metadata?.contains("WINDOW", ignoreCase = true) == true
        }
    }
}
