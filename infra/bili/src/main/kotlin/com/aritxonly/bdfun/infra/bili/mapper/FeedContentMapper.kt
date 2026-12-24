package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import com.aritxonly.bdfun.core.model.feed.*
import com.aritxonly.bdfun.core.model.video.*
import com.aritxonly.bdfun.infra.bili.biliImage as image
import com.aritxonly.bdfun.infra.bili.biliAvatar as avatar
import com.aritxonly.bdfun.infra.bili.parseBiliCountText as parseCountText
import com.aritxonly.bdfun.infra.bili.parseBiliDurationText as parseDurationText
import com.aritxonly.bdfun.infra.bili.cancellableCatching

internal data class FeedContent(val title: String, val text: String, val images: Map<String, Double?>)

internal fun parseFeedContent(major: FeedMajor, desc: String): FeedContent {
    val opus = major.opus
    val article = major.article
    val common = major.common
    val pgc = major.pgc
    val live = major.live
    val medialist = major.medialist
    val courses = major.courses
    val music = major.music
    // 图文 opus：feed 在 itemOpusStyle 下把标题 / 正文放在 major.opus 里，
    // 只读 module_dynamic.desc 会出现“很多内容显示不出来”。
    val opusSummary = opus?.optJSONObject("summary")?.s("text").orEmpty()
    val title = opus?.s("title").orEmpty()
        .ifBlank { article?.s("title").orEmpty() }
        .ifBlank { common?.s("title").orEmpty() }
        .ifBlank { live?.s("title").orEmpty() }
        .ifBlank { medialist?.s("title").orEmpty() }
        .ifBlank { courses?.s("title").orEmpty() }
        .ifBlank { music?.s("title").orEmpty() }
    val text = desc
        .ifBlank { opusSummary }
        .ifBlank { article?.s("desc").orEmpty() }
        .ifBlank { common?.s("desc").orEmpty() }
        .ifBlank { common?.s("summary").orEmpty() }
        .ifBlank { pgc?.s("desc").orEmpty() }
        .ifBlank { medialist?.s("desc").orEmpty() }
        .ifBlank { music?.s("desc").orEmpty() }
    return FeedContent(title, text, feedImages(major))
}

/** 保留图片顺序与原图地址，另取宽高供列表选缩略图。 */
private fun feedImages(major: FeedMajor): Map<String, Double?> = buildMap {
    fun addImage(url: String, metadata: JSONObject? = null) {
        if (url.isBlank()) return
        val key = image(url, 0)
        val width = metadata?.optInt("width") ?: 0
        val height = metadata?.optInt("height") ?: 0
        val ratio = if (width > 0 && height > 0) width.toDouble() / height else null
        if (this[key] == null) put(key, ratio)
    }
    major.value?.optJSONObject("draw")?.optJSONArray("items")?.objects()?.forEach {
        addImage(it.s("src"), it)
    }
    major.opus?.optJSONArray("pics")?.objects()?.forEach {
        addImage(it.s("url"), it)
    }
    major.article?.optJSONArray("covers")?.let { covers ->
        for (i in 0 until covers.length()) {
            val value = covers.opt(i)
            val url = when (value) {
                is String -> value
                is JSONObject -> value.s("url")
                else -> ""
            }
            addImage(url)
        }
    }
    addImage(major.common?.s("cover").orEmpty())
    addImage(major.live?.s("cover").orEmpty())
    addImage(major.medialist?.s("cover").orEmpty())
    addImage(major.courses?.s("cover").orEmpty())
    addImage(major.music?.s("cover").orEmpty())
}
