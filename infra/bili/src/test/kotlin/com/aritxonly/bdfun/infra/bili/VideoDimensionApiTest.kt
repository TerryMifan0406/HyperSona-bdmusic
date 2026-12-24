package com.aritxonly.bdfun.infra.bili

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoDimensionApiTest {
    @Test fun pageListDimensionUsesRealVerticalSample() {
        // 2026-12-17 匿名采样 /x/player/pagelist?bvid=BV1bSCUzLEb6 的 data[0].dimension
        val root = JSONObject("""{"code":0,"message":"OK","data":[
            {"cid":44433345981,"page":1,"dimension":{"width":1080,"height":1920,"rotate":0}}
        ]}""")
        val dimension = mapPageListDimension(root)
        assertEquals(1080, dimension?.width)
        assertEquals(1920, dimension?.height)
    }

    @Test fun pageListDimensionHandlesRotateAndInvalidPayloads() {
        val rotated = JSONObject("""{"code":0,"data":[
            {"cid":1,"dimension":{"width":1920,"height":1080,"rotate":90}}
        ]}""")
        assertEquals(1080, mapPageListDimension(rotated)?.width)
        assertEquals(1920, mapPageListDimension(rotated)?.height)
        assertNull(mapPageListDimension(JSONObject("""{"code":-400,"data":[]}""")))
        assertNull(mapPageListDimension(JSONObject("""{"code":0,"data":[]}""")))
        assertNull(mapPageListDimension(JSONObject("""{"code":0,"data":[{"dimension":{"width":0,"height":0}}]}""")))
    }
}
