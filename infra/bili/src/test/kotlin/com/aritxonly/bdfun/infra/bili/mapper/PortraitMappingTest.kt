package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class PortraitMappingTest {
    @Test
    fun filtersAdsAndLandscapeButAdvancesPastDiscardedItems() {
        fun row(idx: Int, width: Int, rotation: Int = 0) = JSONObject()
            .put("idx", idx).put("card_goto", "vertical_av").put("bvid", "BV$idx")
            .put("owner", JSONObject()).put("stat", JSONObject().put("aid", idx))
            .put("dimension", JSONObject().put("width", width).put("height", 100).put("rotate", rotation))
        val rows = JSONArray().put(row(1, 60)).put(row(2, 160, 90)).put(row(3, 160))
            .put(row(4, 60).put("ad_info", JSONObject())).put(row(5, 0))
        val batch = readPortraitBatch(JSONObject().put("items", rows), 0)
        assertEquals(listOf("BV1", "BV2"), batch.items.map { it.bvid })
        assertEquals(5L, batch.cursor)
    }
}
