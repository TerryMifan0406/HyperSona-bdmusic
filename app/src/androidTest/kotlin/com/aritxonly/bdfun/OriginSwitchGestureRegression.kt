package com.aritxonly.bdfun

import android.app.Instrumentation
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import com.aritxonly.teakui.TeakSwitch
import com.aritxonly.teakui.TeakUITheme
import com.aritxonly.teakui.ThemeMode

internal fun showOriginSwitchRtl(activity: SettingsActivity, onChange: (Boolean) -> Unit) {
    activity.setContent {
        TeakUITheme(ThemeMode.Origin, dark = false) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                var checked by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    TeakSwitch(checked, {
                        checked = it
                        onChange(it)
                    }, Modifier.semantics { contentDescription = "独立开关" })
                }
            }
        }
    }
}

internal fun swipeOriginSwitch(
    instrument: Instrumentation,
    x: Float,
    y: Float,
    deltaDp: Float,
    cancelled: Boolean = false,
    whileHeld: (() -> Unit)? = null,
) {
    val delta = deltaDp * instrument.targetContext.resources.displayMetrics.density
    val down = SystemClock.uptimeMillis()
    var lastX = x
    fun touch(action: Int) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, lastX, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        try { check(instrument.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
    }
    touch(MotionEvent.ACTION_DOWN)
    try {
        for (step in 1..8) {
            SystemClock.sleep(25)
            lastX = x + delta * step / 8
            touch(MotionEvent.ACTION_MOVE)
            if (step == 5) whileHeld?.invoke()
        }
    } finally {
        touch(if (cancelled) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP)
    }
}
