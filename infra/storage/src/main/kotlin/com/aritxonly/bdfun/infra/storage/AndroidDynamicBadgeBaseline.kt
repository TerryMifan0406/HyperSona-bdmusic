package com.aritxonly.bdfun.infra.storage

import android.content.Context

/** 基线只属于对应账号；空串表示已读后的基线尚待刷新。 */
class AndroidDynamicBadgeBaseline(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("dynamic_badge_baseline", Context.MODE_PRIVATE)
    fun read(mid: Long): String? = prefs.getString("mid_$mid", null)
    fun write(mid: Long, baseline: String) { prefs.edit().putString("mid_$mid", baseline).apply() }
}
