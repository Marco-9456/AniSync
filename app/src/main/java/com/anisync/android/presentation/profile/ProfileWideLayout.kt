package com.anisync.android.presentation.profile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.anisync.android.R
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.UserProfile
import com.anisync.android.presentation.components.AppCircularProgressIndicator
import com.anisync.android.presentation.components.AsyncRichTextRenderer
import com.anisync.android.presentation.components.DataAgeRow
import com.anisync.android.presentation.components.navigation.BackTrailButton
import com.anisync.android.presentation.navigation.AdaptivePaneDragHandle
import com.anisync.android.presentation.navigation.COLLAPSED_PANE_ANCHOR
import com.anisync.android.presentation.navigation.LIST_EXPANSION_ANCHORS
import com.anisync.android.presentation.navigation.LIST_OPEN_ANCHORS
import com.anisync.android.presentation.navigation.LocalNavAnimatedScope
import com.anisync.android.presentation.navigation.LocalNavSharedScope
import com.anisync.android.presentation.navigation.PaneDetailHost
import com.anisync.android.presentation.navigation.closestOpenAnchorIndex
import com.anisync.android.presentation.navigation.rememberAniSyncPaneDirective
import com.anisync.android.presentation.profile.components.AvatarPlaceholder
import com.anisync.android.presentation.profile.components.IdentityPlaceholder
import com.anisync.android.presentation.profile.components.ProfileAccounts
import com.anisync.android.presentation.profile.components.ProfileActionButtons
import com.anisync.android.presentation.profile.components.ProfileAvatarHalfSize
import com.anisync.android.presentation.profile.components.ProfileBannerSurface
import com.anisync.android.presentation.profile.components.ProfileCardSettingsButton
import com.anisync.android.presentation.profile.components.ProfileHeaderAvatar
import com.anisync.android.presentation.profile.components.ProfileIdentityInfo
import com.anisync.android.presentation.profile.components.ProfileMenuButton
import com.anisync.android.presentation.profile.components.ProfileRails
import com.anisync.android.presentation.profile.components.ProfileSettingsButton
import com.anisync.android.presentation.profile.components.bandChromeColors
import com.anisync.android.presentation.profile.components.bannerChromeColors
import com.anisync.android.presentation.profile.lists.ProfileListFilterPanel
import com.anisync.android.presentation.profile.lists.ProfileListSheet
import com.anisync.android.presentation.profile.sections.ProfileAboutExtras
import com.anisync.android.presentation.util.ContainerAdaptiveScope
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.presentation.util.PaneSheetHost
import com.anisync.android.presentation.util.TwoPaneDefaults
import com.anisync.android.presentation.util.TwoPaneRow
import com.anisync.android.presentation.util.profileGridColumns

private val WideBannerHeight = 168.dp

/** T4's card is 140dp on a 312dp column, and T5's short window takes 120dp. */
private const val WideBannerAspect = 0.43f
private val WideBannerMinHeight = 120.dp

/** How tall the banner card stands when it is [width] wide, in a window [compactHeight] or not. */
internal fun wideBannerHeight(width: Dp, compactHeight: Boolean): Dp =
    if (compactHeight) WideBannerMinHeight else (width * WideBannerAspect).coerceIn(WideBannerMinHeight, WideBannerHeight)

/** The least room between the avatar and the actions for the two to share a row. */
private val WideActionsGap = 12.dp

/** T4's identity pane, the narrowest that holds the banner card, the avatar and the actions. */
private val IdentityPaneMinWidth = 344.dp

/** Without a banner the column keeps only the controls that sat on it, in a row of this height. */
private val WideChromeRowHeight = 48.dp

private val WideBannerInset = 8.dp
private val WideContentInset = 4.dp
private val WideGutterStart = 16.dp

/** The tabs sit this far into their strip, and the banner card's top lines up with them. */
private val TabsTopInset = 6.dp

