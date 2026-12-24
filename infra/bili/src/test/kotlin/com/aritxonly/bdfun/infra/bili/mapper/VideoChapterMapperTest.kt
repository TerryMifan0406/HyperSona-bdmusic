package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoChapterMapperTest {
    @Test fun mapsChapterSecondsAndRejectsInvalidPoints() {
        val data = JSONObject("""{"view_points":[{"type":2,"from":0,"to":12,"content":"开场","imgUrl":"//example.com/a.jpg"},{"type":2,"from":12,"to":12,"content":"无效"}]}""")
        val chapter = mapVideoChapters(data).single()
        assertEquals("开场", chapter.title)
        assertEquals  (0L, chapter.startMs)
        assertEquals(12000L, chapter.endMs)
        assertEquals("https://example.com/a.jpg", chapter.imageUrl)
        assertEquals(emptyList<Any>(), mapVideoChapters(JSONObject("""{"view_points":[{"type":1,"from":0,"to":1,"content":"非章节"}]}""")))
    }
}
