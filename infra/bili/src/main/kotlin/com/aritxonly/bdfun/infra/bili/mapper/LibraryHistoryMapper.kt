package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.video.*
import com.aritxonly.bdfun.core.model.library.*
import com.aritxonly.bdfun.core.model.user.*
import com.aritxonly.bdfun.core.domain.relationNextPage
import com.aritxonly.bdfun.core.domain.resolveCloudResumePositionMs
import com.aritxonly.bdfun.infra.bili.biliImage as image
import com.aritxonly.bdfun.infra.bili.biliAvatar as avatar
import com.aritxonly.bdfun.infra.bili.parseBiliDurationText as parseDurationText
import org.json.JSONObject

internal fun mapHistoryPage(data: JSONObject): HistoryPage {
    val items = data.optJSONArray("list").objects().mapNotNull { item ->
        val history = item.optJSONObject("history") ?: return@mapNotNull null
        val bvid = history.s("bvid")
        if (bvid.isBlank()) return@mapNotNull null
        val stat = item.optJSONObject("stat") ?: item.optJSONObject("videos")
        HistoryItem(
            bvid = bvid,
            title = item.s("title"),
            cover = image(item.s("cover"), 420),
            author = item.s("author_name"),
            viewedAt = item.l("view_at"),
            progress = item.optInt("progress", 0),
            duration = item.optInt("duration", 0),
            metrics = HistoryVideoMetrics(
                play = stat?.optInt("view", 0) ?: 0,
                danmaku = stat?.optInt("danmaku", 0) ?: 0,
                isCharge = item.hasChargeBadge(),
            ),
            source = HistoryItemSource(
                aid = history.l("oid"),
                cid = history.l("cid").coerceAtLeast(0L),
                business = history.s("business"),
                epId = history.l("epid"),
                historyKid = item.l("kid"),
            ),
        )
    }
    val cursor = data.optJSONObject("cursor")
    val cursorHasMore = cursor?.optBoolean("has_more", false) == true ||
        cursor?.optInt("has_more", 0) == 1 ||
        data.optBoolean("has_more", false)
    return HistoryPage(
        items = items,
        max = cursor?.l("max") ?: 0L,
        viewAt = cursor?.l("view_at") ?: items.lastOrNull()?.viewedAt ?: 0L,
        business = cursor?.s("business").orEmpty(),
        hasMore = cursorHasMore || (data.optJSONArray("list")?.length() ?: 0) >= 20,
    )
}

internal fun describeHistoryCursor(data: JSONObject): String {
    val cursor = data.optJSONObject("cursor")
    return "cursorMax=${cursor?.l("max")} cursorViewAt=${cursor?.l("view_at")} " +
        "cursorHasMore=${cursor?.opt("has_more")}"
}

internal fun mapLibraryVideoStats(root: JSONObject): Triple<Long, Long, Boolean>? {
    val data = root.optJSONObject("data") ?: return null
    val stat = data.optJSONObject("stat") ?: return null
    return Triple(stat.l("view"), stat.l("danmaku"), data.hasChargeBadge())
}

internal fun mapWatchLater(data: JSONObject): List<HistoryItem> =
    data.optJSONArray("list").objects().mapNotNull { item ->
        val bvid = item.s("bvid")
        if (bvid.isBlank()) return@mapNotNull null
        val stat = item.optJSONObject("stat")
        HistoryItem(
            bvid = bvid,
            title = item.s("title"),
            cover = image(item.s("pic"), 420),
            author = item.optJSONObject("owner")?.s("name").orEmpty(),
            viewedAt = item.l("add_at"),
            progress = item.optInt("progress", 0),
            duration = item.optInt("duration", 0),
            metrics = HistoryVideoMetrics(
                play = stat?.optInt("view", 0) ?: 0,
                danmaku = stat?.optInt("danmaku", 0) ?: 0,
                isCharge = item.hasChargeBadge(),
            ),
            source = HistoryItemSource(
                aid = item.l("aid"),
                cid = item.l("cid").coerceAtLeast(0L),
            ),
        )
    }

internal fun mapCloudResumePositionMs(data: JSONObject, cid: Long, durationSec: Int): Long =
    resolveCloudResumePositionMs(data.l("last_play_cid"), cid, data.l("last_play_time"), durationSec)
