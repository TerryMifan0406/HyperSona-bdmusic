package com.aritxonly.bdfun.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LxSourcePolicyTest {
    @Test fun parsesStandardLxScriptMeta() {
        val script = """
            /**
             * @name 落雪测试源
             * @description 测试说明
             * @version 1.2.3
             * @author Terry
             * @homepage https://example.com/source
             */
            send(EVENT_NAMES.inited, {})
        """.trimIndent()
        val meta = LxSourcePolicy.parseMeta(script)
        assertEquals("落雪测试源", meta.name)
        assertEquals("测试说明", meta.description)
        assertEquals("1.2.3", meta.version)
        assertEquals("Terry", meta.author)
        assertEquals("https://example.com/source", meta.homepage)
    }

    @Test fun fallsBackWhenMetaIsMissing() {
        val meta = LxSourcePolicy.parseMeta("send('inited', {})")
        assertEquals("导入的落雪音源", meta.name)
        assertEquals("", meta.description)
    }

    @Test fun choosesClosestAvailableQuality() {
        assertEquals("128k", LxSourcePolicy.chooseQuality(MusicQuality.STANDARD, listOf("128k", "320k"))?.lxQuality)
        assertEquals("128k", LxSourcePolicy.chooseQuality(MusicQuality.HIGH, listOf("128k"))?.lxQuality)
        assertEquals(MusicQuality.STANDARD, LxSourcePolicy.chooseQuality(MusicQuality.HIGH, listOf("128k"))?.quality)
        assertEquals("flac", LxSourcePolicy.chooseQuality(MusicQuality.LOSSLESS, listOf("128k", "flac"))?.lxQuality)
        assertEquals("flac24bit", LxSourcePolicy.chooseQuality(MusicQuality.MASTER, listOf("flac", "flac24bit"))?.lxQuality)
        assertEquals(MusicQuality.HIRES, LxSourcePolicy.chooseQuality(MusicQuality.MASTER, listOf("flac24bit"))?.quality)
        assertNull(LxSourcePolicy.chooseQuality(MusicQuality.STANDARD, emptyList()))
    }

    @Test fun mapsProvidersToLxSourceKeys() {
        assertEquals("kg", LxSourcePolicy.lxSourceKey(HyperSonaProvider.KUGOU))
        assertEquals("wy", LxSourcePolicy.lxSourceKey(HyperSonaProvider.NETEASE))
        assertEquals("tx", LxSourcePolicy.lxSourceKey(HyperSonaProvider.QQ))
    }
}
