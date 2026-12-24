package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import android.content.Context
import android.net.Uri
import android.text.Html
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import kotlin.math.roundToInt
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.video.*
import com.aritxonly.bdfun.core.model.comment.*
import com.aritxonly.bdfun.core.model.user.*
import com.aritxonly.bdfun.core.model.feed.*
import com.aritxonly.bdfun.core.model.message.*
import com.aritxonly.bdfun.core.model.library.*
import com.aritxonly.bdfun.infra.bili.mapper.*
import com.aritxonly.bdfun.infra.bili.BILI_API as API
import com.aritxonly.bdfun.infra.bili.BILI_APP_API as APP_API
import com.aritxonly.bdfun.infra.bili.BILI_APP_UA as APP_UA
import com.aritxonly.bdfun.infra.bili.BILI_APP as APP
import com.aritxonly.bdfun.infra.bili.BILI_APP_KEY as APP_KEY
import com.aritxonly.bdfun.infra.bili.BILI_APP_SEC as APP_SEC
import com.aritxonly.bdfun.infra.bili.BILI_TV_APP_KEY as TV_APP_KEY
import com.aritxonly.bdfun.infra.bili.BILI_TV_APP_SEC as TV_APP_SEC
import com.aritxonly.bdfun.infra.bili.BILI_APP_HEADERS as APP_HEADERS
import com.aritxonly.bdfun.infra.bili.BILI_PASSPORT as PASSPORT
import com.aritxonly.bdfun.infra.bili.BILI_VC as VC
import com.aritxonly.bdfun.infra.bili.BILI_UA as UA
import com.aritxonly.bdfun.infra.bili.encodeBiliParameter as encode
import com.aritxonly.bdfun.infra.bili.biliMd5 as md5
import com.aritxonly.bdfun.infra.bili.biliImage as image
import com.aritxonly.bdfun.infra.bili.biliAvatar as avatar
import com.aritxonly.bdfun.infra.bili.cleanBiliHtml as cleanHtml
import com.aritxonly.bdfun.infra.bili.biliAidToBvid as aidToBvid
import com.aritxonly.bdfun.infra.bili.parseBiliCountText as parseCountText
import com.aritxonly.bdfun.infra.bili.parseBiliDurationText as parseDurationText
import com.aritxonly.bdfun.infra.bili.biliQualityLabel as qualityLabel

internal suspend fun BiliApiContext.upVideoCount(mid: Long): Long = withContext(Dispatchers.IO) {
    cancellableCatching {
        val data = dataRequest("/x/space/navnum", mapOf("mid" to mid.toString()))
        readSpaceVideoCount(data)
    }.getOrDefault(0L)
}

/** 当前同时观看人数：返回 (数字, 展示文案)。 */

internal suspend fun BiliApiContext.userLikes(mid: Long): Long = withContext(Dispatchers.IO) {
    cancellableCatching {
        readSpaceLikeCount(dataRequest("/x/space/upstat", mapOf("mid" to mid.toString())))
    }.getOrDefault(0L)
}

internal suspend fun BiliApiContext.spaceAppPayload(mid: Long): JSONObject? = withContext(Dispatchers.IO) {
    cancellableCatching {
        // app.bilibili.com 不吃网页 WBI 签名，必须按 App 规则加 appkey/ts/sign，
        // 否则只会返回 -400「请求错误」，头图永远空白。这里和 PiliPlus 的请求一致。
        val params = mutableMapOf(
            "build" to "8430300",
            "version" to "8.43.0",
            "mobi_app" to "android",
            "platform" to "android",
            "channel" to "master",
            "vmid" to mid.toString(),
            "c_locale" to "zh_CN",
            "s_locale" to "zh_CN",
            "statistics" to "{\"appId\":1,\"platform\":3,\"version\":\"8.43.0\",\"abtest\":\"\"}",
        )
        signAppParams(params)
        dataRequest(
            "/x/v2/space",
            params,
            base = APP_API,
            userAgent = APP_UA,
            referer = "https://space.bilibili.com/$mid",
            headers = APP_HEADERS,
        )
    }.getOrNull()
}

/** 为 TA 充电的人数：使用 PiliPlus 同款 App 聚合接口的 elec.total。 */

/** 只取头图要用的 App 空间装扮：不请求 acc/info，避免它的风控失败把整页头图带走。 */
internal suspend fun BiliApiContext.spaceBannerDecoration(mid: Long): UserProfileDecoration =
    withContext(Dispatchers.IO) {
        val banners = spaceBannerCandidates(spaceAppPayload(mid), org.json.JSONObject())
        UserProfileDecoration(banner = banners.firstOrNull().orEmpty(), bannerFallbacks = banners.drop(1))
    }

internal suspend fun BiliApiContext.spaceChargeCount(mid: Long): Long = withContext(Dispatchers.IO) {
    val payload = spaceAppPayload(mid) ?: return@withContext 0L
    readSpaceCharge(payload)
}