/** T2's filter panel, and the pane width from which it sits beside the rows. */
private val ListFilterPanelWidth = 336.dp
private val ListFilterPanelMinWidth = 720.dp

/** T1 lays the Overview out in two 388dp columns, which needs about this much pane. */
private val OverviewColumnsMinWidth = 720.dp

private val PROFILE_FRACTION_ANCHORS = listOf(0.26f, 0.32f, 0.40f)
private const val PROFILE_MAX_FRACTION = 0.46f
private const val DEFAULT_LIST_FRACTION = 1f / 3f
private const val COLLAPSE_THRESHOLD = 0.04f

/**
 * Wide profile layout built on M3 Adaptive [ListDetailPaneScaffold].
 *
 * Panes sit in canonical order: Identity (leading), Tabs (primary), Detail (trailing).
 * - Idle on Medium through Extra-Large: Identity + Tabs (resizable via saved profile split).
 * - Item selected on Expanded / Large (2 panes): Tabs + Detail, with Identity smoothly sliding out.
 * - Item selected on Extra-Large (3 panes): Identity + Tabs + Detail side by side.
 */
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun ProfileWideLayout(
    profile: UserProfile,
    uiState: ProfileUiState,
    dataAgeLabel: String?,
    isOwnProfile: Boolean,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    onAction: (ProfileAction) -> Unit,
    onSettingsClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    unreadNotificationCount: Int,
    onMediaClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onStaffClick: (Int) -> Unit,
    onVoiceActorClick: (Int) -> Unit,
    onStudioClick: (Int) -> Unit,
    onUserClick: (String) -> Unit,
    onThreadClick: (threadId: Int, threadTitle: String) -> Unit,
    onCommentClick: (threadId: Int, commentId: Int, threadTitle: String) -> Unit,
    onActivityClick: (Int) -> Unit,
    onLastReplyClick: (activityId: Int, replyId: Int) -> Unit,
    onReviewClick: (MediaReview) -> Unit,
    accounts: ProfileAccounts?,
    onShareStats: () -> Unit,
    onShareFavourites: () -> Unit,
    statsColumns: Int,
    onOpenRecap: (String) -> Unit,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
    navController: NavHostController? = null,
    selectedTarget: ProfileTarget? = null,
    onSelectTarget: (ProfileTarget?) -> Unit = {},
) {
    val adaptive = LocalAdaptiveInfo.current
    val appSettings = LocalAppSettings.current
    val canOpenDetailPane = adaptive.supportsTwoPane && navController != null
    val detailOpen = canOpenDetailPane && selectedTarget != null
    val showThreePanes = detailOpen && adaptive.supportsThreePane
    val showIdentityPane = !detailOpen || showThreePanes

    // Retain the last non-null target while AnimatedPane runs its exit transition.
    var lastTarget by remember { mutableStateOf(selectedTarget) }
    if (selectedTarget != null) lastTarget = selectedTarget

    val directive = rememberAniSyncPaneDirective(
        maxHorizontalPartitions = if (adaptive.supportsThreePane) 3 else 2,
    )

    val scaffoldValue = ThreePaneScaffoldValue(
        primary = PaneAdaptedValue.Expanded,
        secondary = if (showIdentityPane) PaneAdaptedValue.Expanded else PaneAdaptedValue.Hidden,
        tertiary = if (detailOpen) PaneAdaptedValue.Expanded else PaneAdaptedValue.Hidden,
    )

    val gutterPadding = if (isOwnProfile) TwoPaneDefaults.GutterPadding else PaddingValues(16.dp)
    val paneCorner by animateDpAsState(
        targetValue = if (detailOpen) 24.dp else 0.dp,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "ProfilePaneCorner",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (detailOpen) {
                    Modifier
                        .background(TwoPaneDefaults.gutterColor)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(gutterPadding)
                } else {
                    Modifier
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                        .padding(start = WideGutterStart, top = 12.dp, end = 16.dp, bottom = 16.dp)
                }
            ),
    ) {
        val availableWidth = maxWidth
        val profileOpenAnchors = remember(availableWidth) {
            val minFraction = identityMinFraction(availableWidth)
            PROFILE_FRACTION_ANCHORS
                .map { it.coerceAtLeast(minFraction) }
                .distinct()
                .map { PaneExpansionAnchor.Proportion(it) }
        }
        val activeAnchors = if (detailOpen) LIST_EXPANSION_ANCHORS else profileOpenAnchors
        val activeInitialIndex = remember(detailOpen, profileOpenAnchors, directive.excludedBounds) {
            if (directive.excludedBounds.isNotEmpty()) {
                -1
            } else if (detailOpen) {
                1 + closestOpenAnchorIndex(appSettings.paneListFraction.value, LIST_OPEN_ANCHORS)
            } else {
                closestOpenAnchorIndex(appSettings.paneProfileFraction.value, profileOpenAnchors)
            }
        }
        val paneExpansionState = rememberPaneExpansionState(
            keyProvider = scaffoldValue,
            anchors = activeAnchors,
            initialAnchoredIndex = activeInitialIndex,
            anchoringAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        )

        LaunchedEffect(paneExpansionState, detailOpen, showThreePanes, directive.excludedBounds) {
            if (showThreePanes) return@LaunchedEffect
            if (directive.excludedBounds.isEmpty() && paneExpansionState.isUnspecified()) {
                val saved = if (detailOpen) {
                    appSettings.paneListFraction.value.takeIf { it > COLLAPSE_THRESHOLD } ?: DEFAULT_LIST_FRACTION
                } else {
                    appSettings.paneProfileFraction.value.coerceAtLeast(identityMinFraction(availableWidth))
                }
                paneExpansionState.setFirstPaneProportion(saved)
            }
            snapshotFlow { paneExpansionState.currentAnchor }
                .collect { anchor ->
                    val proportion = (anchor as? PaneExpansionAnchor.Proportion)?.proportion
                        ?: return@collect
                    if (detailOpen) {
                        if (proportion > COLLAPSE_THRESHOLD) appSettings.setPaneListFraction(proportion)
                    } else {
                        appSettings.setPaneProfileFraction(proportion)
                    }
                }
        }

        fun closeDetail() {
            if (paneExpansionState.currentAnchor == COLLAPSED_PANE_ANCHOR) {
                val saved = appSettings.paneListFraction.value
                val restored = if (saved > COLLAPSE_THRESHOLD) saved else DEFAULT_LIST_FRACTION
                paneExpansionState.setFirstPaneProportion(restored)
            }
            onSelectTarget(null)
        }

        BackHandler(enabled = detailOpen) { closeDetail() }

        val paneSurfaceColor = if (detailOpen) {
            TwoPaneDefaults.paneColor
        } else {
            MaterialTheme.colorScheme.background
        }

        ListDetailPaneScaffold(
            directive = directive,
            value = scaffoldValue,
            paneExpansionState = paneExpansionState,
            paneExpansionDragHandle = if (showThreePanes) {
                null
            } else {
                { state ->
                    if (detailOpen) {
                        AdaptivePaneDragHandle(
                            state = state,
                            openAnchors = LIST_OPEN_ANCHORS,
                            savedFraction = { appSettings.paneListFraction.value },
                            allowCollapse = true,
                        )
                    } else {
                        AdaptivePaneDragHandle(
                            state = state,
                            openAnchors = profileOpenAnchors,
                            savedFraction = { appSettings.paneProfileFraction.value },
                            allowCollapse = false,
                        )
                    }
                }
            },
            listPane = {
                AnimatedPane(modifier = Modifier.preferredWidth(360.dp)) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(paneCorner.coerceAtLeast(0.dp)),
                        color = paneSurfaceColor,
                    ) {
                        PaneSheetHost {
                            ProfileIdentityColumn(
                                profile = profile,
                                uiState = uiState,
                                dataAgeLabel = dataAgeLabel,
                                isOwnProfile = isOwnProfile,
                                onAction = onAction,
                                onNotificationsClick = onNotificationsClick,
                                unreadNotificationCount = unreadNotificationCount,
                                accounts = accounts,
                                onSettingsClick = onSettingsClick,
                                onBackClick = onBackClick,
                                modifier = if (detailOpen) Modifier.padding(horizontal = 8.dp, vertical = 8.dp) else Modifier,
                            )
                        }
                    }
                }
            },
            detailPane = {
                AnimatedPane(modifier = Modifier.preferredWidth(0.35f)) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(paneCorner.coerceAtLeast(0.dp)),
                        color = paneSurfaceColor,
                    ) {
                        PaneSheetHost {
                            val listSharedScope = if (canOpenDetailPane) null else sharedTransitionScope
                            val listAnimatedScope = if (canOpenDetailPane) null else animatedVisibilityScope
                            CompositionLocalProvider(
                                LocalNavSharedScope provides if (canOpenDetailPane) null else LocalNavSharedScope.current,
                                LocalNavAnimatedScope provides if (canOpenDetailPane) null else LocalNavAnimatedScope.current,
                            ) {
                                ProfileTabPane(
                                    profile = profile,
                                    uiState = uiState,
                                    isOwnProfile = isOwnProfile,
                                    sharedTransitionScope = listSharedScope,
                                    animatedVisibilityScope = listAnimatedScope,
                                    onAction = onAction,
                                    onMediaClick = onMediaClick,
                                    onCharacterClick = onCharacterClick,
                                    onStaffClick = onStaffClick,
                                    onVoiceActorClick = onVoiceActorClick,
                                    onStudioClick = onStudioClick,
                                    onUserClick = onUserClick,
                                    onThreadClick = onThreadClick,
                                    onCommentClick = onCommentClick,
                                    onActivityClick = onActivityClick,
                                    onLastReplyClick = onLastReplyClick,
                                    onReviewClick = onReviewClick,
                                    accounts = accounts,
                                    onShareStats = onShareStats,
                                    onShareFavourites = onShareFavourites,
                                    statsColumns = statsColumns,
                                    onOpenRecap = onOpenRecap,
                                    selectedTarget = if (canOpenDetailPane) selectedTarget else null,
                                    detailPaneOpen = detailOpen,
                                )
                            }
                        }
                    }
                }
            },
            extraPane = {
                AnimatedPane(modifier = Modifier.preferredWidth(0.40f)) {
                    val activeTarget = selectedTarget ?: lastTarget
                    if (navController != null && activeTarget != null) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = TwoPaneDefaults.PaneShape,
                            color = TwoPaneDefaults.paneColor,
                        ) {
                            PaneSheetHost {
                                ContainerAdaptiveScope {
                                    PaneDetailHost(
                                        startRoute = activeTarget.toPaneRoute(),
                                        navController = navController,
                                        onClose = { closeDetail() },
                                        listIcon = Icons.Outlined.Person,
                                        listLabel = R.string.nav_profile,
                                    )
                                }
                            }
                        }
                    }
                }
            },
        )
    }
}

