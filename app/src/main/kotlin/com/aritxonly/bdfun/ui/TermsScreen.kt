package com.aritxonly.bdfun.ui

/** 兼容旧引用：开始页弹层已改为直接读取分节的 USER_NOTICE_SECTIONS。 */
internal val TERMS_SECTIONS: List<String> = USER_NOTICE_SECTIONS.map { "${it.title}\n${it.body}" }
