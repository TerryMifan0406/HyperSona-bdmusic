package com.aritxonly.bdfun.feature.message.application

import com.aritxonly.bdfun.core.model.message.MessageNavigation

import com.aritxonly.bdfun.core.model.message.MessageItem
import org.junit.Assert.*
import org.junit.Test

class MessageOpenTargetTest {
    private val item = MessageItem(
        id = "one",
        title = "标题",
        content = "正文",
        time = 1,
        name = "姓名",
        avatar = "",
        navigation = MessageNavigation(
            aid = 1,
        ),
    )

    @Test fun videoIdentifierCanComeFromNativeLink() {
        val base = item.copy(navigation = MessageNavigation(nativeUri = "https://www.bilibili.com/video/BV1bY4y1v7Mb?x=1"))
        val resolved = normalizeMessageLink(base)
        assertEquals("BV1bY4y1v7Mb", resolved.bvid)
        assertEquals(MessageOpenTarget.Video(0, 0), messageOpenTarget(resolved, MessageFeedKind.Reply))
        assertEquals(123L, normalizeMessageLink(base.copy(navigation = MessageNavigation(nativeUri = "bilibili://video/av123"))).aid)
        assertEquals("", normalizeMessageLink(base.copy(navigation = MessageNavigation(nativeUri = "https://evil.example/video/BV1bY4y1v7Mb"))).bvid)
    }

    @Test fun bothNotificationListsKeepTheSecondaryVideoComment() {
        for (link in listOf(
            "bilibili://video/22222/?comment_root_id=33333&comment_secondary_id=44444",
            "bilibili://comment/detail/1/22222/33333/?anchor=44444",
        )) {
            val resolved = normalizeMessageLink(item.copy(navigation = MessageNavigation(nativeUri = link)))
            for (kind in listOf(MessageFeedKind.Reply, MessageFeedKind.Like)) {
                assertEquals(MessageOpenTarget.Video(33333, 44444), messageOpenTarget(resolved, kind))
            }
        }
    }

    @Test fun foldedVideoCommentLinkProvidesAidAndReplyAnchors() {
        val link = "bilibili://comment/msg_fold/1/22222/33333/11111/?anchor=44444&enterUri=bilibili://video/22222"
        val resolved = normalizeMessageLink(item.copy(navigation = MessageNavigation(nativeUri = link)))
        assertEquals(22222L, resolved.aid)
        assertEquals(MessageOpenTarget.Video(33333, 44444), messageOpenTarget(resolved, MessageFeedKind.Reply))
    }

    @Test fun nativeDynamicRoutesUseTheDynamicAndCommentIds() {
        for (link in listOf(
            "bilibili://following/detail/832703053858603029?comment_root_id=123&comment_secondary_id=456",
            "bilibili://comment/detail/17/832703053858603029/123/?anchor=456",
        )) {
            val resolved = normalizeMessageLink(item.copy(navigation = MessageNavigation(nativeUri = link)))
            assertEquals(MessageOpenTarget.Feed("832703053858603029", 123, 456),
                messageOpenTarget(resolved, MessageFeedKind.Reply))
        }
    }

    @Test fun explicitVideoLinkOverridesMismatchedBusinessId() {
        val resolved = normalizeMessageLink(item.copy(navigation = MessageNavigation(
            aid = 1234, businessId = 17, nativeUri = "bilibili://video/5678",
        )))
        assertEquals(5678L, resolved.aid)
        assertEquals(MessageOpenTarget.Video(0, 0), messageOpenTarget(resolved, MessageFeedKind.Reply))
    }

    @Test fun dynamicBusinessWithoutLinkUsesSubjectIdRegardlessOfLength() {
        for (subjectId in listOf(321L, 10_000_000_000L)) {
            val dynamic = item.copy(navigation = MessageNavigation(aid = subjectId, businessId = 17))
            assertEquals(MessageOpenTarget.Feed(subjectId.toString(), 0, 0),
                messageOpenTarget(dynamic, MessageFeedKind.Reply))
        }
    }

    @Test fun wrappedAlbumAndArticleCommentsUseNestedDynamicIdForLikesAndReplies() {
        for (type in listOf(11, 12)) {
            for (destination in listOf(
                "bilibili://following/detail/44444",
                "bilibili%3A%2F%2Ffollowing%2Fdetail%2F44444",
            )) {
                val link = "bilibili://comment/msg_fold/$type/22222/33333/11111/?anchor=55555&enterUri=$destination"
                val resolved = normalizeMessageLink(item.copy(navigation = MessageNavigation(aid = 22222, nativeUri = link)))
                for (kind in listOf(MessageFeedKind.Reply, MessageFeedKind.Like)) {
                    assertEquals(MessageOpenTarget.Feed("44444", 33333, 55555), messageOpenTarget(resolved, kind))
                }
            }
        }
    }

