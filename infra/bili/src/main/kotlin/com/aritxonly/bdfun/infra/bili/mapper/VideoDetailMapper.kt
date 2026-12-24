package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.video.VideoDetailOwner
import com.aritxonly.bdfun.core.model.video.VideoDetailInteraction
import com.aritxonly.bdfun.core.model.video.VideoDetailInfo
import com.aritxonly.bdfun.core.model.video.VideoDetailCounts
import com.aritxonly.bdfun.core.model.video.*
import com.aritxonly.bdfun.infra.bili.biliAvatar as avatar
import com.aritxonly.bdfun.infra.bili.biliImage as image
import com.aritxonly.bdfun.infra.bili.dto.*
import org.json.JSONObject

internal fun readVideoDetail(data: JSONObject): VideoDetailDto {
    val owner = data.optJSONObject("owner")
    val req = data.optJSONObject("req_user")
    val (description, mentions) = readVideoDescription(data)
    return VideoDetailDto(
        bvid = data.s("bvid"), aid = data.l("aid"), title = data.s("title"),
        cover = data.s("pic"), description = VideoDescriptionDto(description, mentions),
        owner = VideoOwnerDto(owner?.s("name").orEmpty(), owner?.s("face").orEmpty(), owner?.l("mid") ?: 0),
        stats = readVideoStats(data.optJSONObject("stat")),
        timing = VideoTimingDto(data.l("pubdate"), data.optInt("duration", 0), data.l("cid"),
            readVideoDimension(data.optJSONObject("dimension"))),
        category = data.s("tname"), collection = readCollection(data),
        rights = VideoRightsDto(data.optInt("copyright", 0), data.hasChargeBadge()),
        interaction = VideoInteractionDto(
            req?.optInt("like", 0) == 1,
            (req?.optInt("coin", 0) ?: 0) > 0,
            (req?.optInt("favorite", 0) ?: 0) > 0,
        ),
    )
}

/**
 * B 站 `dimension` 字段：`rotate` 为 90/270 时画面实际宽高要互换。
 * 宽高缺失或非法时返回 0，调用方回退到 16:9。
 */
internal fun readVideoDimension(node: JSONObject?): VideoDimensionDto {
    if (node == null) return VideoDimensionDto()
    val width = node.optInt("width", 0)
    val height = node.optInt("height", 0)
    if (width <= 0 || height <= 0) return VideoDimensionDto()
    return if (node.optInt("rotate", 0) % 180 == 0) {
        VideoDimensionDto(width, height)
    } else {
        VideoDimensionDto(height, width)
    }
}

private val feedUriQueryPattern = Regex("""[?&]([^=&]+)=([^&]*)""")

/**
 * App 端推荐卡的 `uri` 自带播放尺寸，形如
 * `bilibili://video/123?player_width=1080&player_height=1920&player_rotate=0`。
 * 与 BiliPai 的 `resolveVerticalVideoFromFeedUri` 对齐：列表阶段即可判断横竖屏。
 */
internal fun readFeedUriDimension(uri: String): VideoDimensionDto {
    if (uri.isBlank()) return VideoDimensionDto()
    val params = feedUriQueryPattern.findAll(uri).associate { it.groupValues[1] to it.groupValues[2] }
    val width = params["player_width"]?.toIntOrNull() ?: return VideoDimensionDto()
    val height = params["player_height"]?.toIntOrNull() ?: return VideoDimensionDto()
    if (width <= 0 || height <= 0) return VideoDimensionDto()
    val rotate = params["player_rotate"]?.toIntOrNull() ?: 0
    val rotated = rotate == 1 || rotate == 90 || rotate == 270 || rotate == -90 || rotate == -270
    return if (rotated) VideoDimensionDto(height, width) else VideoDimensionDto(width, height)
}

private fun readVideoDescription(data: JSONObject): Pair<String, List<VideoDescriptionMention>> {
    val mentions = mutableListOf<VideoDescriptionMention>()
    val description = buildString {
        data.optJSONArray("desc_v2").objects().forEach { segment ->
            val rawText = segment.opt("raw_text") as? String ?: return@forEach
            val mid = segment.l("biz_id")
            if (segment.optInt("type") == 2 && rawText.isNotBlank()) {
                val start = length
                if (!rawText.startsWith('@')) append('@')
                append(rawText)
                if (mid > 0L) mentions.add(VideoDescriptionMention(start, length, mid))
            } else {
                append(rawText)
            }
        }
    }
    return (if (mentions.isEmpty()) data.s("desc") else description) to mentions
}

