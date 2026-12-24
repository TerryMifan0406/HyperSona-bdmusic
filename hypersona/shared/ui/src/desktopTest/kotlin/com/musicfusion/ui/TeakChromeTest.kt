package com.musicfusion.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.musicfusion.ui.design.MfThemeDefaults
import com.musicfusion.ui.teak.TeakContinuousCornerShape
import com.musicfusion.ui.teak.TeakDarkColors
import com.musicfusion.ui.teak.TeakHyperOsBlue
import com.musicfusion.ui.teak.TeakLightColors
import com.musicfusion.ui.teak.TeakPageScrollState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TeakChromeTest {

    @Test
    fun scrollStateAtTopKeepsChromeCollapsed() {
        val state = TeakPageScrollState()
        state.update(firstVisibleItemIndex = 0, offsetPx = 0f, density = 1f)
        assertEquals(0f, state.collapse)
        assertFalse(state.backRevealed)
        assertEquals(0f, state.materialProgress)
        assertEquals(0f, state.titleOffsetPx)
    }

    @Test
    fun scrollStateCollapsesOverFirstRange() {
        val state = TeakPageScrollState()
        state.update(firstVisibleItemIndex = 0, offsetPx = 75f, density = 1f)
        assertEquals(0.5f, state.collapse, 0.0001f)
        assertFalse(state.backRevealed)

        state.update(firstVisibleItemIndex = 0, offsetPx = 150f, density = 1f)
        assertEquals(1f, state.collapse)
        assertFalse(state.backRevealed)

        state.update(firstVisibleItemIndex = 0, offsetPx = 151f, density = 1f)
        assertTrue(state.backRevealed)
        assertEquals(151f, state.titleOffsetPx)
    }

    @Test
    fun scrollStateTreatsSecondItemAsFullyCollapsed() {
        val state = TeakPageScrollState()
        state.update(firstVisibleItemIndex = 1, offsetPx = 0f, density = 1f)
        assertEquals(1f, state.collapse)
        assertTrue(state.backRevealed)
        assertEquals(10_000f, state.titleOffsetPx)
    }

    @Test
    fun resetReturnsToTopState() {
        val state = TeakPageScrollState()
        state.update(firstVisibleItemIndex = 1, offsetPx = 40f, density = 1f)
        state.reset()
        assertEquals(0f, state.collapse)
        assertFalse(state.backRevealed)
        assertEquals(0f, state.materialProgress)
        assertEquals(0f, state.titleOffsetPx)
    }

    @Test
    fun continuousCornerShapeStaysInsideBounds() {
        val outline = TeakContinuousCornerShape(22.dp).createOutline(
            size = Size(100f, 100f),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(1f),
        )
        assertTrue(outline is Outline.Generic)
        val bounds = outline.bounds
        assertTrue(bounds.left >= -0.01f && bounds.top >= -0.01f)
        assertTrue(bounds.right <= 100.01f && bounds.bottom <= 100.01f)
    }

    @Test
    fun hyperOsAccentMatchesReferenceSwitchBlue() {
        val expected = Color(0xFF277AF5)
        assertEquals(expected, TeakHyperOsBlue)
        assertEquals(expected, TeakLightColors.primary)
        assertEquals(expected, TeakDarkColors.primary)
        assertEquals(expected, MfThemeDefaults.lightPrimary)
        assertEquals(expected, MfThemeDefaults.darkPrimary)
    }
}
