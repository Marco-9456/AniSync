package com.anisync.android.presentation.profile.sections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.data.WhatsNewItem
import com.anisync.android.domain.SocialUser
import com.anisync.android.presentation.components.LocalWhatsNew
import com.anisync.android.presentation.components.SegmentedTabGroup
import com.anisync.android.presentation.components.UserAvatar
import com.anisync.android.presentation.components.menu.Menu
import com.anisync.android.presentation.navigation.MorphCardHost
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.navigation.morphCard
import com.anisync.android.presentation.navigation.rememberMorphSource
import com.anisync.android.presentation.profile.PeopleOrder
import com.anisync.android.presentation.profile.ProfileSocialTab
import com.anisync.android.presentation.profile.ProfileUiState
import com.anisync.android.presentation.profile.components.CancelFollowRequestDialog
import com.anisync.android.presentation.profile.components.UnfollowDialog
import com.anisync.android.presentation.profile.components.UserLinkItems
import com.anisync.android.presentation.profile.viewerOwnsProfile
import com.anisync.android.presentation.util.pluralStringResourceOrDefault
import com.anisync.android.presentation.util.rememberIntegerFormat

private val PeopleTabs = listOf(ProfileSocialTab.FOLLOWING, ProfileSocialTab.FOLLOWERS, ProfileSocialTab.MUTUALS)
private val OwnPeopleTabsWithRequests = PeopleTabs + ProfileSocialTab.REQUESTS

@Composable
internal fun PeopleSwitcher(
    uiState: ProfileUiState,
    onSelect: (ProfileSocialTab) -> Unit,
    onOrderSelected: (PeopleOrder) -> Unit
) {
    // The website shows requests only while the account takes them.
    val takesRequests = uiState.viewerOwnsProfile && uiState.profile?.takesFollowRequests == true
    val selected = uiState.selectedSocialTab
        .takeUnless { it.isForum || (it == ProfileSocialTab.REQUESTS && !takesRequests) }
        ?: ProfileSocialTab.FOLLOWING
    val whatsNewStore = LocalWhatsNew.current
    LaunchedEffect(selected) {
        whatsNewStore.markSeen(WhatsNewItem.PROFILE_PEOPLE_MOVED)
        if (selected == ProfileSocialTab.MUTUALS) whatsNewStore.markSeen(WhatsNewItem.PROFILE_MUTUALS)
    }
    val numbers = rememberIntegerFormat()
    Column(modifier = Modifier.fillMaxWidth()) {
        SegmentedTabGroup(
            options = if (takesRequests) OwnPeopleTabsWithRequests else PeopleTabs,
            selected = selected,
            onSelect = onSelect,
            label = { tab ->
                val total = peopleTotal(uiState, tab)
                val name = stringResource(if (tab == ProfileSocialTab.MUTUALS) R.string.profile_people_mutual else tab.labelRes)
                if (total != null) stringResource(R.string.profile_people_tab, name, numbers.format(total)) else name
            },
            fillEqually = true,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        // An empty list says so below, with nothing to count or order. Requests have no order to pick.
        if (selected != ProfileSocialTab.REQUESTS && peopleTotal(uiState, selected) != 0) Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp)
        ) {
            val total = peopleTotal(uiState, selected)
            val order = stringResource(uiState.peopleOrder.phraseRes)
            Text(
                text = if (total != null) {
                    stringResource(
                        R.string.profile_people_summary,
                        pluralStringResourceOrDefault(R.plurals.profile_people_count, total, numbers.format(total)),
                        order
                    )
                } else {
                    order
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            PeopleOrderButton(selected = uiState.peopleOrder, onSelect = onOrderSelected)
        }
    }
}

private fun peopleTotal(uiState: ProfileUiState, tab: ProfileSocialTab): Int? = when (tab) {
    ProfileSocialTab.FOLLOWING -> uiState.followingTotal
    ProfileSocialTab.FOLLOWERS -> uiState.followersTotal
    ProfileSocialTab.MUTUALS -> uiState.mutualsTotal
    else -> null
}

@Composable
private fun PeopleOrderButton(selected: PeopleOrder, onSelect: (PeopleOrder) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val labels = PeopleOrder.entries.associateWith { stringResource(it.labelRes) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.SwapVert, contentDescription = stringResource(R.string.profile_people_sort))
        }
        Menu(expanded = open, onDismissRequest = { open = false }) {
            PeopleOrder.entries.forEach { order ->
                item(
                    text = labels.getValue(order),
                    selected = order == selected,
                    onClick = {
                        open = false
                        if (order != selected) onSelect(order)
                    }
                )
            }
        }
    }
}

