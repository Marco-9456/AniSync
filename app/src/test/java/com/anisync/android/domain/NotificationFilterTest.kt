package com.anisync.android.domain

import com.anisync.android.type.NotificationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The inbox filters against AniList's notifications page, read from its script on 2026-12-07. */
class NotificationFilterTest {

    @Test
    fun `the top row follows AniList's order`() {
        assertEquals(
            listOf(
                NotificationFilter.ALL,
                NotificationFilter.AIRING,
                NotificationFilter.ACTIVITY,
                NotificationFilter.FORUM,
                NotificationFilter.FOLLOWS,
                NotificationFilter.MEDIA,
                NotificationFilter.SUBMISSIONS,
            ),
            NotificationFilter.sections,
        )
    }

    @Test
    fun `subsections ask for what AniList's do`() {
        val expected = mapOf(
            NotificationFilter.ACTIVITY_MESSAGES to setOf(NotificationType.ACTIVITY_MESSAGE),
            NotificationFilter.ACTIVITY_MENTIONS to setOf(NotificationType.ACTIVITY_MENTION),
            NotificationFilter.ACTIVITY_REPLIES to setOf(NotificationType.ACTIVITY_REPLY, NotificationType.ACTIVITY_REPLY_SUBSCRIBED),
            NotificationFilter.ACTIVITY_LIKES to setOf(NotificationType.ACTIVITY_LIKE, NotificationType.ACTIVITY_REPLY_LIKE),
            NotificationFilter.FORUM_MENTIONS to setOf(NotificationType.THREAD_COMMENT_MENTION),
            NotificationFilter.FORUM_REPLIES to setOf(NotificationType.THREAD_COMMENT_REPLY, NotificationType.THREAD_SUBSCRIBED),
            NotificationFilter.FORUM_LIKES to setOf(NotificationType.THREAD_LIKE, NotificationType.THREAD_COMMENT_LIKE),
        )
        assertEquals(expected, NotificationFilter.entries.filter { it.parent != null }.associateWith { it.types.toSet() })
        assertEquals(
            listOf(
                NotificationFilter.ACTIVITY_MESSAGES,
                NotificationFilter.ACTIVITY_MENTIONS,
                NotificationFilter.ACTIVITY_REPLIES,
                NotificationFilter.ACTIVITY_LIKES,
            ),
            NotificationFilter.ACTIVITY.children,
        )
        assertEquals(
            listOf(NotificationFilter.FORUM_MENTIONS, NotificationFilter.FORUM_REPLIES, NotificationFilter.FORUM_LIKES),
            NotificationFilter.FORUM.children,
        )
    }

    @Test
    fun `a section shows everything its subsections do and nothing more`() {
        for (section in NotificationFilter.sections.filter { it.children.isNotEmpty() }) {
            assertEquals(section.children.flatMap { it.types }.toSet(), section.types.toSet())
            section.children.forEach { assertEquals(section, it.section) }
        }
    }

    @Test
    fun `every type AniList sends has exactly one section besides All`() {
        val counted = NotificationFilter.sections
            .filter { it != NotificationFilter.ALL }
            .flatMap { it.types }
        assertEquals(counted.size, counted.toSet().size)
        assertTrue(
            "Missing from every section: ${NotificationType.knownEntries - counted.toSet()}",
            counted.toSet().containsAll(NotificationType.knownEntries),
        )
    }
}
