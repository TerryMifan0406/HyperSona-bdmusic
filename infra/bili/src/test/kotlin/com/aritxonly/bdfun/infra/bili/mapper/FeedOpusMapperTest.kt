package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FeedOpusMapperTest {
    private val sample = JSONObject(
        """
        {
          "item": {
            "modules": [
              {"module_type": "MODULE_TYPE_TITLE", "module_title": {"text": "长文标题"}},
              {"module_type": "MODULE_TYPE_CONTENT", "module_content": {"paragraphs": [
                {"para_type": 1, "text": {"nodes": [
                  {"type": "TEXT_NODE_TYPE_WORD", "word": {"words": "第一段"}}
                ]}},
                {"para_type": 8, "heading": {"nodes": [
                  {"type": "TEXT_NODE_TYPE_WORD", "word": {"words": "小标题"}}
                ]}},
                {"para_type": 2, "pic": {"pics": [
                  {"url": "http://img/a.jpg", "width": 900, "height": 600}
                ]}},
                {"para_type": 1, "text": {"nodes": [
                  {"type": "TEXT_NODE_TYPE_RICH", "rich": {
                    "type": "RICH_TEXT_NODE_TYPE_AT", "text": "@用户", "orig_text": "@用户"
                  }}
                ]}}
              ]}}
            ]
          }
        }
        """.trimIndent(),
    )

    @Test fun fullParagraphsReplaceTruncatedSummary() {
        val content = mapOpusDetail(sample)
        assertNotNull(content)
        assertEquals("长文标题", content!!.title)
        assertEquals("第一段\n小标题\n@用户", content.text)
        assertEquals(1, content.images.size)
    }

    @Test fun missingContentDoesNotPretendToBeFullOpus() {
        assertNull(mapOpusDetail(JSONObject("""{"item":{"modules":[]}}""")))
    }

    @Test fun detailSummaryWithFoldFullNeedsFullOpusRequest() {
        val detail = JSONObject(
            """{"item":{"modules":{"module_dynamic":{"major":{"opus":{
              "summary":{"text":"前半段\n..."},"fold_action":["全文"]
            }}}}}}""",
        )
        assertEquals(true, dynamicDetailNeedsOpusDetail(detail))
        val complete = JSONObject(
            """{"item":{"modules":{"module_dynamic":{"major":{"opus":{
              "summary":{"text":"完整正文"}
            }}}}}}""",
        )
        assertEquals(false, dynamicDetailNeedsOpusDetail(complete))
    }
}
