package com.aritxonly.bdfun.core.domain

/** 仅保存同一条流的完整签名地址，按原始 URL 精确匹配，不跨视频拼接域名和票据。 */
object PlaybackAlternates {
    private val tickets = linkedMapOf<String, String>()

    @Synchronized
    fun register(url: String, backup: String) {
        if (url == backup || backup.isBlank()) return
        tickets.remove(url)
        tickets[url] = backup
        while (tickets.size > 128) tickets.remove(tickets.keys.first())
    }

    @Synchronized
    fun lookup(url: String): String? = tickets[url]
}
