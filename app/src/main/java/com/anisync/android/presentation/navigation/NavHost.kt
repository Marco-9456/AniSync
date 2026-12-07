package com.anisync.android.presentation.navigation

import androidx.activity.BackEventCompat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.anisync.android.presentation.library.components.EditLibraryEntrySheet
import com.anisync.android.presentation.library.LibraryViewModel
import com.anisync.android.presentation.library.LibraryAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import com.anisync.android.presentation.share.studio.ShareStudioScreen
import com.anisync.android.presentation.recap.RecapStoryScreen
import com.anisync.android.presentation.share.studio.ShareStudioSubject
import com.anisync.android.presentation.activity.ActivityDetailScreen
import com.anisync.android.presentation.activity.EditActivityScreen
import com.anisync.android.presentation.calendar.CalendarScreen
import com.anisync.android.presentation.components.MediaArtworkThemeOverride
import com.anisync.android.presentation.components.ProfileColorThemeOverride
import com.anisync.android.presentation.notes.NotesJournalScreen
import com.anisync.android.presentation.notes.LocalNotesScreen
import com.anisync.android.presentation.notes.LocalNoteDetailScreenRoute
import com.anisync.android.presentation.details.CharacterDetailsScreen
import com.anisync.android.presentation.details.CharacterMediaGridScreen
import com.anisync.android.presentation.details.MediaDetailsScreen
import com.anisync.android.presentation.details.MediaRecommendationsGridScreen
import com.anisync.android.presentation.details.MediaRelationsGridScreen
import com.anisync.android.presentation.details.MediaThemesScreen
import com.anisync.android.presentation.details.StaffDetailsScreen
import com.anisync.android.presentation.details.StaffMediaGridScreen
import com.anisync.android.presentation.details.StaffProductionMediaGridScreen
import com.anisync.android.presentation.details.StudioDetailsScreen
import com.anisync.android.presentation.details.StudioMediaGridScreen
import com.anisync.android.presentation.discover.DiscoverListDetail
import com.anisync.android.presentation.discover.DiscoverScreen
import com.anisync.android.presentation.discover.FavoritesGridScreen
import com.anisync.android.presentation.discover.SectionGridScreen
import com.anisync.android.presentation.feed.CreateStatusScreen
import com.anisync.android.presentation.feed.FeedListDetail
import com.anisync.android.presentation.feed.FeedScreen
import com.anisync.android.presentation.forum.ForumCategoryScreen
import com.anisync.android.presentation.forum.ForumMediaThreadsScreen
import com.anisync.android.presentation.forum.ForumListDetail
import com.anisync.android.presentation.forum.ForumScreen
import com.anisync.android.domain.ForumCategory
import com.anisync.android.domain.ForumMediaCategory
import com.anisync.android.presentation.forum.ForumThreadInputScreen
import com.anisync.android.presentation.forum.EditThreadBodyScreen
import com.anisync.android.presentation.forum.ThreadDetailScreen
import com.anisync.android.presentation.library.LibraryListDetail
import com.anisync.android.presentation.library.LibraryScreen
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.presentation.util.LocalLibraryEntryEditor
import com.anisync.android.presentation.login.LoginScreen
import com.anisync.android.presentation.notifications.NotificationsListDetail
import com.anisync.android.presentation.profile.ProfileScreen
import com.anisync.android.presentation.review.RecentReviewsScreen
import com.anisync.android.presentation.review.ReviewDetailScreen
import com.anisync.android.presentation.review.WriteReviewScreen
import com.anisync.android.presentation.settings.AboutScreen
import com.anisync.android.presentation.settings.AcknowledgmentsScreen
import com.anisync.android.presentation.settings.AniListSettingsScreen
import com.anisync.android.presentation.settings.CloudStreamSettingsScreen
import com.anisync.android.presentation.settings.DeveloperToolsScreen
import com.anisync.android.presentation.settings.RecapBuilderScreen
import com.anisync.android.presentation.settings.FontSettingsScreen
import com.anisync.android.presentation.settings.GeneralScreen
import com.anisync.android.presentation.settings.LanguageScreen
import com.anisync.android.presentation.settings.LinksScreen
import com.anisync.android.presentation.settings.LookAndFeelScreen
import com.anisync.android.presentation.settings.MediaUploadSettingsScreen
import com.anisync.android.presentation.settings.NotificationsScreen
import com.anisync.android.presentation.settings.RecapsScreen
import com.anisync.android.presentation.settings.OpenSourceLicensesScreen
import com.anisync.android.presentation.settings.SettingsListDetail
import com.anisync.android.presentation.settings.SupportScreen
import com.anisync.android.presentation.settings.StorageScreen
import com.anisync.android.presentation.settings.UpdatesScreen
import com.anisync.android.presentation.util.AniLinkCallbacks
import com.anisync.android.presentation.util.LocalAniLinkCallbacks
import com.anisync.android.presentation.util.LocalMainNavBarInset

// =============================================================================
// TAB ORDER HELPER
// =============================================================================
// Defines the order of tabs for determining slide direction during navigation.
// Lower order = further left in the navigation hierarchy.

private val tabOrder = mapOf(
    Library::class.qualifiedName to 0,
    Discover::class.qualifiedName to 1,
    Feed::class.qualifiedName to 2,
    Forum::class.qualifiedName to 3,
    Profile::class.qualifiedName to 4
)

/** Destinations whose pops use the tab X-axis motion rather than a detail pop. */
private fun NavDestination.popsLikeTab(): Boolean =
    hasRoute<Login>() || hasRoute<Library>() || hasRoute<Discover>() || hasRoute<Feed>() ||
        hasRoute<Forum>() || hasRoute<Profile>()

/** Details that pop with a fade so the shared cover morph carries the motion. */
private fun NavDestination.popsWithMorph(): Boolean =
    hasRoute<MediaDetails>() || hasRoute<ReviewDetail>() || hasRoute<CharacterDetails>() ||
        hasRoute<StaffDetails>()

/**
 * Determines slide direction for tab transitions based on relative position.
 * @return true if navigating forward (left to right), false if backward (right to left)
 */
private fun isForwardNavigation(fromRoute: String?, toRoute: String?): Boolean {
    val fromOrder = tabOrder[fromRoute] ?: 0
    val toOrder = tabOrder[toRoute] ?: 0
    return toOrder > fromOrder
}

