package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.domain.SearchHotWord
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SearchResponseMapperTest {
    @Test fun popularUsersReadOnlyUserGroupsAndNestedVideos() {
        val data = JSONObject("""{"result":[{"result_type":"video","data":[{"mid":8}]},{"result_type":"bili_user","data":[{"mid":42,"uname":"创作者","fans":123,"videos":765,"official_verify":{"type":0,"desc":"认证创作者"},"res":[{"bvid":"BV123","title":"作品","pubdate":1700000000,"pic":"//example.com/a.jpg","duration":"1:20"}]}]}]}""")
        val user = mapPopularSearchUsers(data) { it }.single()
        assertEquals(42L, user.mid)
        assertEquals(765L, user.videos)
        assertEquals(0, user.officialType)
        assertEquals("认证创作者", user.officialDesc)
        assertEquals("BV123", user.relatedVideos.single().bvid)
        assertEquals(1700000000L, user.relatedVideos.single().pubdate)
        assertTrue(mapPopularSearchUsers(JSONObject()) { it }.isEmpty())
    }

    @Test fun mentionGroupsPreserveFirstMatchAndLongUserIds() {
        val data = JSONObject("""{"groups":[{"items":[{"uid":9007199254740993,"name":"甲","fans":5},{}]},
            {"items":[{"uid":"9007199254740993","name":"重复"},{"uid":2,"name":"乙"}]}]}""")
        val users = mapMentionUsers(data)
        assertEquals(listOf(9007199254740993L, 2L), users.map { it.mid })
        assertEquals(listOf("甲", "乙"), users.map { it.name })
        assertEquals(5L, users.first().fans)
        assertTrue(mapMentionUsers(JSONObject()).isEmpty())
    }

    @Test fun realSuggestionsRetainTermPriorityDistinctOrderAndEightItemLimit() {
        val data = javaClass.classLoader!!.getResourceAsStream("json/search-suggest-anonymous.json")!!
            .bufferedReader().use { JSONObject(it.readText()) }
        val result = mapSearchSuggestions(data) { error("real sample has terms") }
        assertEquals(8, result.size)
        assertEquals("灭霸的爸爸叫灭建国", result.first())
        val variant = JSONObject("""{"result":{"tag":[{"term":"term","name":"ignored"},
            {"term":"term"},{"name":"name"}]}}""")
        assertEquals(listOf("term", "decoded:name"), mapSearchSuggestions(variant) { "decoded:$it" })
    }
    @Test fun videosAndUsersKeepExplicitHtmlBoundaryAndLegacyNumberParsing() {
        val data = JSONObject("""{"result":[{}, {"bvid":"BV1orW46aEba","aid":117584544403664,
            "title":"title","author":"author","mid":3690989657000489,"play":"1.2万",
            "danmaku":"7","duration":"01:02","pubdate":123,
            "uname":"user","usign":"sign","fans":"9","videos":"bad","level":6}]}""")
        val video = mapSearchVideos(data) { "decoded:$it" }.single()
        assertEquals("decoded:title", video.title)
        assertEquals("decoded:author", video.ownerName)
        assertEquals(3690989657000489L, video.ownerMid)
        assertEquals(0L, video.play)
        assertEquals(7L, video.danmaku)
        assertEquals(62, video.duration)
        val user = mapSearchUsers(data) { "decoded:$it" }.single()
        assertEquals("decoded:user", user.name)
        assertEquals("decoded:sign", user.sign)
        assertEquals(9L, user.fans)
        assertEquals(0L, user.videos)
        assertEquals(6, user.level)
    }
    @Test fun searchRecommendReadsListKeywordWithShowNameFallback() {
        // 结构取自 2026-11-23 匿名请求 app.bilibili.com/x/v2/search/recommend 的真实响应（list 截取）。
        val data = JSONObject("""{"code":0,"data":{"list":[
            {"keyword":"最中立的电竞","show_name":"最中立的电竞"},
            {"keyword":"异环","show_name":"异环"},
            {"keyword":"异环","show_name":"异环"},
            {"show_name":"只有展示名"},
            {"keyword":""}]}}""").getJSONObject("data")
        assertEquals(listOf("最中立的电竞", "异环", "只有展示名"), mapSearchRecommend(data))
        assertTrue(mapSearchRecommend(JSONObject()).isEmpty())
    }
    @Test fun hotwordSourcesRetainDuplicatesAndOriginalFallbackFields() {
        val data = JSONObject("""{"trending":{"list":[{"keyword":" word ","show_name":"展示一",
            "icon":"http://i0.hdslb.com/a.png"},{"keyword":"word"},{"keyword":"word"},{"keyword":""}]}}""")
        assertEquals(
            listOf(
                SearchHotWord(" word ", "展示一", "http://i0.hdslb.com/a.png"),
                SearchHotWord("word"),
                SearchHotWord("word"),
            ),
            mapSearchDiscovery(data),
        )
        // 词条小标只在 square 接口里有，热搜词兜底接口没有。
        assertEquals(
            listOf(SearchHotWord("keyword"), SearchHotWord("name")),
            mapHotwordSearch(JSONObject("""{"data":[
                {"keyword":"keyword","name":"ignored"},{"name":"name"},{}]}""")),
        )
        assertTrue(mapHotwordSearch(JSONObject()).isEmpty())
    }
}
