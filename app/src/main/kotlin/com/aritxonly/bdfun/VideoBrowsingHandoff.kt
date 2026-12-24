package com.aritxonly.bdfun

import android.content.Intent
import android.os.Binder
import android.os.Bundle
import java.lang.ref.WeakReference
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState

internal class VideoBrowsingHandoff private constructor(
    private var payload: Payload?,
) : Binder() {
    class Payload(val snapshot: VideoBrowsingState, val transitionParent: WeakReference<VideoActivity>?)

    companion object {
        private const val EXTRA_HANDOFF = "com.aritxonly.bdfun.BROWSING_HANDOFF"
        private const val STATE = "state"

        fun attach(intent: Intent, snapshot: VideoBrowsingState, transitionParent: VideoActivity? = null) {
            val payload = Payload(snapshot, transitionParent?.let { WeakReference(it) })
            intent.putExtra(EXTRA_HANDOFF, Bundle().apply { putBinder(STATE, VideoBrowsingHandoff(payload)) })
        }

        fun consume(intent: Intent): Payload? {
            val handoff = intent.getBundleExtra(EXTRA_HANDOFF)?.getBinder(STATE) as? VideoBrowsingHandoff
                ?: return null
            intent.removeExtra(EXTRA_HANDOFF)
            return handoff.payload.also { handoff.payload = null }
        }
    }
}