/** The profile's panes sit flat on the page background, the identity column and the tabs without cards around them. */
@Composable
private fun ProfileTwoPaneRow(
    leadingWeight: Float,
    modifier: Modifier = Modifier,
    handle: (@Composable () -> Unit)? = null,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        TwoPaneRow(
            leadingWeight = leadingWeight.coerceAtLeast(identityMinFraction(maxWidth)),
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
            gutterColor = MaterialTheme.colorScheme.background,
            leadingColor = MaterialTheme.colorScheme.background,
            trailingColor = MaterialTheme.colorScheme.background,
            gutterPadding = PaddingValues(start = WideGutterStart, top = 12.dp, end = 16.dp, bottom = 16.dp),
            handle = handle,
            leading = leading,
            trailing = trailing
        )
    }
}

/** On an upright tablet or a phone on its side the saved split would squeeze the identity column. */
private fun identityMinFraction(rowWidth: Dp): Float =
    (IdentityPaneMinWidth / (rowWidth - WideGutterStart - 32.dp).coerceAtLeast(1.dp))
        .coerceIn(0f, PROFILE_MAX_FRACTION)

/**
 * T1's identity column: the banner card, the avatar on its lower edge with the actions beside it,
 * then the name, the details and the whole bio. Your own profile without a banner (T3) has no
 * band, only Settings above the avatar.
 */
