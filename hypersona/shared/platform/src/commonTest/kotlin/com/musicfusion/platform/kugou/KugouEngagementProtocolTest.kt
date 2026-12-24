package com.musicfusion.platform.kugou

import com.musicfusion.network.CancellationToken
import com.musicfusion.network.HttpMethod
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpResponse
import com.musicfusion.network.HttpTransport
import com.musicfusion.network.NetworkResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KugouEngagementProtocolTest {

    private val credential = KugouApiCredential(
        token = "TOK",
        userId = "12345",
        dfid = "-",
        mid = "abcdef1234567890",
    )

    @Test
    fun personalFmFeedbackBodyCarriesCurMarkPlaytimeAndOverplay() {
        val body = buildPersonalFmBody(
            clienttime = 1758182400000L,
            identity = KugouQrClientIdentity.DOCUMENTED,
            credential = credential,
            request = KugouPersonalFmRequest(
                mode = "radio",
                songPoolId = 2,
                action = "click_red",
                hash = "HASH123",
                songId = "778899",
                curMark = "MARK-X",
                playtimeSeconds = 42,
                isOverplay = true,
            ),
        )

        assertTrue(body.contains("\"clienttime\":1758182400000"))
        assertTrue(body.contains("\"action\":\"click_red\""))
        assertTrue(body.contains("\"mode\":\"radio\""))
        assertTrue(body.contains("\"song_pool_id\":2"))
        assertTrue(body.contains("\"hash\":\"HASH123\""))
        assertTrue(body.contains("\"songid\":\"778899\""))
        assertTrue(body.contains("\"cur_mark\":\"MARK-X\""))
        assertTrue(body.contains("\"playtime\":42"))
        assertTrue(body.contains("\"is_overplay\":1"))
    }

    @Test
    fun commentSendMatchesMd3GoldenRequest() {
        val spec = KugouCommentProtocol.send(
            clienttime = 1758182400,
            credential = credential,
            content = "测试评论",
            childrenId = "100285259",
            songTitle = "测试歌曲",
            mixSongId = "302362878",
        )

        assertEquals("POST", spec.method)
        assertEquals(
            """{"data":{"content":"测试评论","album_audio_id":"302362878","images":[]}}""",
            spec.body,
        )
        assertEquals("commentsv3/add", spec.params["r"])
        assertEquals(KugouCommentProtocol.SONG_CODE, spec.params["code"])
        assertEquals("100285259", spec.params["childrenid"])
        assertEquals("测试歌曲", spec.params["childrenname"])
        assertEquals("12345", spec.params["kugouid"])
        assertEquals("TOK", spec.params["clienttoken"])
        assertEquals("6", spec.params["ver"])
        assertEquals("3116", spec.params["appid"])
        assertEquals("11440", spec.params["clientver"])
        assertEquals("abcdef1234567890", spec.params["mid"])
        assertEquals("1758182400", spec.params["clienttime"])
        assertEquals("-", spec.params["uuid"])
        assertEquals("-", spec.params["dfid"])
        assertEquals("69c0d6331f5f09ce820bb5458656ccf1", spec.params["key"])
        assertNull(spec.params["signature"])
    }

    @Test
    fun commentReplyAndDeleteMatchMd3SignatureAndQuoteRules() {
        val reply = KugouCommentProtocol.reply(
            clienttime = 1758182400,
            credential = credential,
            content = "回复内容",
            childrenId = "100285259",
            songTitle = "测试歌曲",
            topCommentId = "678433417",
            replyCommentId = null,
            replyUserName = "小明",
            replyContent = "原评论",
        )

        assertEquals("POST", reply.method)
        assertNull(reply.body)
        assertEquals("commentsv2/reply", reply.params["r"])
        assertEquals("回复内容//@小明:原评论", reply.params["content"])
        assertEquals("678433417", reply.params["tid"])
        assertEquals("0", reply.params["pid"])
        assertEquals("1", reply.params["is_t"])
        assertEquals("4045fee0201228de18b625ff1499aed0", reply.params["key"])
        assertNull(reply.params["signature"])

        val nested = KugouCommentProtocol.reply(
            clienttime = 1758182400,
            credential = credential,
            content = "收到",
            childrenId = "100285259",
            songTitle = "",
            topCommentId = "678433417",
            replyCommentId = "222333",
            replyUserName = "小红",
            replyContent = "原回复//@小明:原评论",
        )
        assertEquals("收到//@小红:原回复//@小明:原评论", nested.params["content"])
        assertEquals("222333", nested.params["pid"])
        assertEquals("0", nested.params["is_t"])

        val delete = KugouCommentProtocol.delete(
            clienttime = 1758182400,
            credential = credential,
            commentId = "123",
            childrenId = "100285259",
            topCommentId = null,
        )
        assertEquals("GET", delete.method)
        assertEquals("commentsv2/delcomment", delete.params["r"])
        assertEquals("123", delete.params["cid"])
        assertEquals("100285259", delete.params["childrenid"])
        assertFalse(delete.params.containsKey("tid"))
        assertEquals("4045fee0201228de18b625ff1499aed0", delete.params["key"])
        assertNull(delete.params["signature"])
    }

    @Test
    fun commentWritesFailClosedWithoutCredentialAndSuccessParsesReceipt() {
        val noCredentialTransport = FixtureTransport("""{"status":1,"error_code":0}""")
        val noCredentialApi = KugouDiscoveryApi(noCredentialTransport, clock = FakeKugouClock())
        val noCredential = noCredentialApi.sendSongComment(
            KugouCommentPostRequest(
                content = "测试",
                mixSongId = "10",
                songTitle = "歌曲",
                specialId = "special",
            )
        )
        assertIs<KugouCloudResult.NoCredential>(noCredential)
        assertTrue(noCredentialTransport.requests.isEmpty())

        val transport = FixtureTransport("""{"status":1,"error_code":0}""")
        val api = KugouDiscoveryApi(transport, clock = FakeKugouClock(1_758_182_400_000L))
        val result = api.sendSongComment(
            KugouCommentPostRequest(
                content = "测试评论",
                mixSongId = "302362878",
                songTitle = "测试歌曲",
                specialId = "100285259",
            ),
            credential = credential,
        )

        assertTrue(result is KugouCloudResult.Success)
        val request = transport.requests.single()
        assertEquals(HttpMethod.POST, request.method)
        assertEquals("/index.php", request.url.path)
        assertTrue(request.bodySize > 0)
        assertTrue("r" in request.url.queryNames())
        assertTrue("key" in request.url.queryNames())
        assertFalse("signature" in request.url.queryNames())
    }

    @Test
    fun commentFailureSurfacesSafeServerMessage() {
        val transport = FixtureTransport(
            """{"status":0,"error_code":20018,"msg":"请先登录"}"""
        )
        val api = KugouDiscoveryApi(transport, clock = FakeKugouClock(1_758_182_400_000L))
        val result = api.deleteSongComment(
            KugouCommentDeleteRequest(
                commentId = "123",
                mixSongId = "10",
                specialId = "special",
            ),
            credential = credential,
        )

        val failure = assertIs<KugouCloudResult.Failure>(result)
        assertEquals("请先登录", failure.reason)
    }

    private class FixtureTransport(
        private val body: String,
    ) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()

        override fun execute(
            request: HttpRequest,
            cancellation: CancellationToken,
        ): NetworkResult<HttpResponse> {
            requests += request
            return NetworkResult.Success(
                HttpResponse(
                    200,
                    "application/json",
                    emptyList(),
                    body.encodeToByteArray(),
                )
            )
        }
    }
}
