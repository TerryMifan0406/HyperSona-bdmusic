package com.aritxonly.bdfun.infra.storage.rollout

import com.aritxonly.bdfun.core.domain.rollout.SettingExposure
import com.aritxonly.bdfun.core.model.settings.SettingValue
import org.junit.Assert.*
import org.junit.Test

class JsonRemoteSettingsCodecTest {
    private val codec = JsonRemoteSettingsCodec()
    private val valid = """
        {
          "schemaVersion": 1,
          "revision": 2,
          "settings": [{ "pref_name": "dark_mode", "options": [{ "value": 2 }] }],
          "rollout": {
            "percent": 10,
            "settings": [{ "pref_name": "design_style", "visible": true }]
          }
        }
    """.trimIndent()

    @Test fun readsSettingItemsUsingThePackagedPrefNameAndOptionValueFormat() {
        val config = requireNotNull(codec.decode(valid))
        assertEquals(2, config.revision)
        assertEquals(SettingExposure(options = setOf(SettingValue.Number(2))), config.rules["dark_mode"])
        assertTrue(config.exposure(9, 1).explicitlyVisible("design_style"))
        assertFalse(config.exposure(10, 1).explicitlyVisible("design_style"))
    }

    @Test fun rejectsInvalidRulesAndTrailingDataWithoutApplyingAPartialConfig() {
        assertNull(codec.decode(valid.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2")))
        assertNull(codec.decode(valid.replace("\"percent\": 10", "\"percent\": 101")))
        assertNull(codec.decode(valid.replace("\"visible\": true", "\"visible\": \"true\"")))
        assertNull(codec.decode(valid.replace("{ \"value\": 2 }", "{ \"value\": 2 }, { \"value\": 2 }")))
        assertNull(codec.decode(valid + " HTML"))
    }
}