internal suspend fun BiliApiContext.space(mid: Long): SpaceInfo = withContext(Dispatchers.IO) {
    // 资料、关系、投稿、导航数互不依赖，并行拉取；页面总耗时从“四次相加”变成“最慢的一次”。
    val infoDeferred = async {
        dataRequest(
            "/x/space/wbi/acc/info",
            mapOf(
                "mid" to mid.toString(),
                "web_location" to "1550101",
                "dm_img_list" to "[]",
                "dm_img_str" to "V2ViR0wgMS4wIChPcGVuR0wgRVMgMi4wIENocm9taXVtKQ",
                "dm_cover_img_str" to "QU5HTEUgKE5WSURJQSwgTlZJRElBIEdlRm9yY2UgR1RYIDEwNjAgNkdCIERpcmVjdDNEMTEp",
                "dm_img_inter" to "{\"ds\":[],\"wh\":[0,0,0],\"of\":[0,0,0]}",
            ),
            signed = true,
            referer = "https://space.bilibili.com/$mid",
        )
    }
    val statDeferred = async {
        cancellableCatching {
            dataRequest("/x/relation/stat", mapOf("vmid" to mid.toString()))
        }.getOrNull()
    }
    val videosDeferred = async {
        cancellableCatching {
            dataRequest(
                "/x/space/wbi/arc/search",
                mapOf(
                    "mid" to mid.toString(),
                    "pn" to "1",
                    "ps" to "30",
                    "order" to "pubdate",
                    "web_location" to "1550101",
                    "dm_img_list" to "[]",
                    "dm_img_str" to "V2ViR0wgMS4wIChPcGVuR0wgRVMgMi4wIENocm9taXVtKQ",
                    "dm_cover_img_str" to "QU5HTEUgKE5WSURJQSwgTlZJRElBIEdlRm9yY2UgR1RYIDEwNjAgNkdCIERpcmVjdDNEMTEp",
                    "dm_img_inter" to "{\"ds\":[],\"wh\":[0,0,0],\"of\":[0,0,0]}",
                ),
                signed = true,
                referer = "https://space.bilibili.com/$mid",
            )
        }.getOrNull()
    }
    val navDeferred = async {
        cancellableCatching {
            dataRequest("/x/space/navnum", mapOf("mid" to mid.toString()))
        }.getOrNull()
    }
    // 头图、充电人数、IP 属地共用这一份 App 聚合数据。
    val appSpaceDeferred = async { spaceAppPayload(mid) }

    val info = infoDeferred.await()
    val stat = statDeferred.await()
    val videos = videosDeferred.await()
    val nav = navDeferred.await()
    val appSpace = appSpaceDeferred.await()
    val likes = resolveSpaceLikes(info, nav) {
        readSpaceLikeCount(dataRequest("/x/space/upstat", mapOf("mid" to mid.toString())))
    }
    return@withContext mapSpaceInfo(SpacePayloadsDto(info, stat, videos, nav, appSpace),
        likes, this@space::parseSpaceVideo)
}

internal suspend fun resolveSpaceLikes(info: JSONObject, nav: JSONObject?, fetchLikes: suspend () -> Long): Long =
    readSpaceLikeCount(info).takeIf { it > 0L }
        ?: cancellableCatching { fetchLikes() }.getOrDefault(0L).takeIf { it > 0L }
        ?: readSpaceLikeCount(nav)

internal suspend fun BiliApiContext.spaceSeasonsSeries(mid: Long): List<SpaceSeason> = withContext(Dispatchers.IO) {
    cancellableCatching {
        val data = dataRequest(
            "/x/polymer/web-space/seasons_series_list",
            mapOf(
                "mid" to mid.toString(),
                "page_num" to "1",
                "page_size" to "10",
                "web_location" to "333.1387",
            ),
            referer = "https://space.bilibili.com/$mid",
        )
        mapSpaceCollections(data)
    }.getOrDefault(emptyList())
}

/** 合集 / 系列的投稿列表。 */

internal suspend fun BiliApiContext.spaceCollectionArchives(
    mid: Long,
    collection: SpaceSeason,
): List<VideoItem> = withContext(Dispatchers.IO) {
    cancellableCatching {
        val result = mutableListOf<VideoItem>()
        val seen = hashSetOf<String>()
        var page = 1
        while (true) {
            val data = if (collection.isSeries) {
                dataRequest(
                    "/x/series/archives",
                    mapOf(
                        "mid" to mid.toString(),
                        "series_id" to collection.id.toString(),
                        "only_normal" to "true",
                        "sort" to "desc",
                        "pn" to page.toString(),
                        "ps" to "30",
                        "web_location" to "333.1387",
                    ),
                    referer = "https://space.bilibili.com/$mid",
                )
            } else {
                dataRequest(
                    "/x/polymer/web-space/seasons_archives_list",
                    mapOf(
                        "mid" to mid.toString(),
                        "season_id" to collection.id.toString(),
                        "page_num" to page.toString(),
                        "page_size" to "30",
                        "sort_reverse" to "false",
                        "web_location" to "333.1387",
                    ),
                    referer = "https://space.bilibili.com/$mid",
                )
            }
            val batch = mapSpaceArchives(data, mid)
            val before = result.size
            result.addAll(batch.filter { seen.add(it.bvid) })
            if (batch.isEmpty() || result.size == before) break
            page++
        }
        prefetchVideoDimensions(result)
        result
    }.getOrThrow()
}

/** 空间投稿（按发布时间，分页）。 */