internal fun mapVideoDetail(dto: VideoDetailDto, cleanHtml: (String) -> String): VideoDetail = VideoDetail(
    bvid = dto.bvid,
    aid = dto.aid,
    title = cleanHtml(dto.title),
    cover = image(dto.cover, 1200),
    desc = dto.description.text,
    descriptionMentions = dto.description.mentions,
    owner = VideoDetailOwner(
        ownerName = dto.owner.name,
        ownerFace = avatar(dto.owner.face, 160),
        ownerMid = dto.owner.mid,
        ownerSign = "",
    ),
    counts = VideoDetailCounts(
        play = dto.stats.play,
        danmaku = dto.stats.danmaku,
        like = dto.stats.like,
        coin = dto.stats.coin,
        favorite = dto.stats.favorite,
        share = dto.stats.share,
        reply = dto.stats.reply,
    ),
    info = VideoDetailInfo(
        pubdate = dto.timing.publishedAt,
        duration = dto.timing.duration,
        cid = dto.timing.cid,
        tname = dto.category,
        pages = dto.collection.pages.map {
            // 每 P 的首帧地址由接口 pages[].first_frame 提供；换了清晰度/尺寸参数，和其它封面一样走 image()。
            VideoPage(
                cid = it.cid, page = it.page, part = it.part, duration = it.duration,
                firstFrame = it.firstFrame.takeIf(String::isNotBlank)?.let { url -> image(url, 480) }.orEmpty(),
            )
        },
        episodes = dto.collection.episodes.map {
        VideoEpisode(it.bvid, it.aid, it.cid, it.title, image(it.cover, 480), it.duration,
            it.play, it.danmaku, it.publishedAt)
    },
        seasonTitle = dto.collection.title,
        ugcSeasonId = dto.collection.id,
        copyright = dto.rights.copyright,
        isCharge = dto.rights.isCharge,
    ),
    interaction = VideoDetailInteraction(
        liked = dto.interaction.liked,
        coined = dto.interaction.coined,
        favorited = dto.interaction.favorited,
    ),
    videoDimension = VideoDimension(dto.timing.dimension.width, dto.timing.dimension.height),
)

internal fun readVideoStats(stat: JSONObject?): VideoStatsDto = VideoStatsDto(
    stat?.l("view") ?: 0, stat?.l("danmaku") ?: 0, stat?.l("like") ?: 0,
    stat?.l("coin") ?: 0, stat?.l("favorite") ?: 0, stat?.l("share") ?: 0, stat?.l("reply") ?: 0,
)

private fun readCollection(data: JSONObject): VideoCollectionDto {
    val pages = data.optJSONArray("pages").objects().map {
        VideoPageDto(
            it.l("cid"), it.optInt("page", 1), it.s("part"), it.optInt("duration", 0),
            firstFrame = it.s("first_frame"),
        )
    }
    val season = data.optJSONObject("ugc_season")
    val episodes = season?.optJSONArray("sections").objects()
        .flatMap { it.optJSONArray("episodes").objects() }.mapNotNull(::readEpisode)
    return VideoCollectionDto(pages, episodes, season?.s("title").orEmpty(), season?.l("id") ?: 0L)
}

private fun readEpisode(ep: JSONObject): VideoEpisodeDto? {
    val arc = ep.optJSONObject("arc")
    val bvid = ep.s("bvid").ifBlank { arc?.s("bvid").orEmpty() }
    val cid = ep.l("cid")
    if (bvid.isBlank() || cid <= 0) return null
    val stat = arc?.optJSONObject("stat") ?: ep.optJSONObject("stat")
    return VideoEpisodeDto(
        bvid, ep.l("aid").takeIf { it > 0 } ?: (arc?.l("aid") ?: 0L), cid,
        ep.s("title").ifBlank { arc?.s("title").orEmpty() }, arc?.s("pic").orEmpty(),
        arc?.optInt("duration", 0) ?: 0, stat?.l("view") ?: 0L, stat?.l("danmaku") ?: 0L,
        arc?.l("pubdate") ?: ep.l("pubdate"),
    )
}
