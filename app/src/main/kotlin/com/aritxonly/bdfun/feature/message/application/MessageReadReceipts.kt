package com.aritxonly.bdfun.feature.message.application

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class MessageReadReceipt(val sessionId: String, val revision: Long)

/**
 * 私信页把消息上报成已读之后，按会话 id 广播一次回执，消息列表据此原地清掉这一条的未读。
 * 私信页和消息列表分属两个 Activity，只能进程内共用这一份；版本号保证同一会话读两次也各触发一次。
 */
internal object MessageReadReceipts {
    private var revision = 0L
    private val mutable = MutableStateFlow<MessageReadReceipt?>(null)
    val latest = mutable.asStateFlow()

    fun markRead(sessionId: String) {
        if (sessionId.isEmpty()) return
        mutable.value = MessageReadReceipt(sessionId, ++revision)
    }

    /** 仅测试使用：把回执清空，避免用例之间互相影响。 */
    internal fun reset() {
        revision = 0L
        mutable.value = null
    }
}