// =============================================================================
// MAIN NAVIGATION HOST
// =============================================================================

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AniSyncNavHost(
    navController: NavHostController,
    onMediaClick: (mediaId: Int, sourceScreen: String) -> Unit,
    modifier: Modifier = Modifier,
    startDestination: Any = Library
) {
    val navigateToUserProfile: (String) -> Unit = { username ->
        username.trim().takeIf { it.isNotEmpty() }?.let { nonEmptyUsername ->
            navController.navigate(UserProfile(nonEmptyUsername))
        }
    }

    val navigateToActivity: (Int) -> Unit = { activityId ->
        navController.navigate(ActivityDetail(activityId))
    }

    val navigateToProfileActivity: (Int, String?) -> Unit = { activityId, profileColor ->
        navController.navigate(ActivityDetail(activityId, profileColor = profileColor))
    }

    val navigateToProfileActivityReply: (Int, Int, String?) -> Unit = { activityId, replyId, profileColor ->
        navController.navigate(
            ActivityDetail(activityId = activityId, targetReplyId = replyId, profileColor = profileColor)
        )
    }

    // =============================================================================
    // MATERIAL 3 MOTION SPECS (Memoized)
    // =============================================================================
    val motionScheme = MaterialTheme.motionScheme

    // Default specs — used for the deliberate detail push/pop motion.
    val spatialSpec = remember(motionScheme) { motionScheme.defaultSpatialSpec<IntOffset>() }
    val scaleSpec = remember(motionScheme) { motionScheme.defaultSpatialSpec<Float>() }
    val effectsSpec = remember(motionScheme) { motionScheme.defaultEffectsSpec<Float>() }

    // Fast specs — used for tab-to-tab switching to keep the bottom bar feeling snappy.
    val fastSpatialSpec = remember(motionScheme) { motionScheme.fastSpatialSpec<IntOffset>() }
    val fastEffectsSpec = remember(motionScheme) { motionScheme.fastEffectsSpec<Float>() }

    // Tab slide offset (small, since the X-axis is for sibling tabs not full pushes).
    val sharedAxisOffsetFraction = 0.20f

    // =============================================================================
    // TRANSITION HELPERS
    // =============================================================================

    // ---- Tab transitions (X-axis, fast) -------------------------------------
    fun sharedAxisXEnter(forward: Boolean): EnterTransition {
        val offsetMultiplier = if (forward) 1 else -1
        return slideInHorizontally(
            animationSpec = fastSpatialSpec,
            initialOffsetX = { (it * sharedAxisOffsetFraction * offsetMultiplier).toInt() }
        ) + fadeIn(animationSpec = fastEffectsSpec)
    }

    fun sharedAxisXExit(forward: Boolean): ExitTransition {
        val offsetMultiplier = if (forward) -1 else 1
        return slideOutHorizontally(
            animationSpec = fastSpatialSpec,
            targetOffsetX = { (it * sharedAxisOffsetFraction * offsetMultiplier).toInt() }
        ) + fadeOut(animationSpec = fastEffectsSpec)
    }

    // ---- Detail push/pop (parallax + scale) ---------------------------------
    // PixelPlayer-inspired motion. Names preserved (`sharedAxisZ*`) so existing
    // callsites stay; the bodies now produce parallax-slide + scale rather than
    // the prior pure Z-axis (scale-only) transition.

    fun sharedAxisZEnter(): EnterTransition {
        // Push: incoming screen slides in from the right edge.
        return slideInHorizontally(
            animationSpec = spatialSpec,
            initialOffsetX = { it }
        ) + fadeIn(animationSpec = effectsSpec)
    }

    fun sharedAxisZExit(): ExitTransition {
        // Push: outgoing screen drifts left a third of its width (parallax) and fades.
        return slideOutHorizontally(
            animationSpec = spatialSpec,
            targetOffsetX = { -it / 3 }
        ) + fadeOut(animationSpec = effectsSpec)
    }

    fun sharedAxisZPopEnter(): EnterTransition {
        // Pop: re-entering screen slides from the parallax position back to its
        // place, with a slight zoom-in for depth.
        return slideInHorizontally(
            animationSpec = spatialSpec,
            initialOffsetX = { -it / 3 }
        ) + scaleIn(
            animationSpec = scaleSpec,
            initialScale = 0.9f
        )
    }

    fun sharedAxisZPopExit(): ExitTransition {
        // Pop: outgoing detail slides off to the right and scales down for depth.
        return slideOutHorizontally(
            animationSpec = spatialSpec,
            targetOffsetX = { it }
        ) + scaleOut(
            animationSpec = scaleSpec,
            targetScale = 0.75f
        )
    }

    // ---- Predictive back on a detail -----------------------------------------
    // The gesture scrubs this transition, so the page shrinks and drifts away from the edge the
    // swipe started on. It stays opaque for most of the drag and only fades once the pop commits.

    fun predictivePopExit(swipeEdge: Int): ExitTransition {
        val direction = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1 else 1
        return scaleOut(
            animationSpec = scaleSpec,
            targetScale = 0.9f
        ) + slideOutHorizontally(
            animationSpec = spatialSpec,
            targetOffsetX = { it * direction / 8 }
        ) + fadeOut(
            animationSpec = keyframes {
                durationMillis = 350
                1f at 250
            }
        )
    }

    SharedTransitionLayout(modifier = modifier) {
        // Provide centralized link routing callbacks so any screen can navigate
        // in-app when a recognizable AniList URL is clicked (forum posts, etc.)
        val aniLinkCallbacks = remember(navController) {
            AniLinkCallbacks(
                onMediaClick = { mediaId ->
                    navController.navigateSafely(MediaDetails(mediaId, "link"))
                },
                onThreadClick = { threadId, commentId ->
                    navController.navigateSafely(
                        ForumThreadDetail(
                            threadId = threadId,
                            threadTitle = "",
                            commentId = commentId ?: 0
                        )
                    )
                },
                onCharacterClick = { characterId ->
                    navController.navigateSafely(CharacterDetails(characterId))
                },
                onStaffClick = { staffId ->
                    navController.navigateSafely(StaffDetails(staffId))
                },
                onUserClick = { username ->
                    navController.navigateSafely(UserProfile(username))
                },
                onReviewClick = { reviewId ->
                    navController.navigateSafely(ReviewDetail(reviewId))
                },
                onActivityClick = { activityId ->
                    navController.navigateSafely(ActivityDetail(activityId))
                }
            )
        }

        val backTrailHost = rememberBackTrailHost(navController)
        // Keep the shared entry editor at the navigation-host level so long-pressing a result
        // opens the sheet over the current screen instead of switching to the Library tab.
        val entryEditorViewModel: LibraryViewModel = hiltViewModel()
        val entryEditorState by entryEditorViewModel.uiState.collectAsStateWithLifecycle()
        val currentViewConfiguration = LocalViewConfiguration.current
        val cardViewConfiguration = remember(currentViewConfiguration) {
            object : ViewConfiguration by currentViewConfiguration {
                override val longPressTimeoutMillis: Long = 380L
            }
        }

        CompositionLocalProvider(
            LocalViewConfiguration provides cardViewConfiguration,
            LocalLibraryEntryEditor provides { entry ->
                entryEditorViewModel.onAction(LibraryAction.EditEntry(entry))
            },
            LocalAniLinkCallbacks provides aniLinkCallbacks,
            LocalBackTrailHost provides backTrailHost,
        ) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier,
            // A back gesture never reads a destination's own pop transitions, only these. Each
            // mirrors what that destination does on a plain pop, except that a detail follows the
            // edge the swipe started from.
            predictivePopEnterTransition = {
                val target = targetState.destination
                when {
                    target.popsLikeTab() -> sharedAxisXEnter(forward = false)
                    target.popsWithMorph() -> fadeIn(animationSpec = effectsSpec)
                    else -> sharedAxisZPopEnter()
                }
            },
            predictivePopExitTransition = { swipeEdge ->
                val initial = initialState.destination
                when {
                    initial.popsLikeTab() -> sharedAxisXExit(forward = false)
                    initial.popsWithMorph() -> fadeOut(animationSpec = effectsSpec)
                    else -> predictivePopExit(swipeEdge)
                }
            }
        ) {
            // =================================================================
            // LOGIN SCREEN
            // =================================================================
            // Full slide transitions for authentication flow
            composable<Login>(
                enterTransition = { sharedAxisXEnter(forward = true) },
                exitTransition = { sharedAxisXExit(forward = true) },
                popEnterTransition = { sharedAxisXEnter(forward = false) },
                popExitTransition = { sharedAxisXExit(forward = false) }
            ) {
                LoginScreen()
            }

            // =================================================================
            // MAIN TABS - Shared Axis X (Horizontal)
            // =================================================================
            // Tab navigation uses directional awareness for natural feel

            composable<Library>(
                enterTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = initialState.destination.route,
                        toRoute = Library::class.qualifiedName
                    )
                    sharedAxisXEnter(forward = !forward)
                },
                exitTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = Library::class.qualifiedName,
                        toRoute = targetState.destination.route
                    )
                    sharedAxisXExit(forward = forward)
                },
                popEnterTransition = { sharedAxisXEnter(forward = false) },
                popExitTransition = { sharedAxisXExit(forward = false) }
            ) {
                // Optimization: Memoize the callback to prevent unnecessary recompositions of LibraryScreen
                val onLibraryMediaClick = remember(onMediaClick) { 
                    { mediaId: Int -> onMediaClick(mediaId, "library") } 
                }
                
                LibraryListDetail(
                    navController = navController,
                    onMediaClickFullScreen = onLibraryMediaClick,
                    onNavigateToCalendar = { navController.navigate(Calendar) },
                    onNavigateToNotes = { navController.navigate(Notes) },
                    onNavigateToLocalNotes = { navController.navigate(LocalNotes) },
                    // An empty list is a dead end without this: same options the bottom bar uses,
                    // so the tab switch saves and restores state rather than stacking a screen.
                    onBrowseDiscover = {
                        navController.navigate(Discover) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenRecap = { navController.navigate(RecapStory(it)) },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            composable<Discover>(
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://discover" }
                ),
                enterTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = initialState.destination.route,
                        toRoute = Discover::class.qualifiedName
                    )
                    sharedAxisXEnter(forward = forward)
                },
                exitTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = Discover::class.qualifiedName,
                        toRoute = targetState.destination.route
                    )
                    sharedAxisXExit(forward = forward)
                },
                popEnterTransition = { sharedAxisXEnter(forward = false) },
                popExitTransition = { sharedAxisXExit(forward = false) }
            ) {
                DiscoverListDetail(
                    navController = navController,
                    // The section prefix rides through as MediaDetails.sourceScreen so the
                    // return morph targets the exact card tapped (per-section shared keys).
                    onMediaClickFullScreen = onMediaClick,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // FEED TAB - Shared Axis X (Horizontal)
            // =================================================================

            composable<Feed>(
                enterTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = initialState.destination.route,
                        toRoute = Feed::class.qualifiedName
                    )
                    sharedAxisXEnter(forward = forward)
                },
                exitTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = Feed::class.qualifiedName,
                        toRoute = targetState.destination.route
                    )
                    sharedAxisXExit(forward = forward)
                },
                popEnterTransition = { sharedAxisXEnter(forward = false) },
                popExitTransition = { sharedAxisXExit(forward = false) }
            ) {
                FeedListDetail(
                    navController = navController,
                    onActivityClickFullScreen = navigateToActivity,
                )
            }

            composable<Profile>(
                enterTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = initialState.destination.route,
                        toRoute = Profile::class.qualifiedName
                    )
                    sharedAxisXEnter(forward = forward)
                },
                exitTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = Profile::class.qualifiedName,
                        toRoute = targetState.destination.route
                    )
                    sharedAxisXExit(forward = forward)
                },
                popEnterTransition = { sharedAxisXEnter(forward = false) },
                popExitTransition = { sharedAxisXExit(forward = false) }
            ) {
                // Optimization: Memoize callbacks
                val onProfileMediaClick = remember(onMediaClick) { 
                    { mediaId: Int -> onMediaClick(mediaId, "profile") } 
                }
                val onLogout = remember(navController) {
                    {
                        navController.navigate(Login) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
                val onStatistics = remember(navController) {
                    { userId: Int -> navController.navigate(Statistics(userId)) }
                }
                val onNavigateToSettings = remember(navController) {
                    { navController.navigate(Settings) }
                }
                val onNavigateToNotifications = remember(navController) {
                    { navController.navigate(Notifications) }
                }

                ProfileScreen(
                    onMediaClick = onProfileMediaClick,
                    onCharacterClick = { characterId ->
                        navController.navigate(CharacterDetails(characterId))
                    },
                    onStaffClick = { staffId ->
                        navController.navigate(StaffDetails(staffId))
                    },
                    onVoiceActorClick = { staffId ->
                        navController.navigate(StaffDetails(staffId))
                    },
                    onStudioClick = { studioId ->
                        navController.navigate(StudioDetails(studioId))
                    },
                    onUserClick = navigateToUserProfile,
                    onThreadClick = { threadId, threadTitle, profileColor ->
                        navController.navigate(
                            ForumThreadDetail(threadId, threadTitle, profileColor = profileColor)
                        )
                    },
                    onCommentClick = { threadId, commentId, threadTitle, profileColor ->
                        navController.navigate(
                            ForumThreadDetail(threadId, threadTitle, commentId, profileColor = profileColor, commentDetailMode = true)
                        )
                    },
                    onActivityClick = navigateToProfileActivity,
                    onLastReplyClick = navigateToProfileActivityReply,
                    onLogoutClick = onLogout,
                    onNavigateToSettings = onNavigateToSettings,
                    onManageAccounts = { navController.navigate(SettingsAniList) },
                    onNavigateToNotifications = onNavigateToNotifications,
                    onShareCard = { navController.navigate(it) },
                    onOpenRecap = { navController.navigate(RecapStory(it)) },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            composable<UserProfile>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() },
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://user/{username}" },
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}" },
                    // The segment after the name picks the tab, so a shared list link opens that list
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}/{tab}" },
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}/{tab}/{section}" },
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}/{tab}/{section}/.*" },
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}/.*" }
                )
            ) {
                val onProfileMediaClick = remember(onMediaClick) { 
                    { mediaId: Int -> onMediaClick(mediaId, "user_profile") } 
                }
                
                // Someone else's profile hides the main bar, so nothing on it has a bar to clear.
                CompositionLocalProvider(LocalMainNavBarInset provides 0.dp) {
                    ProfileScreen(
                        onMediaClick = onProfileMediaClick,
                        onCharacterClick = { characterId ->
                            navController.navigate(CharacterDetails(characterId))
                        },
                        onStaffClick = { staffId ->
                            navController.navigate(StaffDetails(staffId))
                        },
                        onVoiceActorClick = { staffId ->
                            navController.navigate(StaffDetails(staffId))
                        },
                        onStudioClick = { studioId ->
                            navController.navigate(StudioDetails(studioId))
                        },
                        onUserClick = navigateToUserProfile,
                        onThreadClick = { threadId, threadTitle, profileColor ->
                            navController.navigate(
                                ForumThreadDetail(threadId, threadTitle, profileColor = profileColor)
                            )
                        },
                        onCommentClick = { threadId, commentId, threadTitle, profileColor ->
                            navController.navigate(
                                ForumThreadDetail(threadId, threadTitle, commentId, profileColor = profileColor, commentDetailMode = true)
                            )
                        },
                        onActivityClick = navigateToProfileActivity,
                        onLastReplyClick = navigateToProfileActivityReply,
                        onLogoutClick = { }, // Not used for other users
                        onNavigateToSettings = { }, // Not used for other users
                        isOwnProfile = false,
                        onBackClick = { navController.popBackStack() },
                        onShareCard = { navController.navigate(it) },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
            }

            // =================================================================
            // FORUM TAB - Shared Axis X (Horizontal)
            // =================================================================

            composable<Forum>(
                enterTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = initialState.destination.route,
                        toRoute = Forum::class.qualifiedName
                    )
                    sharedAxisXEnter(forward = forward)
                },
                exitTransition = {
                    val forward = isForwardNavigation(
                        fromRoute = Forum::class.qualifiedName,
                        toRoute = targetState.destination.route
                    )
                    sharedAxisXExit(forward = forward)
                },
                popEnterTransition = { sharedAxisXEnter(forward = false) },
                popExitTransition = { sharedAxisXExit(forward = false) }
            ) {
                val onThreadClick = remember(navController) {
                    { threadId: Int, threadTitle: String ->
                        navController.navigate(ForumThreadDetail(threadId, threadTitle))
                    }
                }
                ForumListDetail(
                    navController = navController,
                    onThreadClickFullScreen = onThreadClick,
                    onNavigateToSettings = { navController.navigate(Settings) },
                )
            }

            // =================================================================
            // DETAILS SCREEN - Shared Axis Z (Depth)
            // =================================================================
            // Navigating to detail view uses scale+fade for depth perception
            // =================================================================
            // MEDIA DETAILS SCREEN - Shared Axis Z (Depth)
            // =================================================================
            // Navigating to detail view uses scale+fade for depth perception
            composable<MediaDetails>(
                deepLinks = listOf(
                    // Custom app scheme (for widgets, internal links)
                    navDeepLink<MediaDetails>(basePath = "anisync://details"),
                    // AniList anime URLs (e.g., https://anilist.co/anime/16498)
                    navDeepLink { uriPattern = "https://anilist.co/anime/{mediaId}" },
                    // AniList anime URLs with a slug or a deeper tab (e.g., https://anilist.co/anime/16498/attack-on-titan/characters)
                    navDeepLink { uriPattern = "https://anilist.co/anime/{mediaId}/.*" },
                    // AniList manga URLs (e.g., https://anilist.co/manga/30002)
                    navDeepLink { uriPattern = "https://anilist.co/manga/{mediaId}" },
                    // AniList manga URLs with a slug or a deeper tab (e.g., https://anilist.co/manga/30002/berserk/stats)
                    navDeepLink { uriPattern = "https://anilist.co/manga/{mediaId}/.*" }
                ),
                // Fade only: the shared cover/title/container morph (card → page) carries the
                // spatial motion. A horizontal slide here competed with that morph — the page
                // arrived while the cover was still flying. Let the shared bounds own the movement.
                enterTransition = { fadeIn(animationSpec = effectsSpec) },
                exitTransition = { fadeOut(animationSpec = effectsSpec) },
                popEnterTransition = { fadeIn(animationSpec = effectsSpec) },
                popExitTransition = { fadeOut(animationSpec = effectsSpec) }
            ) { backStackEntry ->
                val details: MediaDetails = backStackEntry.toRoute()

                MediaDetailsScreen(
                    mediaId = details.mediaId,
                    sourceScreen = details.sourceScreen,
                    onBackClick = { navController.popBackStack() },
                    onRelationClick = { relationMediaId ->
                        navController.navigate(MediaDetails(relationMediaId, "media_details"))
                    },
                    onCharacterClick = { characterId ->
                        navController.navigate(CharacterDetails(characterId))
                    },
                    onStaffClick = { staffId ->
                        navController.navigate(StaffDetails(staffId))
                    },
                    onStudioClick = { studioId ->
                        navController.navigate(StudioDetails(studioId))
                    },
                    onRelatedSeeAllClick = { mediaId, mediaTitle, coverColor ->
                        navController.navigate(MediaRelationsGrid(mediaId, mediaTitle, coverColor))
                    },
                    onRecommendationsSeeAllClick = { mediaId, mediaTitle, coverColor ->
                        navController.navigate(MediaRecommendationsGrid(mediaId, mediaTitle, coverColor))
                    },
                    onThemesSeeAllClick = { mediaId, mediaTitle, totalEpisodes, coverUrl, coverColor ->
                        navController.navigate(
                            MediaThemes(mediaId, mediaTitle, totalEpisodes, coverUrl, coverColor)
                        )
                    },
                    onWriteReviewClick = { mediaId, mediaTitle, coverColor ->
                        navController.navigate(WriteReview(mediaId, mediaTitle, coverColor))
                    },
                    onReviewClick = { reviewId, coverColor ->
                        navController.navigate(
                            ReviewDetail(reviewId, sourceScreen = "media_details", coverColor = coverColor)
                        )
                    },
                    onDiscussionClick = { threadId, threadTitle, coverColor ->
                        navController.navigate(
                            ForumThreadDetail(threadId, threadTitle, coverColor = coverColor)
                        )
                    },
                    onViewAllDiscussions = { mediaId, mediaTitle, coverColor ->
                        navController.navigate(ForumMediaThreads(mediaId, mediaTitle, coverColor))
                    },
                    onStartDiscussion = { mediaId, title, coverUrl, coverColor ->
                        navController.navigate(
                            CreateThread(
                                mediaId = mediaId,
                                mediaTitle = title,
                                mediaCoverUrl = coverUrl.orEmpty(),
                                coverColor = coverColor
                            )
                        )
                    },
                    onUserClick = navigateToUserProfile,
                    onShareCard = { id, coverColor ->
                        navController.navigate(ShareStudio(ShareStudioSubject.MEDIA.name, id, coverColor = coverColor))
                    },
                    onTrailLabel = backStackEntry::recordTrailLabel,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // MEDIA RECOMMENDATIONS GRID - Shared Axis Z (Depth)
            // =================================================================
            composable<MediaRecommendationsGrid>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val grid: MediaRecommendationsGrid = backStackEntry.toRoute()
                MediaArtworkThemeOverride(grid.coverColor) {
                    MediaRecommendationsGridScreen(
                        mediaId = grid.mediaId,
                        mediaTitle = grid.mediaTitle,
                        onBackClick = { navController.popBackStack() },
                        onRecommendationClick = { recId ->
                            navController.navigate(MediaDetails(recId, "recommendations_grid"))
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
            }

            // =================================================================
            // WRITE REVIEW EDITOR - Shared Axis Z (Depth)
            // =================================================================
            composable<WriteReview>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: WriteReview = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    WriteReviewScreen(
                        onBackClick = { navController.popBackStack() },
                        onReviewSaved = { navController.popBackStack() }
                    )
                }
            }

            // =================================================================
            // REVIEW DETAIL SCREEN - Fade (banner morph carries the motion)
            // =================================================================
            composable<ReviewDetail>(
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://review/{reviewId}" },
                    navDeepLink { uriPattern = "https://anilist.co/review/{reviewId}" },
                    navDeepLink { uriPattern = "https://anilist.co/review/{reviewId}/.*" }
                ),
                // Fade only: the review card's banner morphs into the detail hero banner
                // (shared bounds); a slide would double-move it, like the media cover did.
                enterTransition = { fadeIn(animationSpec = effectsSpec) },
                exitTransition = { fadeOut(animationSpec = effectsSpec) },
                popEnterTransition = { fadeIn(animationSpec = effectsSpec) },
                popExitTransition = { fadeOut(animationSpec = effectsSpec) }
            ) { backStackEntry ->
                val route: ReviewDetail = backStackEntry.toRoute()
                ReviewDetailScreen(
                    reviewId = route.reviewId,
                    sourceScreen = route.sourceScreen,
                    coverColor = route.coverColor,
                    onBackClick = { navController.popBackStack() },
                    onUserClick = navigateToUserProfile,
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "review"))
                    },
                    onShareCard = { id, coverColor ->
                        navController.navigate(ShareStudio(ShareStudioSubject.REVIEW.name, id, coverColor = coverColor))
                    },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            composable<RecapStory>(
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://recap/{periodKey}" }
                ),
                enterTransition = { fadeIn(animationSpec = effectsSpec) + scaleIn(animationSpec = scaleSpec, initialScale = 0.94f) },
                exitTransition = { fadeOut(animationSpec = effectsSpec) },
                popEnterTransition = { fadeIn(animationSpec = effectsSpec) },
                popExitTransition = { fadeOut(animationSpec = effectsSpec) + scaleOut(animationSpec = scaleSpec, targetScale = 0.94f) }
            ) {
                RecapStoryScreen(
                    onClose = { navController.popBackStack() },
                    onOpenStudio = { navController.navigate(it) },
                    onMediaClick = { mediaId -> navController.navigate(MediaDetails(mediaId, "recap")) },
                    onActivityClick = navigateToActivity,
                    onOpenStatistics = {
                        // Popped without saving, or the tab switch keeps the story and its player
                        // in the saved stack, and from the profile's shelf restores it on top again.
                        navController.popBackStack()
                        navController.navigate(Profile) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                        navController.popBackStack(route = Profile, inclusive = false)
                    }
                )
            }

            composable<ShareStudio>(
                // A recap notification's Share card opens the studio straight on its card.
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://studio/{subject}/{id}?periodKey={periodKey}" }
                ),
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: ShareStudio = backStackEntry.toRoute()
                ShareStudioScreen(
                    coverColor = route.coverColor,
                    profileColor = route.profileColor,
                    onClose = { navController.popBackStack() }
                )
            }

            // =================================================================
            // RECENT REVIEWS SCREEN - Shared Axis Z (Depth)
            // =================================================================
            composable<RecentReviews>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                RecentReviewsScreen(
                    onBackClick = { navController.popBackStack() },
                    onReviewClick = { reviewId ->
                        navController.navigate(ReviewDetail(reviewId, sourceScreen = "recent_reviews"))
                    },
                    onUserClick = navigateToUserProfile,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // CHARACTER DETAILS SCREEN - Shared Axis Z (Depth)
            // =================================================================
            composable<CharacterDetails>(
                deepLinks = listOf(
                    // AniList character URLs (e.g., https://anilist.co/character/40882)
                    navDeepLink { uriPattern = "https://anilist.co/character/{characterId}" },
                    // AniList character URLs with a slug
                    navDeepLink { uriPattern = "https://anilist.co/character/{characterId}/.*" }
                ),
                // Fade only: the character image morphs from the cast row / VA card (shared
                // bounds); a slide would double-move it, like the media cover did.
                enterTransition = { fadeIn(animationSpec = effectsSpec) },
                exitTransition = { fadeOut(animationSpec = effectsSpec) },
                popEnterTransition = { fadeIn(animationSpec = effectsSpec) },
                popExitTransition = { fadeOut(animationSpec = effectsSpec) }
            ) { backStackEntry ->
                val character: CharacterDetails = backStackEntry.toRoute()
                CharacterDetailsScreen(
                    characterId = character.characterId,
                    onBackClick = { navController.popBackStack() },
                    onShareCard = { id -> navController.navigate(ShareStudio(ShareStudioSubject.CHARACTER.name, id)) },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, com.anisync.android.presentation.util.TransitionKeys.CHARACTER))
                    },
                    onStaffClick = { staffId ->
                        navController.navigate(StaffDetails(staffId))
                    },
                    onTrailLabel = backStackEntry::recordTrailLabel,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // STAFF DETAILS SCREEN - Shared Axis Z (Depth)
            // =================================================================
            composable<StaffDetails>(
                deepLinks = listOf(
                    navDeepLink { uriPattern = "https://anilist.co/staff/{staffId}" },
                    navDeepLink { uriPattern = "https://anilist.co/staff/{staffId}/.*" }
                ),
                // Fade only: the staff image morphs from the staff row (shared bounds);
                // a slide would double-move it, like the media cover did.
                enterTransition = { fadeIn(animationSpec = effectsSpec) },
                exitTransition = { fadeOut(animationSpec = effectsSpec) },
                popEnterTransition = { fadeIn(animationSpec = effectsSpec) },
                popExitTransition = { fadeOut(animationSpec = effectsSpec) }
            ) { backStackEntry ->
                val staff: StaffDetails = backStackEntry.toRoute()
                StaffDetailsScreen(
                    staffId = staff.staffId,
                    onBackClick = { navController.popBackStack() },
                    onShareCard = { id -> navController.navigate(ShareStudio(ShareStudioSubject.STAFF.name, id)) },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "staff"))
                    },
                    onCharacterClick = { characterId ->
                        navController.navigate(CharacterDetails(characterId))
                    },
                    onTrailLabel = backStackEntry::recordTrailLabel,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // STUDIO DETAILS SCREEN - Shared Axis Z (Depth)
            // =================================================================
            composable<StudioDetails>(
                deepLinks = listOf(
                    navDeepLink { uriPattern = "https://anilist.co/studio/{studioId}" },
                    navDeepLink { uriPattern = "https://anilist.co/studio/{studioId}/.*" }
                ),
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val studio: StudioDetails = backStackEntry.toRoute()
                StudioDetailsScreen(
                    studioId = studio.studioId,
                    onBackClick = { navController.popBackStack() },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "studio"))
                    },
                    onTrailLabel = backStackEntry::recordTrailLabel,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // STUDIO MEDIA GRID - Shared Axis Z (Depth)
            // =================================================================
            composable<StudioMediaGrid>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val grid: StudioMediaGrid = backStackEntry.toRoute()
                StudioMediaGridScreen(
                    studioId = grid.studioId,
                    studioName = grid.studioName,
                    onBackClick = { navController.popBackStack() },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "studio_grid"))
                    },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // STAFF MEDIA GRID - Shared Axis Z (Depth)
            // =================================================================
            composable<StaffMediaGrid>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val grid: StaffMediaGrid = backStackEntry.toRoute()
                StaffMediaGridScreen(
                    staffId = grid.staffId,
                    staffName = grid.staffName,
                    onBackClick = { navController.popBackStack() },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "staff_grid"))
                    },
                    onCharacterClick = { characterId ->
                        navController.navigate(CharacterDetails(characterId))
                    },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // STAFF PRODUCTION MEDIA GRID - Shared Axis Z (Depth)
            // =================================================================
            composable<StaffProductionMediaGrid>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val grid: StaffProductionMediaGrid = backStackEntry.toRoute()
                StaffProductionMediaGridScreen(
                    staffId = grid.staffId,
                    staffName = grid.staffName,
                    onBackClick = { navController.popBackStack() },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "staff_production_grid"))
                    },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // SECTION GRID SCREEN - Shared Axis Z (Depth)
            // =================================================================
            // Grid view for "See All" uses same depth pattern as Details
            composable<SectionGrid>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val sectionGrid: SectionGrid = backStackEntry.toRoute()

                if (sectionGrid.sectionType == "favorites") {
                    FavoritesGridScreen(
                        sectionTitle = sectionGrid.sectionTitle,
                        onBackClick = { navController.popBackStack() },
                        onMediaClick = { mediaId ->
                            navController.navigate(MediaDetails(mediaId, "sectiongrid"))
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                } else {
                    SectionGridScreen(
                        sectionTitle = sectionGrid.sectionTitle,
                        sectionType = sectionGrid.sectionType,
                        onBackClick = { navController.popBackStack() },
                        onMediaClick = { mediaId ->
                            navController.navigate(MediaDetails(mediaId, "sectiongrid"))
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
            }

            // =================================================================
            // MEDIA RELATIONS GRID - Shared Axis Z (Depth)
            // =================================================================
            composable<MediaRelationsGrid>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val grid: MediaRelationsGrid = backStackEntry.toRoute()
                MediaArtworkThemeOverride(grid.coverColor) {
                    MediaRelationsGridScreen(
                        mediaId = grid.mediaId,
                        mediaTitle = grid.mediaTitle,
                        onBackClick = { navController.popBackStack() },
                        onRelationClick = { relationMediaId ->
                            navController.navigate(MediaDetails(relationMediaId, "relations_grid"))
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
            }

            // =================================================================
            // MEDIA THEMES (OPENINGS & ENDINGS) - Shared Axis Z (Depth)
            // =================================================================
            composable<MediaThemes>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: MediaThemes = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    MediaThemesScreen(
                        mediaTitle = route.mediaTitle,
                        totalEpisodes = route.totalEpisodes,
                        coverUrl = route.coverUrl,
                        onBackClick = { navController.popBackStack() }
                    )
                }
            }

            // =================================================================
            // CHARACTER MEDIA GRID - Shared Axis Z (Depth)
            // =================================================================
            composable<CharacterMediaGrid>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val grid: CharacterMediaGrid = backStackEntry.toRoute()
                CharacterMediaGridScreen(
                    characterId = grid.characterId,
                    characterName = grid.characterName,
                    onBackClick = { navController.popBackStack() },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, com.anisync.android.presentation.util.TransitionKeys.CHARACTER_GRID))
                    },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // =================================================================
            // FORUM SEARCH WITH A PRESELECTED CATEGORY OR MEDIA
            // =================================================================
            composable<ForumSearch>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: ForumSearch = backStackEntry.toRoute()
                ForumScreen(
                    onThreadClick = { id, title -> navController.navigate(ForumThreadDetail(id, title)) },
                    onThreadCommentClick = { id, commentId -> navController.navigate(ForumThreadDetail(id, "", commentId)) },
                    onCreateThreadClick = { navController.navigate(CreateThread()) },
                    onCreateThreadForMedia = { id, title, cover -> navController.navigate(CreateThread(id, title, cover.orEmpty())) },
                    onMediaClick = { id -> navController.navigate(MediaDetails(id, "forum")) },
                    onSearchCategory = { category -> navController.navigate(ForumSearch(categoryId = category.id, categoryName = category.name)) },
                    onSearchMedia = { media -> navController.navigate(ForumSearch(mediaId = media.mediaId, mediaTitle = media.title, mediaCoverUrl = media.coverUrl.orEmpty(), mediaImageColor = media.imageColor.orEmpty())) },
                    onUserClick = navigateToUserProfile,
                    initialSearchCategory = if (route.categoryId != 0) ForumCategory(route.categoryId, route.categoryName) else null,
                    initialSearchMedia = if (route.mediaId != 0) ForumMediaCategory(route.mediaId, route.mediaTitle, route.mediaCoverUrl, route.mediaImageColor) else null
                )
            }

            // =================================================================
            // FORUM CATEGORY BROWSE - Shared Axis Z (Depth)
            // =================================================================
            composable<ForumCategoryBrowse>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: ForumCategoryBrowse = backStackEntry.toRoute()
                ForumCategoryScreen(
                    categoryId = route.categoryId,
                    categoryName = route.categoryName,
                    onBackClick = { navController.popBackStack() },
                    onThreadClick = { threadId, threadTitle ->
                        navController.navigate(ForumThreadDetail(threadId, threadTitle))
                    },
                    onThreadCommentClick = { threadId, commentId ->
                        navController.navigate(
                            ForumThreadDetail(threadId, "", commentId)
                        )
                    },
                    onUserClick = navigateToUserProfile,
                    onSearchCategory = { category -> navController.navigate(ForumSearch(categoryId = category.id, categoryName = category.name)) },
                    onSearchMedia = { media -> navController.navigate(ForumSearch(mediaId = media.mediaId, mediaTitle = media.title, mediaCoverUrl = media.coverUrl.orEmpty(), mediaImageColor = media.imageColor.orEmpty())) }
                )
            }

            // =================================================================
            // FORUM THREAD DETAIL - Shared Axis Z (Depth)
            // =================================================================
            composable<ForumThreadDetail>(
                deepLinks = listOf(
                    navDeepLink<ForumThreadDetail>(basePath = "anisync://forum/thread"),
                    // AniList forum thread URLs (e.g., https://anilist.co/forum/thread/12345)
                    navDeepLink { uriPattern = "https://anilist.co/forum/thread/{threadId}" },
                    // AniList forum thread URLs with slug
                    navDeepLink { uriPattern = "https://anilist.co/forum/thread/{threadId}/{slug}" },
                    // Comment-anchored URLs
                    navDeepLink { uriPattern = "https://anilist.co/forum/thread/{threadId}/comment/{commentId}" },
                ),
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: ForumThreadDetail = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    ProfileColorThemeOverride(route.profileColor) {
                        ThreadDetailScreen(
                            threadId = route.threadId,
                            threadTitle = route.threadTitle,
                            targetCommentId = if (route.commentId != 0) route.commentId else null,
                            // A direct AniList /comment/{id} deep link must open the focused
                            // comment view just like tapping Comment from a user's profile.
                            commentDetailMode = route.commentDetailMode || route.commentId != 0,
                            onBackClick = { navController.popBackStack() },
                            onOpenThread = { threadId, threadTitle ->
                                navController.navigate(ForumThreadDetail(threadId, threadTitle))
                            },
                            onUserClick = navigateToUserProfile,
                            onSearchCategory = { category -> navController.navigate(ForumSearch(categoryId = category.id, categoryName = category.name)) },
                            onSearchMedia = { media -> navController.navigate(ForumSearch(mediaId = media.mediaId, mediaTitle = media.title, mediaCoverUrl = media.coverUrl.orEmpty(), mediaImageColor = media.imageColor.orEmpty())) },
                            onEditThread = {
                                navController.navigate(
                                    EditThreadBody(it, route.coverColor, route.profileColor)
                                )
                            },
                            onTrailLabel = backStackEntry::recordTrailLabel
                        )
                    }
                }
            }

            // =================================================================
            // ACTIVITY DETAIL - Shared Axis Z (Depth)
            // =================================================================
            composable<ActivityDetail>(
                deepLinks = listOf(
                    navDeepLink<ActivityDetail>(basePath = "anisync://activity"),
                    navDeepLink { uriPattern = "https://anilist.co/activity/{activityId}" },
                    navDeepLink { uriPattern = "https://anilist.co/activity/{activityId}/.*" }
                ),
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: ActivityDetail = backStackEntry.toRoute()
                ProfileColorThemeOverride(route.profileColor) {
                    ActivityDetailScreen(
                        activityId = route.activityId,
                        targetReplyId = if (route.targetReplyId != 0) route.targetReplyId else null,
                        onBackClick = { navController.popBackStack() },
                        onUserClick = navigateToUserProfile,
                        onEditActivity = {
                            navController.navigate(EditActivity(it, profileColor = route.profileColor))
                        }
                    )
                }
            }

            // =================================================================
            // EDIT ACTIVITY - Shared Axis Z (Depth)
            // =================================================================
            composable<EditActivity>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: EditActivity = backStackEntry.toRoute()
                ProfileColorThemeOverride(route.profileColor) {
                    EditActivityScreen(
                        onBackClick = { navController.popBackStack() },
                        onSaved = { navController.popBackStack() }
                    )
                }
            }

            // =================================================================
            // CREATE STATUS - Shared Axis Z (Depth)
            // =================================================================
            composable<CreateStatus>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                CreateStatusScreen(
                    onBackClick = { navController.popBackStack() },
                    onPosted = { navController.popBackStack() }
                )
            }

            // =================================================================
            // NOTIFICATIONS INBOX - Shared Axis Z (Depth)
            // =================================================================
            composable<Notifications>(
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://notifications" }
                ),
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                NotificationsListDetail(
                    navController = navController,
                    onBackClick = { navController.popBackStack() },
                    onSettingsClick = { navController.navigate(SettingsNotifications) },
                )
            }

            // =================================================================
            // AIRING CALENDAR - Shared Axis Z (Depth)
            // =================================================================
            composable<Calendar>(
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://calendar" }
                ),
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                CalendarScreen(
                    onBackClick = { navController.popBackStack() },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "calendar"))
                    }
                )
            }

            // =================================================================
            // NOTES JOURNAL - Shared Axis Z (Depth)
            // =================================================================
            composable<Notes>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                NotesJournalScreen(
                    onBackClick = { navController.popBackStack() },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "notes"))
                    }
                )
            }

            // =================================================================
            // CREATE THREAD - Shared Axis Z (Depth)
            // =================================================================
            // Local offline notes
            composable<LocalNotes>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                LocalNotesScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenNote = { noteId, openInEditMode -> navController.navigate(LocalNoteDetail(noteId, openInEditMode)) }
                )
            }

            composable<LocalNoteDetail>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: LocalNoteDetail = backStackEntry.toRoute()
                LocalNoteDetailScreenRoute(
                    noteId = route.noteId,
                    openInEditMode = route.openInEditMode,
                    onBack = { navController.popBackStack() }
                )
            }

            // Create forum thread
            composable<CreateThread>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: CreateThread = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    ForumThreadInputScreen(
                        onBackClick = { navController.popBackStack() },
                        onThreadCreated = { navController.popBackStack() }
                    )
                }
            }

            // =================================================================
            // EDIT THREAD BODY - Shared Axis Z (Depth)
            // =================================================================
            composable<EditThreadBody>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: EditThreadBody = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    ProfileColorThemeOverride(route.profileColor) {
                        EditThreadBodyScreen(
                            onBackClick = { navController.popBackStack() },
                            onSaved = { navController.popBackStack() }
                        )
                    }
                }
            }

            // =================================================================
            // FORUM MEDIA THREADS - Shared Axis Z (Depth)
            // =================================================================
            composable<ForumMediaThreads>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) { backStackEntry ->
                val route: ForumMediaThreads = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    ForumMediaThreadsScreen(
                        mediaTitle = route.mediaTitle,
                        onBackClick = { navController.popBackStack() },
                        onThreadClick = { threadId, threadTitle ->
                            navController.navigate(
                                ForumThreadDetail(threadId, threadTitle, coverColor = route.coverColor)
                            )
                        },
                        onThreadCommentClick = { threadId, commentId ->
                            navController.navigate(
                                ForumThreadDetail(threadId, "", commentId, route.coverColor)
                            )
                        },
                        onUserClick = navigateToUserProfile,
                        onSearchCategory = { category -> navController.navigate(ForumSearch(categoryId = category.id, categoryName = category.name)) },
                        onSearchMedia = { media -> navController.navigate(ForumSearch(mediaId = media.mediaId, mediaTitle = media.title, mediaCoverUrl = media.coverUrl.orEmpty(), mediaImageColor = media.imageColor.orEmpty())) },
                        onCreateThread = {
                            navController.navigate(
                                CreateThread(
                                    mediaId = route.mediaId,
                                    mediaTitle = route.mediaTitle,
                                    coverColor = route.coverColor
                                )
                            )
                        }
                    )
                }
            }

            // =================================================================
            // SETTINGS SCREENS - Shared Axis Z (Depth)
            // =================================================================

            // Settings Hub
            composable<Settings>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                SettingsListDetail(
                    navController = navController,
                    onBackClick = { navController.popBackStack() }
                )
            }

            // General settings
            composable<SettingsGeneral>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                GeneralScreen(
                    onBackClick = { navController.popBackStack() },
                    onNavigateToLanguage = { navController.navigate(SettingsLanguage) }
                )
            }

            // Look and Feel Settings
            composable<SettingsLookAndFeel>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                LookAndFeelScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // App language picker
            composable<SettingsLanguage>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                LanguageScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // AniList settings (account management + AniList account options)
            composable<SettingsAniList>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                AniListSettingsScreen(
                    onLogout = {
                        navController.navigate(Login) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }

            // CloudStream provider repositories and extension manager
            composable<SettingsCloudStream>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                CloudStreamSettingsScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // Notifications Settings
            composable<SettingsNotifications>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                NotificationsScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable<SettingsRecaps>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                RecapsScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenNotifications = { navController.navigate(SettingsNotifications) }
                )
            }

            // Storage Settings
            composable<SettingsStorage>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                StorageScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // About Settings
            composable<SettingsAbout>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                AboutScreen(
                    onBackClick = { navController.popBackStack() },
                    onNavigateToOpenSourceLicenses = { navController.navigate(SettingsOpenSourceLicenses) },
                    onNavigateToAcknowledgments = { navController.navigate(SettingsAcknowledgments) },
                    onNavigateToLinks = { navController.navigate(SettingsLinks) },
                    onNavigateToSupport = { navController.navigate(SettingsSupport) }
                )
            }

            // Support AniSync
            composable<SettingsSupport>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                SupportScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // Open Source Licenses
            composable<SettingsOpenSourceLicenses>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                OpenSourceLicensesScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // Acknowledgments
            composable<SettingsAcknowledgments>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                AcknowledgmentsScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // Updates Screen
            composable<SettingsUpdates>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                UpdatesScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // Links Screen
            composable<SettingsLinks>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                LinksScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // Developer Tools (debug builds only — route is only navigated to from debug UI)
            composable<SettingsDeveloperTools>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                DeveloperToolsScreen(
                    onBackClick = { navController.popBackStack() },
                    onFontPlaygroundClick = { navController.navigate(SettingsFontPlayground) },
                    onRecapBuilderClick = { navController.navigate(SettingsRecapBuilder) }
                )
            }

            // Font Playground (debug builds only — route is only navigated to from debug UI)
            composable<SettingsFontPlayground>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                FontSettingsScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            // Recap builder (Developer Tools)
            composable<SettingsRecapBuilder>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                RecapBuilderScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenStory = { navController.navigate(it) }
                )
            }

            // Media upload host config
            composable<SettingsMediaUpload>(
                enterTransition = { sharedAxisZEnter() },
                exitTransition = { sharedAxisZExit() },
                popEnterTransition = { sharedAxisZPopEnter() },
                popExitTransition = { sharedAxisZPopExit() }
            ) {
                MediaUploadSettingsScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }
        }

            entryEditorState.editingEntry?.let { entry ->
                EditLibraryEntrySheet(
                    entry = entry,
                    titleLanguage = entryEditorState.titleLanguage,
                    scoreFormat = entryEditorState.userScoreFormat,
                    availableCustomLists = entryEditorState.customListNames,
                    advancedScoringCategories = entryEditorState.advancedScoringCategories,
                    onDismiss = { entryEditorViewModel.onAction(LibraryAction.DismissEditor) },
                    onSave = { updatedEntry ->
                        entryEditorViewModel.onAction(LibraryAction.UpdateEntry(updatedEntry))
                        entryEditorViewModel.onAction(LibraryAction.DismissEditor)
                    },
                    onDelete = {
                        entryEditorViewModel.onAction(LibraryAction.DeleteEntry(entry.id, entry.mediaId))
                        entryEditorViewModel.onAction(LibraryAction.DismissEditor)
                    }
                )
            }
        }
    }
}
