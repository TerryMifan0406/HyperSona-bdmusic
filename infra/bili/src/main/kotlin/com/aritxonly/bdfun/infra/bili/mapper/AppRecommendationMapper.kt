package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.video.*
import com.aritxonly.bdfun.core.model.user.*
import com.aritxonly.bdfun.infra.bili.cancellableCatching
import com.aritxonly.bdfun.infra.bili.biliImage as image
import com.aritxonly.bdfun.infra.bili.biliAvatar as avatar
import com.aritxonly.bdfun.infra.bili.biliAidToBvid as aidToBvid
import com.aritxonly.bdfun.infra.bili.parseBiliCountText as parseCountText
import com.aritxonly.bdfun.infra.bili.parseBiliDurationText as parseDurationText
import org.json.JSONObject
import org.json.JSONArray

internal class AppRecommendationMapping(val items: List<VideoItem>, val rawCount: Int)

internal fun mapAppRecommendations(data: JSONObject, cleanHtml: (String) -> String): AppRecommendationMapping {
    val out = data.optJSONArray("items").objects().mapNotNull { raw ->
        val args = raw.optJSONObject("args")
            ?: cancellableCatching { JSONObject(raw.optString("args")) }.getOrNull()
            ?: JSONObject()
        val player = raw.optJSONObject("player_args")
        val goto = raw.s("card_goto").ifBlank { raw.s("goto") }
        if (!raw.isNull("ad_info") || (!raw.isNull("can_play") && raw.optInt("can_play") != 1)) {
            return@mapNotNull null
        }
        val param = raw.l("param")
        val episodeId = param.takeIf { goto == "bangumi" && it > 0L } ?: 0L
        val isVideoCard = goto == "av" || (goto.isEmpty() && raw.s("card_type").startsWith("small_cover"))
        if (!isVideoCard && episodeId == 0L) return@mapNotNull null

        val aid = player?.l("aid")?.takeIf { it > 0L }
            ?: param.takeIf { isVideoCard && it > 0L }
            ?: args.l("aid")
        val directBvid = raw.s("bvid").ifBlank { args.s("bvid") }
            .ifBlank { player?.s("bvid").orEmpty() }
        // 番剧以 ep_id 开详情。缺少 BV 的剧集也需要稳定的首页卡片键。
        val bvid = if (episodeId > 0L) "ep$episodeId" else directBvid.ifBlank { aidToBvid(aid) }
        if (bvid.isBlank() || (isVideoCard && aid <= 0L)) return@mapNotNull null
        val reason = raw.recommendationLabel()
        val uriDimension = readFeedUriDimension(raw.s("uri"))
        VideoItem(
            bvid = bvid,
            aid = aid,
            title = cleanHtml(raw.s("title")),
            cover = image(raw.s("cover"), 480),
            ownerName = args.s("up_name").ifBlank { args.s("name") }
                .ifBlank { raw.optJSONObject("desc_button")?.s("text").orEmpty() },
            ownerFace = avatar(args.s("up_face").ifBlank { args.s("face") }, 96),
            ownerMid = args.l("up_id").takeIf { it > 0 } ?: args.l("mid"),
            play = parseCountText(raw.s("cover_left_text_1")),
            danmaku = parseCountText(raw.s("cover_left_text_2")),
            duration = player?.optInt("duration", 0)
                ?.takeIf { it > 0 }
                ?: parseDurationText(raw.s("cover_right_text")),
            pubdate = 0,
            extras = VideoItemExtras(
                cid = player?.l("cid")?.takeIf { it > 0 } ?: 0,
                categoryName = args.s("tname").ifBlank { raw.s("tname") },
                appRecommendation = true,
                dislikeReasons = (raw.optJSONArray("three_point_v2").objects()
                .filter { it.s("type") == "dislike" }.flatMap { it.optJSONArray("reasons").objects() } +
                raw.optJSONObject("three_point")?.optJSONArray("dislike_reasons").objects())
                .map { RecommendationReason(it.l("id"), it.s("name")) }.distinctBy { it.id },
                reason = reason.takeUnless { it.isFollowLabel() }.orEmpty(),
                isFollowed = args.hasFollowFlag() || raw.hasFollowFlag() || reason.isFollowLabel(),
                recommendationEpisodeId = episodeId,
                isCharge = raw.hasChargeBadge(),
                videoDimension = VideoDimension(uriDimension.width, uriDimension.height),
            ),
        )
    }
    val rawCount = data.optJSONArray("items")?.length() ?: 0
    return AppRecommendationMapping(out, rawCount)
}

internal fun mapFeedVideos(data: JSONObject, key: String, parseVideo: (JSONObject) -> VideoItem?): List<VideoItem> =
    data.optJSONArray(key).objects().mapNotNull(parseVideo)

internal fun mapRelatedVideos(root: JSONObject, parseVideo: (JSONObject) -> VideoItem?): List<VideoItem> =
    root.optJSONArray("data").objects().mapNotNull(parseVideo)