@Composable
private fun ProfileIdentityColumn(
    profile: UserProfile,
    uiState: ProfileUiState,
    dataAgeLabel: String?,
    isOwnProfile: Boolean,
    onAction: (ProfileAction) -> Unit,
    onNotificationsClick: () -> Unit,
    unreadNotificationCount: Int,
    accounts: ProfileAccounts?,
    onSettingsClick: () -> Unit,
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val hasBanner = profile.bannerUrl != null
    val compactHeight = LocalAdaptiveInfo.current.isCompactHeight
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val bannerHeight = wideBannerHeight(maxWidth - WideBannerInset * 2, compactHeight)
        Layout(
            contents = listOf(
                {
                    if (hasBanner) {
                        ProfileBannerSurface(
                            bannerUrl = profile.bannerUrl,
                            name = profile.name,
                            height = bannerHeight,
                            onBackClick = onBackClick,
                            shape = TwoPaneDefaults.PaneShape,
                            statusScrim = false,
                            endControl = {
                                if (isOwnProfile) {
                                    ProfileCardSettingsButton(onClick = onSettingsClick)
                                } else {
                                    ProfileMenuButton(name = profile.name, colors = bannerChromeColors())
                                }
                            },
                            modifier = Modifier.padding(horizontal = WideBannerInset)
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(WideChromeRowHeight)
                        ) {
                            if (!isOwnProfile && onBackClick != null) BackTrailButton(onClick = onBackClick)
                            Spacer(modifier = Modifier.weight(1f))
                            if (isOwnProfile) {
                                ProfileSettingsButton(onBanner = false, onClick = onSettingsClick)
                            } else {
                                ProfileMenuButton(
                                    name = profile.name,
                                    colors = bandChromeColors()
                                )
                            }
                        }
                    }
                },
                { ProfileHeaderAvatar(url = profile.avatarUrl) },
                {
                    ProfileActionButtons(
                        isOwnProfile = isOwnProfile,
                        followButton = uiState.followButton,
                        canMessage = !profile.isLocked,
                        isFollowLoading = uiState.isFollowLoading,
                        onFollowClick = { onAction(ProfileAction.ToggleFollow) },
                        onMessageClick = { onAction(ProfileAction.ShowMessageComposer) },
                        onEditProfileClick = { onAction(ProfileAction.SetEditProfileDialogVisible(true)) },
                        onNotificationsClick = onNotificationsClick,
                        unreadNotificationCount = unreadNotificationCount
                    )
                },
                {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = WideContentInset)
                            .padding(bottom = 24.dp)
                    ) {
                        ProfileIdentityInfo(
                            profile = profile,
                            isOwnProfile = isOwnProfile,
                            viewerFollows = uiState.isFollowingUser,
                            followsViewer = uiState.isFollowerOfViewer,
                            followingTotal = uiState.followingTotal,
                            followersTotal = uiState.followersTotal,
                            onAnimeClick = { onAction(ProfileAction.SelectTab(ProfileTab.ANIME)) },
                            onMangaClick = { onAction(ProfileAction.SelectTab(ProfileTab.MANGA)) },
                            onStatsClick = { onAction(ProfileAction.SelectTab(ProfileTab.STATS)) },
                            onPeopleClick = { socialTab ->
                                if (socialTab != null) onAction(ProfileAction.SelectSocialTab(socialTab))
                                onAction(ProfileAction.SelectTab(ProfileTab.SOCIAL))
                            },
                            accounts = accounts,
                            modifier = Modifier.fillMaxWidth()
                        )
                        // Level with the name, between the details and the bio.
                        DataAgeRow(label = dataAgeLabel, contentPadding = PaddingValues(top = 12.dp))
                        val about = profile.about
                        if (!about.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            AsyncRichTextRenderer(html = about, modifier = Modifier.fillMaxWidth())
                        }
                        if (!profile.isLocked) ProfileAboutExtras(profile = profile, horizontalPadding = 0.dp)
                    }
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = TabsTopInset)
        ) { (top, avatar, actions, body), constraints ->
            val width = constraints.maxWidth
            val loose = Constraints(maxWidth = width)
            val topPlaceable = top.first().measure(Constraints.fixedWidth(width))
            val avatarPlaceable = avatar.first().measure(loose)
            val actionsPlaceable = actions.first().measure(loose)
            val bodyPlaceable = body.first().measure(Constraints.fixedWidth(width))

            val header = topPlaceable.height
            val avatarStart = (WideBannerInset + 16.dp).roundToPx()
            val actionsEnd = WideContentInset.roundToPx()
            val avatarTop = if (hasBanner) header - ProfileAvatarHalfSize.roundToPx() else header + 8.dp.roundToPx()
            val avatarBottom = avatarTop + avatarPlaceable.height
            val beside = avatarStart + avatarPlaceable.width + WideActionsGap.roundToPx() + actionsPlaceable.width + actionsEnd <= width
            val actionsTop = when {
                !beside -> avatarBottom + 12.dp.roundToPx()
                hasBanner -> header + 8.dp.roundToPx()
                else -> avatarTop + 56.dp.roundToPx()
            }
            val identityTop = when {
                !beside -> actionsTop + actionsPlaceable.height + 12.dp.roundToPx()
                hasBanner -> actionsTop + 52.dp.roundToPx()
                else -> avatarBottom + 10.dp.roundToPx()
            }
            layout(width, identityTop + bodyPlaceable.height) {
                topPlaceable.place(0, 0)
                bodyPlaceable.place(0, identityTop)
                avatarPlaceable.place(avatarStart, avatarTop)
                actionsPlaceable.place(width - actionsEnd - actionsPlaceable.width, actionsTop)
            }
        }
    }
}

