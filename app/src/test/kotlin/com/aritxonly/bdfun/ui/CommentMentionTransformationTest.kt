package com.aritxonly.bdfun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.em
import com.aritxonly.bdfun.feature.comment.application.CommentDraftMention
import org.junit.Assert.assertEquals
import org.junit.Test

class CommentMentionTransformationTest {
    @Test
    fun onlyPickedMentionIsColoredAfterAnInlineEmote() {
        val raw = "[笑] @小明 @小明"
        val picked = "@小明"
        val start = raw.lastIndexOf(picked)
        val accent = Color(0xFFFB7299)
        val transformed = ComposerEmoteTransformation(
            raw,
            emotes = mapOf("[笑]" to "emoji"),
            mentions = listOf(CommentDraftMention(start = start, endExclusive = raw.length, name = "小明", mid = 42L)),
            mentionColor = accent,
        ).filter(AnnotatedString(raw))

        assertEquals("\u2003 @小明 @小明", transformed.text.text)
        val emoji = transformed.text.spanStyles.single { it.item.fontSize == 1.2.em }
        assertEquals(0, emoji.start)
        assertEquals(1, emoji.end)
        val span = transformed.text.spanStyles.single { it.item.color != Color.Unspecified }
        assertEquals(accent, span.item.color)
        assertEquals(transformed.text.text.lastIndexOf(picked), span.start)
        assertEquals(transformed.text.length, span.end)
        assertEquals(start, transformed.offsetMapping.transformedToOriginal(span.start))
    }
}
