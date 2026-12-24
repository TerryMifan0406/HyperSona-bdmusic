package com.aritxonly.bdfun.core.domain.rollout

import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.bdfun.core.model.settings.SettingOption
import com.aritxonly.bdfun.core.model.settings.SettingValue
import org.junit.Assert.*
import org.junit.Test

class RemoteSettingsTest {
    private val design = Setting("design_style", "dropdown", "设计风格", null, SettingValue.Number(1),
        (1..3).map { SettingOption("风格 $it", SettingValue.Number(it)) }, cloudManaged = true)
    private val other = design.copy(prefName = "other", cloudManaged = false)

    @Test fun originAndCouiAreReleasedTogetherOnlyToTheConfiguredCohort() {
        val config = RemoteSettingsConfig(1, emptyMap(),
            SettingsRollout(15, 120, mapOf("design_style" to SettingExposure(visible = true))))
        assertNull(SettingsExposure().project(design))
        assertEquals(design, config.exposure(14, 120).project(design))
        assertEquals(15, (0..99).count { config.exposure(it, 120).project(design) != null })
        assertNull(config.exposure(0, 119).project(design))
        assertNull(config.copy(rollout = null).exposure(0, 120).project(design))
    }

    @Test fun remoteFieldsCanHideAnySettingAndOnlyFilterPackagedOptions() {
        val rules = mapOf(
            "design_style" to SettingExposure(visible = false),
            "other" to SettingExposure(options = setOf(SettingValue.Number(2), SettingValue.Number(999))),
        )
        val exposure = SettingsExposure(rules)
        assertNull(exposure.project(design.copy(cloudManaged = false)))
        val projected = requireNotNull(exposure.project(other))
        assertEquals(listOf(SettingValue.Number(2)), projected.options.map { it.value })
        assertEquals(SettingValue.Number(2), projected.default)
        assertEquals(3, other.options.size)
    }

    @Test fun rolloutOverridesOnlySpecifiedFieldsAndCannotBeReplacedByOlderRevision() {
        val base = mapOf("other" to SettingExposure(false, setOf(SettingValue.Number(2))))
        val previous = RemoteSettingsConfig(1, base)
        val active = RemoteSettingsConfig(2, base, SettingsRollout(100, 0, mapOf("other" to SettingExposure(true))))
        assertEquals(1, active.exposure(42, 1).project(other)?.options?.size)
        assertTrue(active.canReplace(previous))
        assertFalse(previous.canReplace(active))
        assertFalse(active.copy(rules = emptyMap()).canReplace(active))
        assertTrue(active.canReplace(active))
    }
}
