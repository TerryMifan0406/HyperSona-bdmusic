package com.aritxonly.bdfun

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.view.doOnLayout
import com.oplus.animation.OplusViewSeamless
import com.aritxonly.bdfun.ui.OneTakeAnchor
import java.lang.ref.WeakReference
import java.util.UUID

/** ColorOS supplies this SDK at runtime; the dependency is compile-only. */
internal object OplusOneTake {
    private const val TOKEN = "com.aritxonly.bdfun.OPLUS_ONE_TAKE"
    val isSupported: Boolean by lazy {
        try {
            OplusViewSeamless.getVersion() > OplusViewSeamless.OS_16_0_BASE
        } catch (_: LinkageError) { false } catch (_: RuntimeException) { false }
    }
    private class ReturnAnchor(
        val source: WeakReference<Activity>,
        val anchor: WeakReference<OneTakeAnchor>?,
        val initial: Rect,
        val targetClass: String?,
        var target: WeakReference<Activity>? = null,
    )
    private val returns = mutableMapOf<String, ReturnAnchor>()

    fun clearIntent(intent: Intent) { intent.removeExtra(TOKEN) }

    fun targetDestroyed(activity: Activity) {
        if (activity.isChangingConfigurations) return
        val token = activity.intent?.getStringExtra(TOKEN) ?: return
        val entry = returns[token] ?: return
        val target = entry.target?.get()
        if ((target === activity || target == null) && activity !== entry.source.get() &&
            activity.javaClass.name == entry.targetClass) returns.remove(token)
    }

    /** Called before finish, while the source card and its coordinates can still be checked. */
    fun prepareFinish(activity: Activity) {
        val token = activity.intent?.getStringExtra(TOKEN) ?: return
        val entry = returns[token] ?: return
        val target = entry.target?.get()
        if ((target != null && target !== activity) || activity === entry.source.get() ||
            activity.javaClass.name != entry.targetClass) return
        returns.remove(token)
        val source = entry.source.get()
        val current = entry.anchor?.get()?.screenRect()
        val valid = source != null && !source.isDestroyed && !source.isFinishing && current == entry.initial
        if (!valid) {
            try { OplusViewSeamless.setForceLeashAlphaOut(activity, true) }
            catch (_: LinkageError) {} catch (_: RuntimeException) {}
        }
    }

    fun start(
        activity: Activity, intent: Intent, card: TeakOneTake.CapturedCard,
        radius: Float, color: Int, realAnchor: WeakReference<OneTakeAnchor>?, initial: Rect,
        launched: () -> Unit, fallback: () -> Unit,
    ): Boolean {
        if (!isSupported || activity.isFinishing || activity.isDestroyed) return false
        val decor = activity.window.decorView as? ViewGroup ?: return false
        val location = IntArray(2)
        decor.getLocationOnScreen(location)
        val bounds = Rect(card.screenBounds).apply { offset(-location[0], -location[1]) }
        val view = ImageView(activity).apply {
            setImageBitmap(card.bitmap)
            scaleType = ImageView.ScaleType.FIT_XY
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val params = FrameLayout.LayoutParams(bounds.width(), bounds.height()).apply {
            leftMargin = bounds.left
            topMargin = bounds.top
        }
        try { decor.addView(view, params) } catch (_: RuntimeException) { return false }
        val token = UUID.randomUUID().toString()
        val entry = ReturnAnchor(WeakReference(activity), realAnchor, initial, intent.component?.className)
        var done = false
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                if (a === activity) view.postDelayed({ cleanup() }, 500)
            }
            fun cleanup() {
                if (done) return
                done = true
                (view.parent as? ViewGroup)?.removeView(view)
                activity.application.unregisterActivityLifecycleCallbacks(this)
                if (!activity.isDestroyed) returns.remove(token)
            }
            override fun onActivityDestroyed(a: Activity) {
                if (a === activity) cleanup()
                if (entry.target?.get() === a && !a.isChangingConfigurations) returns.remove(token)
            }
            override fun onActivityCreated(a: Activity, state: Bundle?) {
                if (a !== activity && a.javaClass.name == entry.targetClass && a.intent?.getStringExtra(TOKEN) == token) {
                    entry.target = WeakReference(a)
                }
            }
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, state: Bundle) {}
        }
        activity.application.registerActivityLifecycleCallbacks(callbacks)
        view.doOnLayout {
            if (done || activity.isFinishing || activity.isDestroyed || !view.isAttachedToWindow) {
                callbacks.cleanup()
                if (!activity.isFinishing && !activity.isDestroyed) fallback()
                return@doOnLayout
            }
            val bundle = openOptions(card.screenBounds, radius, color)
            val registered = if (bundle == null) false else try {
                OplusViewSeamless.setSeamlessView(view, activity, bundle, null)
            } catch (_: LinkageError) { false } catch (_: RuntimeException) { false }
            if (!registered || bundle == null) {
                callbacks.cleanup()
                fallback()
            } else {
                try {
                    intent.putExtra(TOKEN, token)
                    returns[token] = entry
                    activity.startActivity(intent, bundle)
                } catch (_: RuntimeException) {
                    returns.remove(token)
                    intent.removeExtra(TOKEN)
                    callbacks.cleanup()
                    fallback()
                    return@doOnLayout
                }
                launched()
            }
        }
        return true
    }

    private fun openOptions(rect: Rect, radius: Float, color: Int): Bundle? = try {
        Bundle().apply {
            putBoolean(OplusViewSeamless.VIEW_SEAMLESS_OPEN, true)
            putFloat(OplusViewSeamless.BUNDLE_RADIUS, radius)
            putInt(OplusViewSeamless.BUNDLE_COLOR, color)
            putParcelable(OplusViewSeamless.BUNDLE_RECT, rect)
            putBoolean(OplusViewSeamless.BUNDLE_ALPHA_OUT_ON_POSITION_CHANGE, true)
        }
    } catch (_: LinkageError) { null } catch (_: RuntimeException) { null }
}