/** Followers and following, whose profiles grow out of their rows. */
private const val PeopleSource = "profile_people"

@Composable
internal fun FollowRequestRow(
    user: SocialUser,
    isAnswering: Boolean,
    onClick: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val morph = rememberMorphSource(Morphs.USER, user.name, PeopleSource)
    MorphCardHost(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .morphCard(morph?.key, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClickLabel = user.name) {
                    morph?.offer()
                    onClick()
                }
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
        ) {
            UserAvatar(contentDescription = null, size = 44.dp, url = user.avatarUrl)
            Text(
                text = user.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(onClick = onAccept, enabled = !isAnswering) {
                Text(stringResource(R.string.follow_request_accept), maxLines = 1)
            }
            OutlinedButton(onClick = onDecline, enabled = !isAnswering) {
                Text(stringResource(R.string.follow_request_decline), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun PersonRow(
    user: SocialUser,
    showFollow: Boolean,
    onClick: () -> Unit,
    onToggleFollow: () -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val removeLabel = stringResource(R.string.a11y_remove_follower)
    val unfollowLabel = stringResource(R.string.profile_unfollow_confirm)
    var menuOpen by remember { mutableStateOf(false) }
    var confirmUnfollow by remember { mutableStateOf(false) }
    var confirmCancelRequest by remember { mutableStateOf(false) }
    val morph = rememberMorphSource(Morphs.USER, user.name, PeopleSource)

    MorphCardHost(modifier = modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .morphCard(morph?.key, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClickLabel = user.name) {
                morph?.offer()
                onClick()
            }
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
    ) {
        UserAvatar(contentDescription = null, size = 44.dp, url = user.avatarUrl)
        Text(
            text = user.name,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showFollow && !user.isFollowing) {
            FilledTonalButton(
                onClick = if (user.isFollowRequested) {
                    { confirmCancelRequest = true }
                } else {
                    onToggleFollow
                },
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding
            ) {
                Icon(
                    if (user.isFollowRequested) Icons.Default.Schedule else Icons.Default.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    stringResource(
                        when {
                            user.isFollowRequested -> R.string.profile_follow_requested
                            user.takesFollowRequests -> R.string.profile_person_request
                            else -> R.string.profile_follow
                        }
                    ),
                    maxLines = 1
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.profile_person_menu, user.name))
            }
            Menu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                UserLinkItems(name = user.name, onClose = { menuOpen = false })
                if (showFollow && user.isFollowing) {
                    gap()
                    item(
                        text = unfollowLabel,
                        leadingIcon = Icons.Default.PersonRemove,
                        onClick = {
                            menuOpen = false
                            confirmUnfollow = true
                        }
                    )
                }
                if (onRemove != null) {
                    gap()
                    item(
                        text = removeLabel,
                        leadingIcon = Icons.Default.PersonRemove,
                        destructive = true,
                        onClick = {
                            menuOpen = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
    }

    if (confirmUnfollow) {
        UnfollowDialog(
            name = user.name,
            onConfirm = {
                confirmUnfollow = false
                onToggleFollow()
            },
            onDismiss = { confirmUnfollow = false },
            takesRequests = user.takesFollowRequests
        )
    }

    if (confirmCancelRequest) {
        CancelFollowRequestDialog(
            name = user.name,
            onConfirm = {
                confirmCancelRequest = false
                onToggleFollow()
            },
            onDismiss = { confirmCancelRequest = false }
        )
    }
}
