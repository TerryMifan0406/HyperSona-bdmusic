package com.aritxonly.bdfun.infra.storage.rollout

import android.content.Context
import com.aritxonly.bdfun.core.domain.rollout.CachedRemoteSettings
import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsStore
import com.aritxonly.bdfun.core.domain.rollout.SETTINGS_ROLLOUT_BUCKETS
import kotlin.random.Random

class AndroidRemoteSettingsStore(context: Context) : RemoteSettingsStore {
    private val prefs = context.getSharedPreferences("remote_settings", Context.MODE_PRIVATE)
    override val bucket: Int by lazy {
        (prefs.all["bucket"] as? Int)?.takeIf { it in 0 until SETTINGS_ROLLOUT_BUCKETS }
            ?: Random.nextInt(SETTINGS_ROLLOUT_BUCKETS).also { prefs.edit().putInt("bucket", it).apply() }
    }

    override fun read(): CachedRemoteSettings? {
        val values = prefs.all
        val content = values["content"] as? String ?: return null
        val timestamp = (values["fetched_at"] as? Long)?.takeIf { it > 0L } ?: return null
        return CachedRemoteSettings(content, timestamp)
    }

    override fun write(value: CachedRemoteSettings) {
        prefs.edit().putString("content", value.content).putLong("fetched_at", value.fetchedAtMillis).apply()
    }
}
