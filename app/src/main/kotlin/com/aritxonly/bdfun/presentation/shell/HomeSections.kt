package com.aritxonly.bdfun

/** 顶栏与 pager 共享同一份顺序，新增入口不改变旧频道下标。 */
internal val HomeSectionTitles = com.aritxonly.bdfun.core.domain.HomeChannelPolicy.defaultOrder.mapNotNull { key ->
    com.aritxonly.bdfun.core.model.home.HomeChannel.entries.firstOrNull { it.key == key }?.title
}