    @Test fun albumLinkResolvesByAlbumIdAndKeepsTheRootComment() {
        val direct = "bilibili://album/22222?comment_root_id=33333"
        val folded = "bilibili://comment/msg_fold/11/22222/33333/11111"
        for (link in listOf(direct, folded)) {
            val resolved = normalizeMessageLink(item.copy(navigation = MessageNavigation(
                nativeUri = link, targetRpid = 66666,
            )))
            assertEquals(MessageOpenTarget.Feed(null, 33333, 33333, albumId = "22222"),
                messageOpenTarget(resolved, MessageFeedKind.Like))
        }
    }

    @Test fun h5DynamicCommentUsesPageTypeAndBothCommentIds() {
        val link = "https://www.bilibili.com/h5/comment/sub?oid=321&pageType=17&root=11&comment_secondary_id=22"
        val resolved = normalizeMessageLink(item.copy(navigation = MessageNavigation(aid = 1, nativeUri = link)))
        assertEquals(MessageOpenTarget.Feed("321", 11, 22), messageOpenTarget(resolved, MessageFeedKind.Reply))
    }

    @Test fun nonVideoBusinessUsesFeedEvenWithBvid() {
        assertEquals(MessageOpenTarget.Feed(null, 0, 0), messageOpenTarget(item.copy(
            navigation = item.navigation.copy(
                aid = 0,
                bvid = "BV1",
                businessId = 2,
            ),
        ), MessageFeedKind.Like))
    }

    @Test fun opusDetailDeepLinkTakesPriorityForLikesAndReplies() {
        val dynamic = item.copy(navigation = item.navigation.copy(
            nativeUri = "bilibili://opus/detail/1073543151725051921?comment_root_id=11&comment_secondary_id=22",
            rootRpid = 11,
            targetRpid = 22,
        ))
        for (kind in listOf(MessageFeedKind.Like, MessageFeedKind.Reply)) {
            assertEquals(MessageOpenTarget.Feed("1073543151725051921", 11, 22), messageOpenTarget(dynamic, kind))
        }
    }

    @Test fun dynamicWebAndCommentLinksOpenWithoutVideoIdentifiers() {
        for (link in listOf(
            "https://www.bilibili.com/opus/321#reply11",
            "https://t.bilibili.com/321",
            "bilibili://comment?oid=321&comment_type=17",
        )) {
            val dynamic = item.copy(navigation = item.navigation.copy(aid = 0, nativeUri = link, rootRpid = 11))
            assertEquals(MessageOpenTarget.Feed("321", 11, 11), messageOpenTarget(dynamic, MessageFeedKind.Reply))
        }
    }

    @Test fun videoBusinessAcceptsBvidAndRejectsMissingBothIdentifiers() {
        for (business in listOf(0, 1)) {
            assertEquals(MessageOpenTarget.MissingVideo, messageOpenTarget(item.copy(
                navigation = item.navigation.copy(
                    aid = 0,
                    businessId = business,
                ),
            ), MessageFeedKind.Reply))
            assertEquals(MessageOpenTarget.Video(0, 0), messageOpenTarget(item.copy(
                navigation = item.navigation.copy(
                    aid = 0,
                    bvid = "BV1",
                    businessId = business,
                ),
            ), MessageFeedKind.Reply))
        }
    }

    @Test fun replyFocusPrefersTargetThenSourceThenRoot() {
        val reply = item.copy(
            navigation = item.navigation.copy(
                rootRpid = 11,
                targetRpid = 22,
                sourceRpid = 33,
            ),
        )
        assertEquals(MessageOpenTarget.Video(11, 22), messageOpenTarget(reply, MessageFeedKind.Reply))
        assertEquals(MessageOpenTarget.Video(11, 33), messageOpenTarget(reply.copy(navigation = reply.navigation.copy(targetRpid = 0)), MessageFeedKind.Reply))
        assertEquals(MessageOpenTarget.Video(11, 11), messageOpenTarget(reply.copy(navigation = reply.navigation.copy(targetRpid = 0, sourceRpid = 0)), MessageFeedKind.Reply))
    }

    @Test fun likeFocusKeepsOriginalSourceFallbackWithoutRootFallback() {
        assertEquals(MessageOpenTarget.Video(11, 0), messageOpenTarget(item.copy(
            navigation = item.navigation.copy(
                rootRpid = 11,
            ),
        ), MessageFeedKind.Like))
        assertEquals(MessageOpenTarget.Video(22, 22), messageOpenTarget(item.copy(
            navigation = item.navigation.copy(
                targetRpid = 22,
                sourceRpid = 33,
            ),
        ), MessageFeedKind.Like))
        assertEquals(MessageOpenTarget.Video(33, 33), messageOpenTarget(item.copy(
            navigation = item.navigation.copy(
                sourceRpid = 33,
            ),
        ), MessageFeedKind.Like))
    }
}
