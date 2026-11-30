package com.anisync.android.presentation.profile

import androidx.compose.runtime.saveable.SaverScope
import com.anisync.android.presentation.navigation.ActivityDetail
import com.anisync.android.presentation.navigation.CharacterDetails
import com.anisync.android.presentation.navigation.ForumThreadDetail
import com.anisync.android.presentation.navigation.LIST_DETAIL_PANE_SOURCE
import com.anisync.android.presentation.navigation.MediaDetails
import com.anisync.android.presentation.navigation.ReviewDetail
import com.anisync.android.presentation.navigation.StaffDetails
import com.anisync.android.presentation.navigation.StudioDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileTargetTest {

    private val saverScope = SaverScope { true }

    @Test
    fun `every target maps to its pane route`() {
        assertEquals(MediaDetails(21, LIST_DETAIL_PANE_SOURCE), ProfileTarget.Media(21).toPaneRoute())
        assertEquals(CharacterDetails(40), ProfileTarget.Character(40).toPaneRoute())
        assertEquals(StaffDetails(95), ProfileTarget.Staff(95).toPaneRoute())
        assertEquals(StudioDetails(18), ProfileTarget.Studio(18).toPaneRoute())
        assertEquals(
            ActivityDetail(100, targetReplyId = 7, profileColor = "blue"),
            ProfileTarget.Activity(100, replyId = 7, profileColor = "blue").toPaneRoute(),
        )
        assertEquals(
            ForumThreadDetail(55, "Discussion", commentId = 9, profileColor = "green"),
            ProfileTarget.Thread(55, "Discussion", commentId = 9, profileColor = "green").toPaneRoute(),
        )
        assertEquals(
            ReviewDetail(12, sourceScreen = LIST_DETAIL_PANE_SOURCE),
            ProfileTarget.Review(12).toPaneRoute(),
        )
    }

    @Test
    fun `ProfileTargetSaver round-trips every target variant and null`() {
        val cases = listOf(
            null,
            ProfileTarget.Media(21),
            ProfileTarget.Character(40),
            ProfileTarget.Staff(95),
            ProfileTarget.Studio(18),
            ProfileTarget.Activity(100, replyId = 7, profileColor = "blue"),
            ProfileTarget.Activity(101, replyId = 0, profileColor = null),
            ProfileTarget.Thread(55, title = "Thread", commentId = 9, profileColor = "pink"),
            ProfileTarget.Thread(56, title = "", commentId = 0, profileColor = null),
            ProfileTarget.Review(12),
        )
        cases.forEach { target ->
            val saved = with(ProfileTargetSaver) { saverScope.save(target) }
            val restored = saved?.let { ProfileTargetSaver.restore(it) }
            if (target == null) {
                assertNull(restored)
            } else {
                assertEquals(target, restored)
            }
        }
    }
}
