package com.aritxonly.bdfun

import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.MusicQuality
import com.aritxonly.bdfun.account.MusicQualitySettings
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicQualitySettingsTest {
    @Test
    fun catalogsFollowEachPlatformApi() {
        assertEquals(
            listOf(MusicQuality.STANDARD, MusicQuality.HIGHER, MusicQuality.LOSSLESS),
            MusicQualitySettings.catalog(HyperSonaProvider.KUGOU),
        )
        assertEquals(
            listOf(
                MusicQuality.STANDARD, MusicQuality.HIGHER, MusicQuality.HIGH,
                MusicQuality.LOSSLESS, MusicQuality.HIRES, MusicQuality.SPATIAL,
                MusicQuality.VIVID, MusicQuality.MASTER,
            ),
            MusicQualitySettings.catalog(HyperSonaProvider.QQ),
        )
        assertEquals(MusicQuality.entries.toList(), MusicQualitySettings.catalog(HyperSonaProvider.NETEASE))
    }

    @Test
    fun providerQualityLevelsMapToApiNames() {
        assertEquals("128", MusicQualitySettings.providerLevel(HyperSonaProvider.KUGOU, MusicQuality.STANDARD))
        assertEquals("320", MusicQualitySettings.providerLevel(HyperSonaProvider.KUGOU, MusicQuality.HIGHER))
        assertEquals("flac", MusicQualitySettings.providerLevel(HyperSonaProvider.KUGOU, MusicQuality.LOSSLESS))
        assertEquals("exhigh", MusicQualitySettings.providerLevel(HyperSonaProvider.QQ, MusicQuality.HIGH))
        assertEquals("jyeffect", MusicQualitySettings.providerLevel(HyperSonaProvider.NETEASE, MusicQuality.SPATIAL))
        assertEquals("sky", MusicQualitySettings.providerLevel(HyperSonaProvider.NETEASE, MusicQuality.SURROUND))
        assertEquals("dolby", MusicQualitySettings.providerLevel(HyperSonaProvider.NETEASE, MusicQuality.DOLBY))
        assertEquals("jymaster", MusicQualitySettings.providerLevel(HyperSonaProvider.NETEASE, MusicQuality.MASTER))
    }

    @Test
    fun labelsUseProviderSpecificNames() {
        assertEquals("高品", MusicQualitySettings.label(HyperSonaProvider.KUGOU, MusicQuality.HIGHER))
        assertEquals("SQ 无损品质", MusicQualitySettings.label(HyperSonaProvider.QQ, MusicQuality.LOSSLESS))
        assertEquals("极高", MusicQualitySettings.label(HyperSonaProvider.NETEASE, MusicQuality.HIGH))
        assertEquals("杜比全景声", MusicQualitySettings.label(HyperSonaProvider.NETEASE, MusicQuality.DOLBY))
        assertEquals("臻品母带", MusicQualitySettings.label(HyperSonaProvider.QQ, MusicQuality.MASTER))
    }
}
