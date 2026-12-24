package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.infra.bili.mapper.readVideoDetail
import com.aritxonly.bdfun.infra.bili.mapper.readFeedVideo
import com.aritxonly.bdfun.infra.bili.mapper.mapVideoDetail
import com.aritxonly.bdfun.infra.bili.mapper.mapFeedVideo
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class VideoDetailMapperTest {
    private fun sample(name: String): JSONObject = javaClass.classLoader!!
        .getResourceAsStream("json/$name")!!.bufferedReader().use { JSONObject(it.readText()) }
    @org.junit.Test fun chargeFlagFlowsFromDetailResponse() {
        val charged = mapVideoDetail(readVideoDetail(JSONObject("""{"is_upower_exclusive":true}"""))) { it }
        val ordinary = mapVideoDetail(readVideoDetail(JSONObject())) { it }
        org.junit.Assert.assertTrue(charged.isCharge)
        org.junit.Assert.assertFalse(ordinary.isCharge)
    }

    private fun detail(name: String) = mapVideoDetail(
        readVideoDetail(sample(name).getJSONObject("data")), { it },
    )

    @Test fun collectionVideoRetainsIdentityAndEpisodes() {
        val video = detail("video-detail-1.json")
        assertEquals("BV1orW46aEba", video.bvid)
        assertEquals(117584544403664L, video.aid)
        assertEquals(43443290870L, video.cid)
        assertEquals(9057050L, video.ugcSeasonId)
        assertEquals(2283296L, video.ownerMid)
        assertEquals("小猪P_", video.ownerName)
        assertEquals("灭建国的爸爸叫什么", video.title)
        assertEquals(99, video.duration)
        assertEquals(1, video.pages.size)
        assertTrue(video.episodes.isNotEmpty())
        assertTrue(video.episodes.all { it.bvid.isNotBlank() && it.cid > 0 })
        assertTrue(video.cover.endsWith("@1200w_675h_1c.webp"))
        // 投币页用它判断转载视频最多只能投 1 币，必须保留接口原值。
        assertEquals(3, video.copyright)
    }

    @Test fun secondRealVideoDoesNotInventCollection() {
        val video = detail("video-detail-2.json")
        assertEquals("BV18cxv6SEe7", video.bvid)
        assertEquals(117529095769332L, video.aid)
        assertEquals(548824L, video.ownerMid)
        assertEquals("“灭建国是谁呀😄？？”", video.title)
        assertTrue(video.episodes.isEmpty())
        assertEquals(0L, video.ugcSeasonId)
        assertEquals("", video.seasonTitle)
    }

    @Test fun thirdRealVideoRetainsLargeOwnerId() {
        val video = detail("video-detail-3.json")
        assertEquals("BV1ouxp6REjf", video.bvid)
        assertEquals(117539027817782L, video.aid)
        assertEquals(3690985378810373L, video.ownerMid)
        assertEquals("灭霸全家福", video.title)
        assertEquals(1, video.pages.size)
        assertFalse(video.liked)
        assertFalse(video.coined)
        assertFalse(video.favorited)
        // 竖屏样本：2160x2880，进详情页第一帧就能按竖屏排布。
        assertEquals(2160, video.videoWidth)
        assertEquals(2880, video.videoHeight)
    }

    @Test fun dimensionSwapsAxesWhenRotated() {
        val rotated = readVideoDimension(JSONObject("""{"width":1920,"height":1080,"rotate":1}"""))
        assertEquals(1080, rotated.width)
        assertEquals(1920, rotated.height)
        val missing = readVideoDimension(JSONObject("""{"width":0,"height":1080}"""))
        assertEquals(0, missing.width)
        assertEquals(0, missing.height)
        assertEquals(0, readVideoDimension(null).width)
    }

    @Test fun missingOptionalFieldsKeepLegacyDefaults() {
        val video = mapVideoDetail(readVideoDetail(JSONObject()), { it })
        assertEquals("", video.bvid)
        assertEquals(0L, video.ownerMid)
        assertEquals(0L, video.reply)
        assertEquals("", video.ownerSign)
        assertTrue(video.pages.isEmpty())
        assertTrue(video.episodes.isEmpty())
        assertFalse(video.isFollowed)
        assertEquals(0, video.copyright)
    }

    @Test fun titleDecoderRemainsAnExplicitBoundary() {
        val dto = readVideoDetail(sample("video-detail-2.json").getJSONObject("data"))
        val video = mapVideoDetail(dto) { "decoded:$it" }
        assertEquals("decoded:${dto.title}", video.title)
    }

    @Test fun descriptionMentionUsesStructuredRangeAndKeepsFullAccountId() {
        val data = JSONObject("""{
          "desc":"🙂作者 @名字 和纯文本 @名字",
          "desc_v2":[
            {"type":1,"raw_text":"🙂作者 ","biz_id":0},
            {"type":2,"raw_text":"名字","biz_id":3690985378810373},
            {"type":1,"raw_text":" 和纯文本 @名字","biz_id":0}
          ]
        }""")
        val video = mapVideoDetail(readVideoDetail(data)) { it }
        val mention = video.descriptionMentions.single()
        assertEquals(data.getString("desc"), video.desc)
        assertEquals("@名字", video.desc.substring(mention.start, mention.end))
        assertEquals(video.desc.indexOf('@'), mention.start)
        assertEquals(3690985378810373L, mention.mid)
    }

    @Test fun feedVideoUsesRealRelatedItemAndRejectsMissingBvid() {
        val first = sample("related.json").getJSONArray("data").getJSONObject(0)
        val dto = readFeedVideo(first)!!
        val video = mapFeedVideo(dto) { it }
        assertEquals("BV18cxv6SEe7", video.bvid)
        assertEquals(first.getLong("aid"), video.aid)
        assertEquals(first.getJSONObject("owner").getLong("mid"), video.ownerMid)
        assertEquals(first.getJSONObject("stat").getLong("view"), video.play)
        assertTrue(video.cover.endsWith("@480w_270h_1c.webp"))
        // 相关推荐样本第 2 条是 2160x2880 的竖屏视频，列表快照要带上宽高。
        val portrait = mapFeedVideo(readFeedVideo(sample("related.json").getJSONArray("data").getJSONObject(1))!!) { it }
        assertEquals(2160, portrait.videoWidth)
        assertEquals(2880, portrait.videoHeight)
        assertNull(readFeedVideo(JSONObject()))
    }
}
