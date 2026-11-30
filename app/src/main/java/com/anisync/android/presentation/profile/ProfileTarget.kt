package com.anisync.android.presentation.profile

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.anisync.android.presentation.navigation.ActivityDetail
import com.anisync.android.presentation.navigation.CharacterDetails
import com.anisync.android.presentation.navigation.ForumThreadDetail
import com.anisync.android.presentation.navigation.LIST_DETAIL_PANE_SOURCE
import com.anisync.android.presentation.navigation.MediaDetails
import com.anisync.android.presentation.navigation.ReviewDetail
import com.anisync.android.presentation.navigation.StaffDetails
import com.anisync.android.presentation.navigation.StudioDetails

/**
 * The item opened inside Profile's detail pane on expanded, large, and extra-large windows.
 */
sealed interface ProfileTarget {
    data class Media(val id: Int) : ProfileTarget
    data class Character(val id: Int) : ProfileTarget
    data class Staff(val id: Int) : ProfileTarget
    data class Studio(val id: Int) : ProfileTarget
    data class Activity(val id: Int, val replyId: Int = 0, val profileColor: String? = null) : ProfileTarget
    data class Thread(
        val id: Int,
        val title: String = "",
        val commentId: Int = 0,
        val profileColor: String? = null,
    ) : ProfileTarget
    data class Review(val id: Int) : ProfileTarget
}

internal fun ProfileTarget.toPaneRoute(): Any = when (this) {
    is ProfileTarget.Media -> MediaDetails(id, LIST_DETAIL_PANE_SOURCE)
    is ProfileTarget.Character -> CharacterDetails(id)
    is ProfileTarget.Staff -> StaffDetails(id)
    is ProfileTarget.Studio -> StudioDetails(id)
    is ProfileTarget.Activity -> ActivityDetail(id, targetReplyId = replyId, profileColor = profileColor)
    is ProfileTarget.Thread -> ForumThreadDetail(id, title, commentId = commentId, profileColor = profileColor)
    is ProfileTarget.Review -> ReviewDetail(id, sourceScreen = LIST_DETAIL_PANE_SOURCE)
}

internal val ProfileTargetSaver: Saver<ProfileTarget?, Any> = listSaver(
    save = { target ->
        when (target) {
            is ProfileTarget.Media -> listOf("media", target.id)
            is ProfileTarget.Character -> listOf("character", target.id)
            is ProfileTarget.Staff -> listOf("staff", target.id)
            is ProfileTarget.Studio -> listOf("studio", target.id)
            is ProfileTarget.Activity -> listOf("activity", target.id, target.replyId, target.profileColor.orEmpty())
            is ProfileTarget.Thread -> listOf("thread", target.id, target.title, target.commentId, target.profileColor.orEmpty())
            is ProfileTarget.Review -> listOf("review", target.id)
            null -> emptyList()
        }
    },
    restore = { saved ->
        when (saved.getOrNull(0)) {
            "media" -> ProfileTarget.Media(saved[1] as Int)
            "character" -> ProfileTarget.Character(saved[1] as Int)
            "staff" -> ProfileTarget.Staff(saved[1] as Int)
            "studio" -> ProfileTarget.Studio(saved[1] as Int)
            "activity" -> ProfileTarget.Activity(
                id = saved[1] as Int,
                replyId = saved[2] as Int,
                profileColor = (saved[3] as String).ifEmpty { null },
            )
            "thread" -> ProfileTarget.Thread(
                id = saved[1] as Int,
                title = saved[2] as String,
                commentId = saved[3] as Int,
                profileColor = (saved[4] as String).ifEmpty { null },
            )
            "review" -> ProfileTarget.Review(saved[1] as Int)
            else -> null
        }
    },
)
