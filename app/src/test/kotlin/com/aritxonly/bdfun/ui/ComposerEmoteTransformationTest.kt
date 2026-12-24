package com.aritxonly.bdfun.ui

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Test

class ComposerEmoteTransformationTest {
    @Test fun mapsRecognizedTokensAndKeepsUnknownText() {
        val raw = "a[doge]b[unknown]"
        val result = ComposerEmoteTransformation(raw, mapOf("[doge]" to "url"))
            .filter(AnnotatedString(raw))
        assertEquals("a\u2003b[unknown]", result.text.text)
        assertEquals(1, result.offsetMapping.originalToTransformed(1))
        assertEquals(2, result.offsetMapping.originalToTransformed(7))
        assertEquals(7, result.offsetMapping.transformedToOriginal(2))
        assertEquals(raw.length, result.offsetMapping.transformedToOriginal(result.text.length))
    }
}