/**
 * T2: Lists on a wide pane. The tabs span the pane, and under them the rows keep the search and the
 * status chips while the filters sit in a panel beside them. The search bar's filter button folds
 * the panel away and back.
 */
@Composable
private fun ProfileListsWithPanel(
    uiState: ProfileUiState,
    isOwnProfile: Boolean,
    listState: LazyListState,
    bottomPadding: Dp,
    onAction: (ProfileAction) -> Unit,
    rowsContent: LazyListScope.(gridColumns: Int) -> Unit
) {
    var panelShown by rememberSaveable { mutableStateOf(true) }
    val rails = remember { ProfileRails() }
    val onTabSelected: (ProfileTab) -> Unit = { onAction(ProfileAction.SelectTab(it)) }
    Column(modifier = Modifier.fillMaxSize()) {
        ProfileTabStrip(
            uiState = uiState,
            onTabSelected = onTabSelected,
            onStatsTypeSelected = { onAction(ProfileAction.SelectStatsType(it)) },
            onStatsViewSelected = { onAction(ProfileAction.SelectStatsView(it)) },
            onFilterAction = onAction,
            showListSearch = false,
            showListRail = false,
            rails = rails,
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val gridColumns = profileGridColumns(baseMinSize = 240.dp, compactColumns = 2, availableWidth = maxWidth)
                Column(modifier = Modifier.fillMaxSize()) {
                    ProfileListSearchBar(
                        uiState = uiState,
                        onQueryChange = { onAction(ProfileAction.SetListQuery(it)) },
                        onFilterAction = { action ->
                            val opensFilters = action is ProfileAction.OpenListSheet && action.sheet == ProfileListSheet.FILTERS
                            if (opensFilters) panelShown = !panelShown else onAction(action)
                        },
                        onBack = null
                    )
                    ProfileListRail(uiState = uiState, onFilterAction = onAction, onTabSelected = onTabSelected, rails = rails)
                    ProfileRefreshList(uiState, listState, bottomPadding, onAction) { rowsContent(gridColumns) }
                }
            }
            if (panelShown) {
                ProfileListFilterPanel(
                    entries = uiState.selectedListEntries,
                    tools = uiState.listTools,
                    results = uiState.listResults,
                    isOwnProfile = isOwnProfile,
                    onFiltersChange = { onAction(ProfileAction.SetListFilters(it)) },
                    modifier = Modifier
                        .width(ListFilterPanelWidth)
                        .fillMaxHeight()
                        .padding(end = 16.dp, top = 4.dp, bottom = 16.dp)
                )
            }
        }
    }
}

