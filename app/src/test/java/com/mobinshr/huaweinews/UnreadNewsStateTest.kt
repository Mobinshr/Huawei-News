package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnreadNewsStateTest {
    @Test
    fun firstLaunchMarksExistingCachedPostsAsAlreadySeen() {
        val readIds = UnreadNewsState.seedReadIds(
            currentReadIds = emptyList(),
            cachedNewsIds = listOf("old-1", "old-2"),
            initialized = false
        )

        assertFalse(UnreadNewsState.isUnread("old-1", readIds))
        assertFalse(UnreadNewsState.isUnread("old-2", readIds))
        assertTrue(UnreadNewsState.isUnread("new-1", readIds))
    }

    @Test
    fun laterSyncDoesNotSilentlyMarkNewPostsAsRead() {
        val baseline = UnreadNewsState.seedReadIds(
            currentReadIds = emptyList(),
            cachedNewsIds = listOf("old-1"),
            initialized = false
        )
        val afterSync = UnreadNewsState.seedReadIds(
            currentReadIds = baseline,
            cachedNewsIds = listOf("old-1", "new-1"),
            initialized = true
        )

        assertTrue(UnreadNewsState.isUnread("new-1", afterSync))
    }

    @Test
    fun openingArticleMarksOnlyThatPostAsRead() {
        val current = listOf("old-1")
        val updated = UnreadNewsState.markRead(current, "new-1")

        assertFalse(UnreadNewsState.isUnread("old-1", updated))
        assertFalse(UnreadNewsState.isUnread("new-1", updated))
        assertTrue(UnreadNewsState.isUnread("new-2", updated))
    }

    @Test
    fun markingSamePostReadDoesNotCreateDuplicateIds() {
        val updated = UnreadNewsState.markRead(
            currentReadIds = listOf("post-1", "post-2"),
            newsId = "post-1"
        )

        assertEquals(listOf("post-2", "post-1"), updated)
    }

    @Test
    fun readStateIsBounded() {
        val ids = (0 until UnreadNewsState.MAX_TRACKED_IDS + 20).map { "post-$it" }
        val bounded = UnreadNewsState.seedReadIds(
            currentReadIds = emptyList(),
            cachedNewsIds = ids,
            initialized = false
        )

        assertEquals(UnreadNewsState.MAX_TRACKED_IDS, bounded.size)
        assertFalse(UnreadNewsState.isUnread("post-1019", bounded))
        assertTrue(UnreadNewsState.isUnread("post-0", bounded))
    }
}
