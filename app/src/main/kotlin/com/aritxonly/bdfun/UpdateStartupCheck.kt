package com.aritxonly.bdfun

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.bdfun.infra.bili.update.GithubUpdateRepository
import kotlinx.coroutines.launch

/** 冷启动最多每日检查一次；失败不写检查时间，下次启动可重试。 */
internal fun ComponentActivity.checkUpdateOnStartup(onUpdate: (UpdateRelease) -> Unit) {
    if (BuildConfig.DEBUG) return
    val prefs = getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    if (System.currentTimeMillis() - prefs.getLong("last_check", 0) < 86_400_000) return
    lifecycleScope.launch {
        val result = GithubUpdateRepository().latest(BuildConfig.VERSION_NAME.startsWith("preview-"))
        if (result is Outcome.Success) {
            prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()
            val release = result.value ?: return@launch
            if (release.version.code > BuildConfig.VERSION_CODE && !isFinishing && !isDestroyed) {
                onUpdate(release)
            }
        }
    }
}