/** The first load on a wide window, in the same places as the identity column and the tab pane. */
@Composable
internal fun ProfileWideLoadingSkeleton(name: String?, onBackClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHigh
    val quiet = MaterialTheme.colorScheme.surfaceContainerLow
    val leadingFraction by LocalAppSettings.current.paneProfileFraction.collectAsStateWithLifecycle()
    ProfileTwoPaneRow(
        leadingWeight = leadingFraction,
        modifier = modifier,
        leading = {
            Box(modifier = Modifier.fillMaxSize().padding(top = TabsTopInset)) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = WideBannerInset)
                        .fillMaxWidth()
                        .height(WideBannerHeight)
                        .clip(TwoPaneDefaults.PaneShape)
                        .background(block)
                )
                IdentityPlaceholder(
                    name = name,
                    lineFractions = listOf(0.6f, 0.85f, 0.7f),
                    modifier = Modifier
                        .padding(top = WideBannerHeight + 60.dp)
                        .padding(horizontal = WideContentInset)
                )
                AvatarPlaceholder(
                    name = name,
                    modifier = Modifier
                        .padding(start = WideBannerInset + 16.dp)
                        .offset(y = WideBannerHeight - ProfileAvatarHalfSize)
                )
                if (onBackClick != null) {
                    BackTrailButton(
                        onClick = onBackClick,
                        modifier = Modifier.padding(start = WideBannerInset + 12.dp, top = 12.dp)
                    )
                }
            }
        },
        trailing = {
            Column(modifier = Modifier.fillMaxSize()) {
                ProfileTabsButtonGroup(selectedTab = ProfileTab.OVERVIEW, lastListTab = ProfileTab.ANIME, onTabSelected = {})
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(240.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(quiet)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(320.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(quiet)
                    )
                }
                Box(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
                    AppCircularProgressIndicator()
                }
            }
        }
    )
}

