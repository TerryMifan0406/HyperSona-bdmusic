package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.domain.PortraitBatch
import com.aritxonly.bdfun.core.model.video.VideoItem
import org.json.JSONObject

internal fun readPortraitBatch(data: JSONObject, cursor: Long): PortraitBatch {
    val rows = data.optJSONArray("items") ?: return PortraitBatch(emptyList(), cursor)
    var next = cursor
    val videos = buildList {
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            next = maxOf(next, row.optLong("idx"))
            if (row.optString("card_goto") != "vertical_av" || row.has("ad_info") && !row.isNull("ad_info")) continue
            val size = row.optJSONObject("dimension") ?: continue
            val w = size.optInt("width")
            val h = size.optInt("height")
            if (minOf(w, h) <= 0 || (if (size.optInt("rotate") % 180 == 0) h <= w else w <= h)) continue
            val stat = row.optJSONObject("stat") ?: continue
            val owner = row.optJSONObject("owner") ?: continue
            val id = row.optString("bvid")
            if (!id.startsWith("BV") || stat.optLong("aid") <= 0L) continue
            add(VideoItem(id, stat.optLong("aid"), row.optString("title"), row.optString("cover"),
                owner.optString("name"), owner.optString("face"), owner.optLong("mid"),
                stat.optLong("view"), stat.optLong("danmaku"), row.optInt("duration"), row.optLong("pubdate")))
        }
    }
    return PortraitBatch(videos.distinctBy { it.bvid }, next)
}
