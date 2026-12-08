package com.anisync.android.presentation.notifications

import com.anisync.android.domain.ActivityKind
import com.anisync.android.domain.ActivityLikeNotification
import com.anisync.android.domain.ActivityMentionNotification
import com.anisync.android.domain.ActivityMessageNotification
import com.anisync.android.domain.ActivityReplyLikeNotification
import com.anisync.android.domain.ActivityReplyNotification
import com.anisync.android.domain.ActivityReplySubscribedNotification
import com.anisync.android.domain.ActivitySnapshot
import com.anisync.android.domain.AiringNotification
import com.anisync.android.domain.FollowRequestAcceptedNotification
import com.anisync.android.domain.FollowRequestNotification
import com.anisync.android.domain.FollowingNotification
import com.anisync.android.domain.Media
import com.anisync.android.domain.MediaDataChangeNotification
import com.anisync.android.domain.MediaSubmissionUpdateNotification
import com.anisync.android.domain.NotificationReadState
import com.anisync.android.domain.ThreadCommentLikeNotification
import com.anisync.android.domain.ThreadCommentMentionNotification
import com.anisync.android.domain.ThreadCommentReplyNotification
import com.anisync.android.domain.ThreadCommentSubscribedNotification
import com.anisync.android.domain.ThreadLikeNotification
import com.anisync.android.domain.User
import com.anisync.android.type.MediaType
import com.anisync.android.type.NotificationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationEntryTest {

    private fun user(id: Int, name: String = "User$id") = User(id = id, name = name, avatarUrl = null)

    private fun media(id: Int, title: String = "Anime$id") = Media(
        id = id,
        title = title,
        coverUrl = "https://img.example/$id.jpg",
        type = MediaType.ANIME
    )

    private val textSnap = ActivitySnapshot(kind = ActivityKind.TEXT, text = "<p>Hello</p>")

    private fun activityLike(id: Int, activityId: Int?, createdAt: Int, u: User) = ActivityLikeNotification(
        id = id,
        type = NotificationType.ACTIVITY_LIKE,
        createdAt = createdAt,
        context = "liked your activity",
        user = u,
        activityId = activityId,
        activity = textSnap
    )

    private fun activityReply(id: Int, activityId: Int?, createdAt: Int, u: User) = ActivityReplyNotification(
        id = id,
        type = NotificationType.ACTIVITY_REPLY,
        createdAt = createdAt,
        context = "replied to your activity",
        user = u,
        activityId = activityId,
        activity = textSnap
    )

    private fun activityReplyLike(id: Int, activityId: Int?, createdAt: Int, u: User) = ActivityReplyLikeNotification(
        id = id,
        type = NotificationType.ACTIVITY_REPLY_LIKE,
        createdAt = createdAt,
        context = "liked your activity reply",
        user = u,
        activityId = activityId,
        activity = textSnap
    )

    private fun activityReplySub(id: Int, activityId: Int?, createdAt: Int, u: User) = ActivityReplySubscribedNotification(
        id = id,
        type = NotificationType.ACTIVITY_REPLY_SUBSCRIBED,
        createdAt = createdAt,
        context = "replied to subscribed activity",
        user = u,
        activityId = activityId,
        activity = textSnap
    )

    private fun activityMention(id: Int, activityId: Int?, createdAt: Int, u: User) = ActivityMentionNotification(
        id = id,
        type = NotificationType.ACTIVITY_MENTION,
        createdAt = createdAt,
        context = "mentioned you",
        user = u,
        activityId = activityId,
        activity = textSnap
    )

    private fun activityMessage(id: Int, activityId: Int?, createdAt: Int, u: User) = ActivityMessageNotification(
        id = id,
        type = NotificationType.ACTIVITY_MESSAGE,
        createdAt = createdAt,
        context = "sent you a message",
        user = u,
        activityId = activityId,
        messagePreview = "<p>Hey there</p>"
    )

    @Test
    fun `grouping disabled keeps every notification individual including likes`() {
        val items = listOf(
            activityLike(3, 100, 300, user(1)),
            activityLike(2, 100, 200, user(2)),
            activityReply(1, 100, 100, user(3)),
        )
        val readState = NotificationReadState().anchoredTo(items, unreadCount = 2, hasMoreItems = false)

        val entries = buildNotificationEntries(items, readState, groupingEnabled = false)

        assertEquals(3, entries.size)
        assertTrue(entries.none { it.isGrouped })
        assertEquals(listOf("single_3", "single_2", "single_1"), entries.map { it.key })
        assertEquals(listOf(true, true, false), entries.map { it.isUnread })
    }

    @Test
    fun `cross-type activity notifications fold into one entry with priority breakdown and deduplicated actors`() {
        val yuki = user(1, "Yuki")
        val kira = user(2, "Kira")
        val hameru = user(3, "Hameru")
        val items = listOf(
            activityLike(10, 500, 1000, kira),
            activityReply(9, 500, 990, kira),
            activityMention(8, 500, 980, yuki),
            activityReplyLike(7, 500, 970, hameru),
            activityReplySub(6, 500, 960, hameru),
            activityMessage(5, 500, 950, yuki),
        )

        val entries = buildNotificationEntries(items, readState = null, groupingEnabled = true)

        assertEquals(1, entries.size)
        val entry = entries.single()
        assertEquals(NotificationGroupKind.ACTIVITY, entry.groupKind)
        assertTrue(entry.isMixed)
        assertEquals(6, entry.count)
        assertEquals(1000, entry.representative.createdAt)
        assertEquals(
            listOf(
                EventBreakdownItem(NotificationEventKind.MESSAGE, 1),
                EventBreakdownItem(NotificationEventKind.MENTION, 1),
                EventBreakdownItem(NotificationEventKind.REPLY, 2),
                EventBreakdownItem(NotificationEventKind.LIKE, 2),
            ),
            entry.breakdown
        )
        // Yuki (message/mention) leads, then Kira (reply), then Hameru (reply/like), each once.
        assertEquals(listOf(yuki, kira, hameru), entry.actors)
    }

    @Test
    fun `null activity ids never merge together`() {
        val items = listOf(
            activityLike(2, null, 200, user(1)),
            activityLike(1, null, 100, user(2)),
        )

        val entries = buildNotificationEntries(items, readState = null, groupingEnabled = true)

        assertEquals(2, entries.size)
        assertTrue(entries.none { it.isGrouped })
    }

    @Test
    fun `forum notifications on the same thread fold and pick highest priority comment`() {
        val items = listOf(
            ThreadLikeNotification(5, NotificationType.THREAD_LIKE, 500, "liked", user(1), threadId = 42, threadTitle = "Ep 28"),
            ThreadCommentSubscribedNotification(4, NotificationType.THREAD_SUBSCRIBED, 490, "commented", user(2), 42, "Ep 28", commentId = 401, commentPreview = "<p>Sub</p>"),
            ThreadCommentReplyNotification(3, NotificationType.THREAD_COMMENT_REPLY, 480, "replied", user(3), 42, "Ep 28", commentId = 301, commentPreview = "<p>Reply</p>"),
            ThreadCommentMentionNotification(2, NotificationType.THREAD_COMMENT_MENTION, 470, "mentioned", user(4), 42, "Ep 28", commentId = 201, commentPreview = "<p>Mention</p>"),
            ThreadCommentLikeNotification(1, NotificationType.THREAD_COMMENT_LIKE, 460, "liked", user(5), 42, "Ep 28", commentId = 101, commentPreview = "<p>Liked</p>"),
        )

        val entries = buildNotificationEntries(items, readState = null, groupingEnabled = true)

        assertEquals(1, entries.size)
        val entry = entries.single()
        assertEquals(NotificationGroupKind.THREAD, entry.groupKind)
        assertTrue(entry.isMixed)
        assertEquals(201, entry.primaryThreadComment()?.commentId)
    }

    @Test
    fun `follows fold into one burst while follow requests stay individual`() {
        val items = listOf(
            FollowingNotification(4, NotificationType.FOLLOWING, 400, "followed", user(1, "Aoi")),
            FollowRequestNotification(3, NotificationType.FOLLOW_REQUEST, 350, "requested", user(2, "Mika"), pending = true),
            FollowingNotification(2, NotificationType.FOLLOWING, 300, "followed", user(3, "Ren")),
            FollowRequestAcceptedNotification(1, NotificationType.FOLLOW_REQUEST_ACCEPTED, 200, "accepted", user(4, "Kai")),
        )

        val entries = buildNotificationEntries(items, readState = null, groupingEnabled = true)

        assertEquals(3, entries.size)
        val follows = entries.first { it.groupKind == NotificationGroupKind.FOLLOWS }
        assertEquals(2, follows.count)
        assertTrue(entries.any { it.representative is FollowRequestNotification && !it.isGrouped })
        assertTrue(entries.any { it.representative is FollowRequestAcceptedNotification && !it.isGrouped })
    }

    @Test
    fun `airing notifications for the same show fold while different shows stay separate`() {
        val op = media(21, "ONE PIECE")
        val frieren = media(154587, "Frieren")
        val items = listOf(
            AiringNotification(4, NotificationType.AIRING, 4000, episode = 1179, contexts = emptyList(), media = op),
            AiringNotification(3, NotificationType.AIRING, 3500, episode = 28, contexts = emptyList(), media = frieren),
            AiringNotification(2, NotificationType.AIRING, 3000, episode = 1178, contexts = emptyList(), media = op),
            AiringNotification(1, NotificationType.AIRING, 2000, episode = 1177, contexts = emptyList(), media = op),
        )

        val entries = buildNotificationEntries(items, readState = null, groupingEnabled = true)

        assertEquals(2, entries.size)
        val opEntry = entries.first { it.groupKind == NotificationGroupKind.AIRING }
        assertEquals(listOf(1177, 1178, 1179), opEntry.airedEpisodes())
        assertTrue(buildExpandedRows(opEntry).isEmpty())
    }

    @Test
    fun `media changes and submissions never group even on the same media`() {
        val m = media(99)
        val items = listOf(
            MediaDataChangeNotification(2, NotificationType.MEDIA_DATA_CHANGE, 200, "changed", "Reason A", 99, m),
            MediaDataChangeNotification(1, NotificationType.MEDIA_DATA_CHANGE, 190, "changed", "Reason B", 99, m),
            MediaSubmissionUpdateNotification(3, NotificationType.MEDIA_SUBMISSION_UPDATE, 210, emptyList(), "Accepted", "Note", m, null),
        )

        val entries = buildNotificationEntries(items, readState = null, groupingEnabled = true)

        assertEquals(3, entries.size)
        assertTrue(entries.none { it.isGrouped })
    }

    @Test
    fun `unread and read items on the same activity stay in separate New and Earlier groups`() {
        val items = listOf(
            activityReply(5, 700, 5000, user(1, "Kira")),
            activityLike(4, 700, 4900, user(2, "Sora")),
            activityLike(3, 700, 1000, user(3, "Hameru")),
            activityLike(2, 700, 900, user(4, "Ren")),
            activityLike(1, 700, 800, user(5, "Aoi")),
        )
        // Newest 2 are unread, older 3 are already read.
        val readState = NotificationReadState().anchoredTo(items, unreadCount = 2, hasMoreItems = false)

        val entries = buildNotificationEntries(items, readState, groupingEnabled = true)

        assertEquals(2, entries.size)
        val newEntry = entries[0]
        val earlierEntry = entries[1]
        assertTrue(newEntry.isUnread)
        assertEquals(2, newEntry.count)
        assertFalse(earlierEntry.isUnread)
        assertEquals(3, earlierEntry.count)
        assertTrue(newEntry.key != earlierEntry.key)
    }

    @Test
    fun `earlier groups split across gaps over 48 hours while new groups stay merged`() {
        val t0 = 1_000_000
        val threeDays = 72 * 60 * 60
        val items = listOf(
            activityLike(2, 800, t0, user(1)),
            activityLike(1, 800, t0 - threeDays, user(2)),
        )

        // Read tracking off: 48h window splits the 72h gap into two separate buckets.
        val untracked = buildNotificationEntries(items, readState = null, groupingEnabled = true)
        assertEquals(2, untracked.size)
        assertTrue(untracked[0].key != untracked[1].key)

        // Read tracking on with both unread: NEW has no time cutoff so both stay in one group.
        val allUnread = NotificationReadState().anchoredTo(items, unreadCount = 2, hasMoreItems = false)
        val trackedNew = buildNotificationEntries(items, allUnread, groupingEnabled = true)
        assertEquals(1, trackedNew.size)
        assertTrue(trackedNew.single().isUnread)
        assertEquals(2, trackedNew.single().count)
    }

    @Test
    fun `rows read from an open card keep their place in New`() {
        val items = listOf(
            FollowingNotification(3, NotificationType.FOLLOWING, 300, "followed", user(1, "Aoi")),
            FollowingNotification(2, NotificationType.FOLLOWING, 200, "followed", user(2, "Ren")),
            FollowingNotification(1, NotificationType.FOLLOWING, 100, "followed", user(3, "Kai")),
        )
        val read = NotificationReadState()
            .anchoredTo(items, unreadCount = 2, hasMoreItems = false)
            .markRead(items.take(2))

        val released = buildNotificationEntries(items, read, groupingEnabled = true)
        assertTrue(released.none { it.isUnread })

        val kept = buildNotificationEntries(items, read, groupingEnabled = true, readInPlace = setOf(3, 2))
        assertEquals(2, kept.size)
        assertTrue(kept[0].isUnread)
        assertEquals(listOf(3, 2), kept[0].all.map { it.id })
        assertEquals(listOf(1), kept[1].all.map { it.id })
        assertFalse(kept[1].isUnread)
    }

    @Test
    fun `expanded mixed activity pins mentions above replies and condenses multiple likes`() {
        val items = listOf(
            activityLike(6, 900, 600, user(1, "Hameru")),
            activityReply(5, 900, 590, user(2, "Kira")),
            activityLike(4, 900, 580, user(3, "Ren")),
            activityMention(3, 900, 570, user(4, "Yuki")),
            activityReply(2, 900, 560, user(5, "Sora")),
            activityLike(1, 900, 550, user(6, "Aoi")),
        )
        val entry = buildNotificationEntries(items, readState = null, groupingEnabled = true).single()

        val rows = buildExpandedRows(entry)

        assertEquals(4, rows.size)
        assertEquals(NotificationEventKind.MENTION, (rows[0] as ExpandedNotificationRow.Event).kind)
        assertEquals(NotificationEventKind.REPLY, (rows[1] as ExpandedNotificationRow.Event).kind)
        assertEquals(NotificationEventKind.REPLY, (rows[2] as ExpandedNotificationRow.Event).kind)
        val likesSummary = rows[3] as ExpandedNotificationRow.CollapsedSummary
        assertEquals(3, likesSummary.likesCount)
        assertEquals(3, likesSummary.actors.size)
    }

    @Test
    fun `expanded forum thread preserves comment ids and folds overflow comments with likes`() {
        val items = listOf(
            ThreadCommentReplyNotification(8, NotificationType.THREAD_COMMENT_REPLY, 800, "replied", user(1), 55, "Thread", commentId = 801, commentPreview = "<p>R1</p>"),
            ThreadCommentSubscribedNotification(7, NotificationType.THREAD_SUBSCRIBED, 790, "sub", user(2), 55, "Thread", commentId = 701, commentPreview = "<p>C1</p>"),
            ThreadCommentSubscribedNotification(6, NotificationType.THREAD_SUBSCRIBED, 780, "sub", user(3), 55, "Thread", commentId = 601, commentPreview = "<p>C2</p>"),
            ThreadCommentSubscribedNotification(5, NotificationType.THREAD_SUBSCRIBED, 770, "sub", user(4), 55, "Thread", commentId = 501, commentPreview = "<p>C3</p>"),
            ThreadCommentSubscribedNotification(4, NotificationType.THREAD_SUBSCRIBED, 760, "sub", user(5), 55, "Thread", commentId = 401, commentPreview = "<p>C4</p>"),
            ThreadCommentSubscribedNotification(3, NotificationType.THREAD_SUBSCRIBED, 750, "sub", user(6), 55, "Thread", commentId = 301, commentPreview = "<p>C5</p>"),
            ThreadLikeNotification(2, NotificationType.THREAD_LIKE, 740, "liked", user(7), 55, "Thread"),
            ThreadLikeNotification(1, NotificationType.THREAD_LIKE, 730, "liked", user(8), 55, "Thread"),
        )
        val entry = buildNotificationEntries(items, readState = null, groupingEnabled = true).single()

        val rows = buildExpandedRows(entry)

        // 1 reply + 4 visible subscribed comments + 1 summary row (2 likes + 1 overflow comment)
        assertEquals(6, rows.size)
        assertEquals(801, (rows[0] as ExpandedNotificationRow.Event).commentId)
        assertEquals(701, (rows[1] as ExpandedNotificationRow.Event).commentId)
        assertEquals(401, (rows[4] as ExpandedNotificationRow.Event).commentId)
        val summary = rows[5] as ExpandedNotificationRow.CollapsedSummary
        assertEquals(2, summary.likesCount)
        assertEquals(1, summary.extraCommentsCount)
    }

    @Test
    fun `expanded pure likes group lists individual likers`() {
        val items = listOf(
            activityLike(3, 950, 300, user(1, "Hameru")),
            activityLike(2, 950, 200, user(2, "Ren")),
            activityLike(1, 950, 100, user(3, "Sora")),
        )
        val entry = buildNotificationEntries(items, readState = null, groupingEnabled = true).single()

        val rows = buildExpandedRows(entry)

        assertEquals(3, rows.size)
        assertTrue(rows.all { it is ExpandedNotificationRow.Event && it.kind == NotificationEventKind.LIKE })
    }

    @Test
    fun `rich text bodies list what the cards flatten and skip the rest`() {
        val m = media(99)
        val reply = ThreadCommentReplyNotification(1, NotificationType.THREAD_COMMENT_REPLY, 100, "replied", user(1), 42, "Ep 28", commentId = 301, commentPreview = "<p>Reply</p>")
        val change = MediaDataChangeNotification(2, NotificationType.MEDIA_DATA_CHANGE, 100, "changed", "Reason A", 99, m)
        val blank = MediaDataChangeNotification(3, NotificationType.MEDIA_DATA_CHANGE, 100, "changed", " ", 99, m)
        val like = activityLike(id = 4, activityId = 7, createdAt = 100, u = user(2))

        assertEquals(listOf("<p>Reply</p>"), reply.richTextBodies())
        assertEquals(listOf("Reason A"), change.richTextBodies())
        assertEquals(emptyList<String>(), blank.richTextBodies())
        assertEquals(listOf("<p>Hello</p>"), like.richTextBodies())
    }
}