/**
 * Primary tab pane: profile tabs on top with pull-to-refresh content reusing
 * [profileSelectedTabContent]. Automatically adapts columns and folds away the filter panel when
 * a detail pane is open alongside it.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ProfileTabPane(
    profile: UserProfile,
    uiState: ProfileUiState,
    isOwnProfile: Boolean,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    onAction: (ProfileAction) -> Unit,
    onMediaClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onStaffClick: (Int) -> Unit,
    onVoiceActorClick: (Int) -> Unit,
    onStudioClick: (Int) -> Unit,
    onUserClick: (String) -> Unit,
    onThreadClick: (threadId: Int, threadTitle: String) -> Unit,
    onCommentClick: (threadId: Int, commentId: Int, threadTitle: String) -> Unit,
    onActivityClick: (Int) -> Unit,
    onLastReplyClick: (activityId: Int, replyId: Int) -> Unit,
    onReviewClick: (MediaReview) -> Unit,
    accounts: ProfileAccounts?,
    onShareStats: () -> Unit,
    onShareFavourites: () -> Unit,
    statsColumns: Int,
    onOpenRecap: (String) -> Unit,
    selectedTarget: ProfileTarget? = null,
    detailPaneOpen: Boolean = false,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val listStates = rememberProfileListStates()
        val listState = listStates.of(uiState.contentKey)
        ProfileListPlacement(uiState, listState, keepsPlace = { true })
        val portraitColumns = profileGridColumns(baseMinSize = 150.dp, availableWidth = maxWidth)
        val studioColumns = profileGridColumns(
            baseMinSize = 240.dp,
            compactColumns = 2,
            availableWidth = maxWidth
        )
        val listRowColumns = if (detailPaneOpen || maxWidth < 680.dp) 1 else statsColumns.coerceAtMost(2)

        val showShareFab = uiState.showsShareFab(profile)
        val overviewColumns = !detailPaneOpen && maxWidth >= OverviewColumnsMinWidth
        val bottomPadding = profileBottomPadding(showShareFab)
        val overviewBlocks = rememberOverviewBlocks(
            profile = profile,
            uiState = uiState,
            onAction = onAction,
            onMediaClick = onMediaClick,
            onCharacterClick = onCharacterClick,
            onStaffClick = onStaffClick,
            onUserClick = onUserClick,
            onActivityClick = onActivityClick,
            onLastReplyClick = onLastReplyClick,
            onReviewClick = onReviewClick,
        )
        fun LazyListScope.tabContent(
            gridColumns: Int = studioColumns,
            rowColumns: Int = listRowColumns,
            twoColumnOverview: Boolean = overviewColumns
        ) = profileSelectedTabContent(
            profile = profile,
            uiState = uiState,
            isOwnProfile = isOwnProfile,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            onAction = onAction,
            onMediaClick = onMediaClick,
            onCharacterClick = onCharacterClick,
            onStaffClick = onStaffClick,
            onVoiceActorClick = onVoiceActorClick,
            onStudioClick = onStudioClick,
            onUserClick = onUserClick,
            onThreadClick = onThreadClick,
            onCommentClick = onCommentClick,
            onActivityClick = onActivityClick,
            onLastReplyClick = onLastReplyClick,
            onReviewClick = onReviewClick,
            portraitColumns = portraitColumns,
            studioColumns = gridColumns,
            statsColumns = rowColumns,
            onOpenRecap = onOpenRecap,
            overviewBlocks = overviewBlocks,
            overviewColumns = twoColumnOverview,
            selectedTarget = selectedTarget,
        )
        val content: LazyListScope.() -> Unit = { tabContent() }
        if (uiState.selectedTab.isPage) {
            ProfilePage(
                uiState = uiState,
                listState = listState,
                bottomPadding = bottomPadding,
                onAction = onAction,
                topInset = 0.dp,
                content = content
            )
        } else if (uiState.selectedTab.isList && !detailPaneOpen && maxWidth >= ListFilterPanelMinWidth) {
            ProfileListsWithPanel(
                uiState = uiState,
                isOwnProfile = isOwnProfile,
                listState = listState,
                bottomPadding = bottomPadding,
                onAction = onAction,
                rowsContent = { gridColumns -> tabContent(gridColumns, rowColumns = 1, twoColumnOverview = false) }
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                ProfileTabStrip(
                    uiState = uiState,
                    onTabSelected = { onAction(ProfileAction.SelectTab(it)) },
                    onStatsTypeSelected = { onAction(ProfileAction.SelectStatsType(it)) },
                    onStatsViewSelected = { onAction(ProfileAction.SelectStatsView(it)) },
                    onFilterAction = onAction,
                    modifier = Modifier.fillMaxWidth()
                )
                ProfileRefreshList(uiState, listState, bottomPadding, onAction, content = content)
            }
        }
        if (showShareFab) ProfileShareFab(uiState, onShareStats = onShareStats, onShareFavourites = onShareFavourites)
    }
}
