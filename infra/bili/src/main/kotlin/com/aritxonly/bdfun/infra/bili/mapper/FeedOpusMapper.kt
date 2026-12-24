package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONArray
import org.json.JSONObject

internal data class FeedOpusContent(
    val title: String,
    val text: String,
    val images: Map<String, Double?>,
)

/** 动态详情接口对长文 opus 只返回带省略号的摘要；fold_action「全文」也会同时出现。 */
internal fun dynamicDetailNeedsOpusDetail(data: JSONObject): Boolean {
    val opus = data.optJSONObject("item")
        ?.optJSONObject("modules")
        ?.optJSONObject("module_dynamic")
        ?.optJSONObject("major")
        ?.optJSONObject("opus") ?: return false
    val fold = opus.optJSONArray("fold_action")
    val foldFull = fold != null && (0 until fold.length()).any { fold.optString(it) == "全文" }
    val summary = opus.optJSONObject("summary")?.s("text").orEmpty().trimEnd()
    return foldFull || summary.endsWith("...") || summary.endsWith("…")
}

/** 图文 opus 详情：动态详情接口只给摘要，长文正文必须在 `paragraphs` 里取全。 */
internal fun mapOpusDetail(data: JSONObject): FeedOpusContent? {
    val item = data.optJSONObject("item") ?: return null
    val modules = item.optJSONArray("modules")?.objects().orEmpty()
    val content = modules.firstOrNull { it.s("module_type") == "MODULE_TYPE_CONTENT" }
        ?.optJSONObject("module_content") ?: return null
    val title = modules.firstOrNull { it.s("module_type") == "MODULE_TYPE_TITLE" }
        ?.optJSONObject("module_title")?.s("text").orEmpty()
    val images = LinkedHashMap<String, Double?>()
    val text = content.optJSONArray("paragraphs")?.objects().orEmpty()
        .mapNotNull { paragraphText(it, images) }
        .joinToString("\n")
        .trimEnd()
    return FeedOpusContent(title, text, images)
}

private fun paragraphText(paragraph: JSONObject, images: MutableMap<String, Double?>): String? {
    var text = nodesText(paragraph.optJSONObject("text")?.optJSONArray("nodes"))
    if (text.isBlank()) text = nodesText(paragraph.optJSONObject("heading")?.optJSONArray("nodes"))
    if (text.isBlank()) text = paragraph.optJSONObject("code")?.s("content").orEmpty()
    if (text.isBlank()) text = listText(paragraph.optJSONObject("list"), images)
    if (text.isBlank()) text = childrenText(paragraph.optJSONObject("blockquote")?.optJSONArray("children"), images)
    if (text.isBlank()) text = linkText(paragraph.optJSONObject("link_card"))
    paragraph.optJSONObject("pic")?.let { addPic(it, images) }
    paragraph.optJSONObject("line")?.optJSONObject("pic")?.let { addPic(it, images) }
    return text.ifBlank { null }
}

private fun nodesText(nodes: JSONArray?): String =
    nodes?.objects().orEmpty().joinToString("") { node ->
        val word = node.optJSONObject("word")
        val rich = node.optJSONObject("rich")
        when (node.s("type")) {
            "TEXT_NODE_TYPE_WORD" -> word?.s("words").orEmpty()
            "TEXT_NODE_TYPE_RICH" -> rich?.s("text").orEmpty()
                .ifBlank { rich?.s("orig_text").orEmpty() }
            "TEXT_NODE_TYPE_FORMULA" -> node.optJSONObject("formula")?.s("latex_content").orEmpty()
            else -> word?.s("words").orEmpty().ifBlank { rich?.s("text").orEmpty() }
        }
    }

private fun listText(list: JSONObject?, images: MutableMap<String, Double?>): String {
    if (list == null) return ""
    val items = list.optJSONArray("items")?.objects().orEmpty()
    if (items.isNotEmpty()) {
        return items.mapNotNull { item ->
            nodesText(item.optJSONArray("nodes")).takeIf { it.isNotBlank() }
        }.joinToString("\n")
    }
    val children = list.optJSONArray("children")?.objects().orEmpty()
    return children.mapNotNull { child ->
        childrenText(child.optJSONArray("children"), images).takeIf { it.isNotBlank() }
    }.joinToString("\n")
}

private fun childrenText(children: JSONArray?, images: MutableMap<String, Double?>): String =
    children?.objects().orEmpty()
        .mapNotNull { paragraphText(it, images) }
        .joinToString("\n")

private fun linkText(linkCard: JSONObject?): String {
    val card = linkCard?.optJSONObject("card") ?: return ""
    val title = card.s("title")
    val desc = card.s("desc")
    return listOf(title, desc).filter { it.isNotBlank() }.joinToString("\n")
}

private fun addPic(pic: JSONObject, images: MutableMap<String, Double?>) {
    val nested = pic.optJSONArray("pics")
    if (nested != null) {
        nested.objects().forEach { addPic(it, images) }
    }
    val url = pic.s("url")
    if (url.isBlank()) return
    val width = pic.optInt("width")
    val height = pic.optInt("height")
    val ratio = if (width > 0 && height > 0) width.toDouble() / height else null
    val key = com.aritxonly.bdfun.infra.bili.biliImage(url, 0)
    if (images[key] == null) images[key] = ratio
}
