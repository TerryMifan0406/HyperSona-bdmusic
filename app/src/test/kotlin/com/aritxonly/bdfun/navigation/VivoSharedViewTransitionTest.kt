package com.aritxonly.bdfun.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VivoSharedViewTransitionTest {
    @Test fun acceptsBothVivoBrandsAndLeavesOtherBrandsOnTheirExistingPath() {
        assertTrue(VivoSharedViewTransition.isVivoBrand("VIVO"))
        assertTrue(VivoSharedViewTransition.isVivoBrand("iQOO"))
        assertFalse(VivoSharedViewTransition.isVivoBrand("Xiaomi"))
        assertFalse(VivoSharedViewTransition.isVivoBrand("Google"))
    }

    @Test fun explicitCoordinateTokenTakesPrecedenceOverTheDescription() {
        assertTrue(VivoSharedViewTransition.usesWindowBounds("rect| window |Original screen bounds"))
        assertFalse(VivoSharedViewTransition.usesWindowBounds("rect|SCREEN|View bounds within the window"))
    }

    @Test fun usesScreenByDefaultAndUnderstandsLegacyWindowDescriptions() {
        assertFalse(VivoSharedViewTransition.usesWindowBounds(null))
        assertFalse(VivoSharedViewTransition.usesWindowBounds("rect"))
        assertFalse(VivoSharedViewTransition.usesWindowBounds("rect|View bounds in screen coordinates"))
        assertTrue(VivoSharedViewTransition.usesWindowBounds("rect|View bounds in window coordinates"))
    }
}
