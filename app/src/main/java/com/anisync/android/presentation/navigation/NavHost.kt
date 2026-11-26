package com.anisync.android.presentation.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import com.anisync.android.presentation.discover.PresetSearchScreen
import com.anisync.android.presentation.discover.SectionGridScreen
import com.anisync.android.presentation.discover.resultType
import com.anisync.android.presentation.feed.CreateStatusScreen
import com.anisync.android.presentation.feed.FeedListDetail
import com.anisync.android.presentation.feed.FeedScreen
import com.anisync.android.presentation.forum.ForumCategoryScreen
import com.anisync.android.presentation.forum.ForumMediaThreadsScreen
import com.anisync.android.presentation.forum.ForumListDetail
import com.anisync.android.presentation.forum.ForumScreen
import com.anisync.android.presentation.forum.ForumThreadInputScreen
import com.anisync.android.presentation.forum.EditThreadBodyScreen
import com.anisync.android.presentation.forum.ThreadDetailScreen
import com.anisync.android.presentation.library.LibraryListDetail
import com.anisync.android.presentation.library.LibraryScreen
import com.anisync.android.presentation.login.LoginScreen
import com.anisync.android.presentation.notifications.NotificationsListDetail
import com.anisync.android.presentation.profile.ProfileScreen
import com.anisync.android.presentation.review.RecentReviewsScreen
import com.anisync.android.presentation.review.ReviewDetailScreen
import com.anisync.android.presentation.review.WriteReviewScreen
import com.anisync.android.presentation.settings.AboutScreen
import com.anisync.android.presentation.settings.AcknowledgmentsScreen
import com.anisync.android.presentation.settings.AniListSettingsScreen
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
import com.anisync.android.presentation.util.TransitionKeys

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AniSyncNavHost(
    navController: NavHostController,
    onMediaClick: (mediaId: Int, sourceScreen: String) -> Unit,
    modifier: Modifier = Modifier,
    startDestination: Any = Library
) {
    val navigateToUserProfile: (String) -> Unit = { username ->
        username.trim().takeIf { it.isNotEmpty() }?.let { nonEmptyUsername ->
            navController.navigate(UserProfile(nonEmptyUsername, from = Morphs.take(Morphs.USER, nonEmptyUsername)))
        }
    }

    val navigateToActivity: (Int) -> Unit = { activityId ->
        navController.navigate(ActivityDetail(activityId, from = Morphs.take(Morphs.ACTIVITY, activityId)))
    }

    val navigateToProfileActivity: (Int, String?) -> Unit = { activityId, profileColor ->
        navController.navigate(
            ActivityDetail(activityId, profileColor = profileColor, from = Morphs.take(Morphs.ACTIVITY, activityId))
        )
    }

    val navigateToProfileActivityReply: (Int, Int, String?) -> Unit = { activityId, replyId, profileColor ->
        navController.navigate(
            ActivityDetail(activityId = activityId, targetReplyId = replyId, profileColor = profileColor)
        )
    }

    val motionScheme = MaterialTheme.motionScheme
    // The recap story keeps its own zoom.
    val effectsSpec = remember(motionScheme) { motionScheme.defaultEffectsSpec<Float>() }
    val scaleSpec = remember(motionScheme) { motionScheme.defaultSpatialSpec<Float>() }

    val coverViewports = remember(navController) { CoverViewports(navController) }
    val coverMorph = remember { CoverMorph() }

    SharedTransitionLayout(modifier = modifier.coverViewportOrigin(coverViewports)) {
        val sharedScope = this
        val transitions = remember(motionScheme, navController, sharedScope) {
            AppTransitions(
                scheme = motionScheme,
                currentEntryId = { navController.currentBackStackEntry?.id },
                morphs = { it.morphKey() != null },
                // A morph turned around mid move keeps the openness it has tracked.
                onMorph = { entry, opening ->
                    entry.morphKey()?.let { coverMorph.start(it, opening, turning = sharedScope.isTransitionActive) }
                },
            )
        }
        val pushBack = rememberPushBack(navController, transitions)
        val popBack: () -> Unit = remember(pushBack) { { pushBack.pop() } }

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
                    navController.navigateSafely(CharacterDetails(characterId, Morphs.take(Morphs.CHARACTER, characterId)))
                },
                onStaffClick = { staffId ->
                    navController.navigateSafely(StaffDetails(staffId, Morphs.take(Morphs.STAFF, staffId)))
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

        CompositionLocalProvider(
            LocalAniLinkCallbacks provides aniLinkCallbacks,
            LocalBackTrailHost provides backTrailHost,
            LocalCoverViewports provides coverViewports,
            LocalCoverMorph provides coverMorph,
            LocalNavSharedScope provides sharedScope,
        ) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier,
            // A back gesture never reads a destination's own pop transitions, only these. They
            // mirror a plain pop, except that a slide follows the edge the swipe started from.
            predictivePopEnterTransition = { swipeEdge -> with(transitions) { predictivePopEnter(swipeEdge) } },
            predictivePopExitTransition = { swipeEdge -> with(transitions) { predictivePopExit(swipeEdge) } },
        ) {
            // --- Login screen ---
            tab<Login>(transitions) {
                LoginScreen()
            }

            // --- Main tabs ---

            tab<Library>(transitions) {
                // Optimization: Memoize the callback to prevent unnecessary recompositions of LibraryScreen
                val onLibraryMediaClick = remember(onMediaClick) { 
                    { mediaId: Int -> onMediaClick(mediaId, "library") } 
                }
                
                LibraryListDetail(
                    navController = navController,
                    onMediaClickFullScreen = onLibraryMediaClick,
                    onSearchResultClickFullScreen = { onMediaClick(it, TransitionKeys.LIBRARY_SEARCH) },
                    onNavigateToCalendar = { navController.navigate(Calendar) },
                    onNavigateToNotes = { navController.navigate(Notes) },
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

            tab<Discover>(
                transitions = transitions,
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://discover" }
                )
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

            // --- Feed tab ---

            tab<Feed>(transitions) {
                FeedListDetail(
                    navController = navController,
                    onActivityClickFullScreen = navigateToActivity,
                )
            }

            tab<Profile>(transitions) {
                // Optimization: Memoize callbacks
                val onProfileMediaClick = remember(onMediaClick) { 
                    { mediaId: Int -> onMediaClick(mediaId, Morphs.take(Morphs.TITLE, mediaId) ?: "profile") } 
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
                        navController.navigate(CharacterDetails(characterId, Morphs.take(Morphs.CHARACTER, characterId)))
                    },
                    onStaffClick = { staffId ->
                        navController.navigate(StaffDetails(staffId, Morphs.take(Morphs.STAFF, staffId)))
                    },
                    onVoiceActorClick = { staffId ->
                        navController.navigate(StaffDetails(staffId, Morphs.take(Morphs.STAFF, staffId)))
                    },
                    onStudioClick = { studioId ->
                        navController.navigate(StudioDetails(studioId, Morphs.take(Morphs.STUDIO, studioId)))
                    },
                    onUserClick = navigateToUserProfile,
                    onThreadClick = { threadId, threadTitle, profileColor ->
                        navController.navigate(
                            ForumThreadDetail(
                                threadId,
                                threadTitle,
                                profileColor = profileColor,
                                from = Morphs.take(Morphs.THREAD, threadId)
                            )
                        )
                    },
                    onCommentClick = { threadId, commentId, threadTitle, profileColor ->
                        navController.navigate(
                            ForumThreadDetail(threadId, threadTitle, commentId, profileColor = profileColor)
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

            page<UserProfile>(
                transitions = transitions,
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://user/{username}" },
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}" },
                    // The segment after the name picks the tab, so a shared list link opens that list
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}/{tab}" },
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}/{tab}/{section}" },
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}/{tab}/{section}/.*" },
                    navDeepLink { uriPattern = "https://anilist.co/user/{username}/.*" }
                )
            ) { backStackEntry ->
                val user: UserProfile = backStackEntry.toRoute()
                val onProfileMediaClick = remember(onMediaClick) { 
                    { mediaId: Int -> onMediaClick(mediaId, Morphs.take(Morphs.TITLE, mediaId) ?: "user_profile") } 
                }
                
                // Someone else's profile hides the main bar, so nothing on it has a bar to clear.
                CompositionLocalProvider(LocalMainNavBarInset provides 0.dp) {
                    ProfileScreen(
                        onMediaClick = onProfileMediaClick,
                        onCharacterClick = { characterId ->
                            navController.navigate(CharacterDetails(characterId, Morphs.take(Morphs.CHARACTER, characterId)))
                        },
                        onStaffClick = { staffId ->
                            navController.navigate(StaffDetails(staffId, Morphs.take(Morphs.STAFF, staffId)))
                        },
                        onVoiceActorClick = { staffId ->
                            navController.navigate(StaffDetails(staffId, Morphs.take(Morphs.STAFF, staffId)))
                        },
                        onStudioClick = { studioId ->
                            navController.navigate(StudioDetails(studioId, Morphs.take(Morphs.STUDIO, studioId)))
                        },
                        onUserClick = navigateToUserProfile,
                        onThreadClick = { threadId, threadTitle, profileColor ->
                            navController.navigate(
                                ForumThreadDetail(
                                    threadId,
                                    threadTitle,
                                    profileColor = profileColor,
                                    from = Morphs.take(Morphs.THREAD, threadId)
                                )
                            )
                        },
                        onCommentClick = { threadId, commentId, threadTitle, profileColor ->
                            navController.navigate(
                                ForumThreadDetail(threadId, threadTitle, commentId, profileColor = profileColor)
                            )
                        },
                        onActivityClick = navigateToProfileActivity,
                        onLastReplyClick = navigateToProfileActivityReply,
                        onLogoutClick = { }, // Not used for other users
                        onNavigateToSettings = { }, // Not used for other users
                        isOwnProfile = false,
                        onBackClick = popBack,
                        morphKey = Morphs.pageKey(user.from, Morphs.USER, user.username),
                        onShareCard = { navController.navigate(it) },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
            }

            // --- Forum tab ---

            tab<Forum>(transitions) {
                val onThreadClick = remember(navController) {
                    { threadId: Int, threadTitle: String ->
                        navController.navigate(
                            ForumThreadDetail(threadId, threadTitle, from = Morphs.take(Morphs.THREAD, threadId))
                        )
                    }
                }
                ForumListDetail(
                    navController = navController,
                    onThreadClickFullScreen = onThreadClick,
                    onNavigateToSettings = { navController.navigate(Settings) },
                )
            }

            // --- Media details screen ---
            page<MediaDetails>(
                transitions = transitions,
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
                )
            ) { backStackEntry ->
                val details: MediaDetails = backStackEntry.toRoute()

                MediaDetailsScreen(
                    mediaId = details.mediaId,
                    sourceScreen = details.sourceScreen,
                    onBackClick = popBack,
                    onRelationClick = { relationMediaId ->
                        navController.navigate(MediaDetails(relationMediaId, TransitionKeys.MEDIA_DETAILS))
                    },
                    onRecommendationClick = { recommendedMediaId ->
                        navController.navigate(MediaDetails(recommendedMediaId, TransitionKeys.RECOMMENDATIONS))
                    },
                    onCharacterClick = { characterId ->
                        navController.navigate(CharacterDetails(characterId, Morphs.take(Morphs.CHARACTER, characterId)))
                    },
                    onStaffClick = { staffId ->
                        navController.navigate(StaffDetails(staffId, Morphs.take(Morphs.STAFF, staffId)))
                    },
                    onStudioClick = { studioId ->
                        navController.navigate(StudioDetails(studioId, Morphs.take(Morphs.STUDIO, studioId)))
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
                            ReviewDetail(
                                reviewId,
                                sourceScreen = "media_details",
                                coverColor = coverColor,
                                from = Morphs.take(Morphs.REVIEW, reviewId)
                            )
                        )
                    },
                    onDiscussionClick = { threadId, threadTitle, coverColor ->
                        navController.navigate(
                            ForumThreadDetail(
                                threadId,
                                threadTitle,
                                coverColor = coverColor,
                                from = Morphs.take(Morphs.THREAD, threadId)
                            )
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
                    onOpenSearch = { navController.navigateSafely(it) },
                    onTrailLabel = backStackEntry::recordTrailLabel,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // --- Media recommendations grid ---
            page<MediaRecommendationsGrid>(transitions) { backStackEntry ->
                val grid: MediaRecommendationsGrid = backStackEntry.toRoute()
                MediaArtworkThemeOverride(grid.coverColor) {
                    MediaRecommendationsGridScreen(
                        mediaId = grid.mediaId,
                        mediaTitle = grid.mediaTitle,
                        onBackClick = popBack,
                        onRecommendationClick = { recId ->
                            navController.navigate(MediaDetails(recId, TransitionKeys.RECOMMENDATIONS_GRID))
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
            }

            // --- Write review editor ---
            page<WriteReview>(transitions) { backStackEntry ->
                val route: WriteReview = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    WriteReviewScreen(
                        onBackClick = popBack,
                        onReviewSaved = { navController.popBackStack() }
                    )
                }
            }

            // --- Review detail screen ---
            page<ReviewDetail>(
                transitions = transitions,
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://review/{reviewId}" },
                    navDeepLink { uriPattern = "https://anilist.co/review/{reviewId}" },
                    navDeepLink { uriPattern = "https://anilist.co/review/{reviewId}/.*" }
                )
            ) { backStackEntry ->
                val route: ReviewDetail = backStackEntry.toRoute()
                ReviewDetailScreen(
                    reviewId = route.reviewId,
                    sourceScreen = route.sourceScreen,
                    coverColor = route.coverColor,
                    morphKey = Morphs.pageKey(route.from, Morphs.REVIEW, route.reviewId),
                    onBackClick = popBack,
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
                    onClose = popBack,
                    onOpenStudio = { navController.navigate(it) },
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

            page<ShareStudio>(
                transitions = transitions,
                // A recap notification's Share card opens the studio straight on its card.
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://studio/{subject}/{id}?periodKey={periodKey}" }
                )
            ) { backStackEntry ->
                val route: ShareStudio = backStackEntry.toRoute()
                ShareStudioScreen(
                    coverColor = route.coverColor,
                    profileColor = route.profileColor,
                    onClose = popBack
                )
            }

            // --- Recent reviews screen ---
            page<RecentReviews>(transitions) {
                RecentReviewsScreen(
                    onBackClick = popBack,
                    onReviewClick = { reviewId ->
                        navController.navigate(
                            ReviewDetail(reviewId, sourceScreen = "recent_reviews", from = Morphs.take(Morphs.REVIEW, reviewId))
                        )
                    },
                    onUserClick = navigateToUserProfile,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // --- Character details screen ---
            page<CharacterDetails>(
                transitions = transitions,
                deepLinks = listOf(
                    // AniList character URLs (e.g., https://anilist.co/character/40882)
                    navDeepLink { uriPattern = "https://anilist.co/character/{characterId}" },
                    // AniList character URLs with a slug
                    navDeepLink { uriPattern = "https://anilist.co/character/{characterId}/.*" }
                )
            ) { backStackEntry ->
                val character: CharacterDetails = backStackEntry.toRoute()
                CharacterDetailsScreen(
                    characterId = character.characterId,
                    morphKey = Morphs.pageKey(character.from, Morphs.CHARACTER, character.characterId),
                    onBackClick = popBack,
                    onShareCard = { id -> navController.navigate(ShareStudio(ShareStudioSubject.CHARACTER.name, id)) },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, com.anisync.android.presentation.util.TransitionKeys.CHARACTER))
                    },
                    onStaffClick = { staffId ->
                        navController.navigate(StaffDetails(staffId, Morphs.take(Morphs.STAFF, staffId)))
                    },
                    onTrailLabel = backStackEntry::recordTrailLabel,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // --- Staff details screen ---
            page<StaffDetails>(
                transitions = transitions,
                deepLinks = listOf(
                    navDeepLink { uriPattern = "https://anilist.co/staff/{staffId}" },
                    navDeepLink { uriPattern = "https://anilist.co/staff/{staffId}/.*" }
                )
            ) { backStackEntry ->
                val staff: StaffDetails = backStackEntry.toRoute()
                StaffDetailsScreen(
                    staffId = staff.staffId,
                    morphKey = Morphs.pageKey(staff.from, Morphs.STAFF, staff.staffId),
                    onBackClick = popBack,
                    onShareCard = { id -> navController.navigate(ShareStudio(ShareStudioSubject.STAFF.name, id)) },
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, Morphs.take(Morphs.TITLE, mediaId) ?: "staff"))
                    },
                    onCharacterClick = { characterId ->
                        navController.navigate(CharacterDetails(characterId, Morphs.take(Morphs.CHARACTER, characterId)))
                    },
                    onTrailLabel = backStackEntry::recordTrailLabel,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // --- Studio details screen ---
            page<StudioDetails>(
                transitions = transitions,
                deepLinks = listOf(
                    navDeepLink { uriPattern = "https://anilist.co/studio/{studioId}" },
                    navDeepLink { uriPattern = "https://anilist.co/studio/{studioId}/.*" }
                )
            ) { backStackEntry ->
                val studio: StudioDetails = backStackEntry.toRoute()
                StudioDetailsScreen(
                    studioId = studio.studioId,
                    morphKey = Morphs.pageKey(studio.from, Morphs.STUDIO, studio.studioId),
                    onBackClick = popBack,
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "studio"))
                    },
                    onTrailLabel = backStackEntry::recordTrailLabel,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // --- Studio media grid ---
            page<StudioMediaGrid>(transitions) { backStackEntry ->
                val grid: StudioMediaGrid = backStackEntry.toRoute()
                StudioMediaGridScreen(
                    studioId = grid.studioId,
                    studioName = grid.studioName,
                    onBackClick = popBack,
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "studio_grid"))
                    },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // --- Staff media grid ---
            page<StaffMediaGrid>(transitions) { backStackEntry ->
                val grid: StaffMediaGrid = backStackEntry.toRoute()
                StaffMediaGridScreen(
                    staffId = grid.staffId,
                    staffName = grid.staffName,
                    onBackClick = popBack,
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "staff_grid"))
                    },
                    onCharacterClick = { characterId ->
                        navController.navigate(CharacterDetails(characterId, Morphs.take(Morphs.CHARACTER, characterId)))
                    },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // --- Staff production media grid ---
            page<StaffProductionMediaGrid>(transitions) { backStackEntry ->
                val grid: StaffProductionMediaGrid = backStackEntry.toRoute()
                StaffProductionMediaGridScreen(
                    staffId = grid.staffId,
                    staffName = grid.staffName,
                    onBackClick = popBack,
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, "staff_production_grid"))
                    },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // --- Section grid screen ---
            // Grid view for "See All" uses same depth pattern as Details
            page<SectionGrid>(transitions) { backStackEntry ->
                val sectionGrid: SectionGrid = backStackEntry.toRoute()

                if (sectionGrid.sectionType == "favorites") {
                    FavoritesGridScreen(
                        sectionTitle = sectionGrid.sectionTitle,
                        onBackClick = popBack,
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
                        onBackClick = popBack,
                        onMediaClick = { mediaId ->
                            navController.navigate(MediaDetails(mediaId, "sectiongrid"))
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
            }

            page<PresetSearch>(transitions) { backStackEntry ->
                val route: PresetSearch = backStackEntry.toRoute()
                PresetSearchScreen(
                    mediaType = route.resultType,
                    navController = navController,
                    onBackClick = popBack,
                    onMediaClick = { onMediaClick(it, TransitionKeys.DISCOVER) },
                    onCharacterClick = { navController.navigate(CharacterDetails(it, Morphs.take(Morphs.CHARACTER, it))) },
                    onStaffClick = { navController.navigate(StaffDetails(it, Morphs.take(Morphs.STAFF, it))) },
                    onStudioClick = { navController.navigate(StudioDetails(it, Morphs.take(Morphs.STUDIO, it))) },
                    onUserClick = navigateToUserProfile
                )
            }

            // --- Media relations grid ---
            page<MediaRelationsGrid>(transitions) { backStackEntry ->
                val grid: MediaRelationsGrid = backStackEntry.toRoute()
                MediaArtworkThemeOverride(grid.coverColor) {
                    MediaRelationsGridScreen(
                        mediaId = grid.mediaId,
                        mediaTitle = grid.mediaTitle,
                        onBackClick = popBack,
                        onRelationClick = { relationMediaId ->
                            navController.navigate(MediaDetails(relationMediaId, "relations_grid"))
                        },
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this
                    )
                }
            }

            // --- Media themes (openings & endings) ---
            page<MediaThemes>(transitions) { backStackEntry ->
                val route: MediaThemes = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    MediaThemesScreen(
                        mediaTitle = route.mediaTitle,
                        totalEpisodes = route.totalEpisodes,
                        coverUrl = route.coverUrl,
                        onBackClick = popBack
                    )
                }
            }

            // --- Character media grid ---
            page<CharacterMediaGrid>(transitions) { backStackEntry ->
                val grid: CharacterMediaGrid = backStackEntry.toRoute()
                CharacterMediaGridScreen(
                    characterId = grid.characterId,
                    characterName = grid.characterName,
                    onBackClick = popBack,
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, com.anisync.android.presentation.util.TransitionKeys.CHARACTER_GRID))
                    },
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this
                )
            }

            // --- Forum category browse ---
            page<ForumCategoryBrowse>(transitions) { backStackEntry ->
                val route: ForumCategoryBrowse = backStackEntry.toRoute()
                ForumCategoryScreen(
                    categoryId = route.categoryId,
                    categoryName = route.categoryName,
                    onBackClick = popBack,
                    onThreadClick = { threadId, threadTitle ->
                        navController.navigate(
                            ForumThreadDetail(threadId, threadTitle, from = Morphs.take(Morphs.THREAD, threadId))
                        )
                    },
                    onThreadCommentClick = { threadId, commentId ->
                        navController.navigate(
                            ForumThreadDetail(threadId, "", commentId)
                        )
                    },
                    onUserClick = navigateToUserProfile
                )
            }

            // --- Forum thread detail ---
            page<ForumThreadDetail>(
                transitions = transitions,
                deepLinks = listOf(
                    navDeepLink<ForumThreadDetail>(basePath = "anisync://forum/thread"),
                    // AniList forum thread URLs (e.g., https://anilist.co/forum/thread/12345)
                    navDeepLink { uriPattern = "https://anilist.co/forum/thread/{threadId}" },
                    // AniList forum thread URLs with slug
                    navDeepLink { uriPattern = "https://anilist.co/forum/thread/{threadId}/{slug}" },
                    // Comment-anchored URLs
                    navDeepLink { uriPattern = "https://anilist.co/forum/thread/{threadId}/comment/{commentId}" },
                )
            ) { backStackEntry ->
                val route: ForumThreadDetail = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    ProfileColorThemeOverride(route.profileColor) {
                        ThreadDetailScreen(
                            threadId = route.threadId,
                            threadTitle = route.threadTitle,
                            targetCommentId = if (route.commentId != 0) route.commentId else null,
                            onBackClick = popBack,
                            onUserClick = navigateToUserProfile,
                            onEditThread = {
                                navController.navigate(
                                    EditThreadBody(it, route.coverColor, route.profileColor)
                                )
                            },
                            onTrailLabel = backStackEntry::recordTrailLabel,
                            morphKey = Morphs.pageKey(route.from, Morphs.THREAD, route.threadId)
                        )
                    }
                }
            }

            // --- Activity detail ---
            page<ActivityDetail>(
                transitions = transitions,
                deepLinks = listOf(
                    navDeepLink<ActivityDetail>(basePath = "anisync://activity"),
                    navDeepLink { uriPattern = "https://anilist.co/activity/{activityId}" },
                    navDeepLink { uriPattern = "https://anilist.co/activity/{activityId}/.*" }
                )
            ) { backStackEntry ->
                val route: ActivityDetail = backStackEntry.toRoute()
                ProfileColorThemeOverride(route.profileColor) {
                    ActivityDetailScreen(
                        activityId = route.activityId,
                        targetReplyId = if (route.targetReplyId != 0) route.targetReplyId else null,
                        onBackClick = popBack,
                        onUserClick = navigateToUserProfile,
                        onEditActivity = {
                            navController.navigate(EditActivity(it, profileColor = route.profileColor))
                        },
                        morphKey = Morphs.pageKey(route.from, Morphs.ACTIVITY, route.activityId)
                    )
                }
            }

            // --- Edit activity ---
            page<EditActivity>(transitions) { backStackEntry ->
                val route: EditActivity = backStackEntry.toRoute()
                ProfileColorThemeOverride(route.profileColor) {
                    EditActivityScreen(
                        onBackClick = popBack,
                        onSaved = { navController.popBackStack() }
                    )
                }
            }

            // --- Create status ---
            page<CreateStatus>(transitions) {
                CreateStatusScreen(
                    onBackClick = popBack,
                    onPosted = { navController.popBackStack() }
                )
            }

            // --- Notifications inbox ---
            page<Notifications>(
                transitions = transitions,
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://notifications" }
                )
            ) {
                NotificationsListDetail(
                    navController = navController,
                    onBackClick = popBack,
                    onSettingsClick = { navController.navigate(SettingsNotifications) },
                )
            }

            // --- Airing calendar ---
            page<Calendar>(
                transitions = transitions,
                deepLinks = listOf(
                    navDeepLink { uriPattern = "anisync://calendar" }
                )
            ) {
                CalendarScreen(
                    onBackClick = popBack,
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, TransitionKeys.CALENDAR))
                    }
                )
            }

            // --- Notes journal ---
            page<Notes>(transitions) {
                NotesJournalScreen(
                    onBackClick = popBack,
                    onMediaClick = { mediaId ->
                        navController.navigate(MediaDetails(mediaId, Morphs.NOTES))
                    }
                )
            }

            // --- Create thread ---
            page<CreateThread>(transitions) { backStackEntry ->
                val route: CreateThread = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    ForumThreadInputScreen(
                        onBackClick = popBack,
                        onThreadCreated = { navController.popBackStack() }
                    )
                }
            }

            // --- Edit thread body ---
            page<EditThreadBody>(transitions) { backStackEntry ->
                val route: EditThreadBody = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    ProfileColorThemeOverride(route.profileColor) {
                        EditThreadBodyScreen(
                            onBackClick = popBack,
                            onSaved = { navController.popBackStack() }
                        )
                    }
                }
            }

            // --- Forum media threads ---
            page<ForumMediaThreads>(transitions) { backStackEntry ->
                val route: ForumMediaThreads = backStackEntry.toRoute()
                MediaArtworkThemeOverride(route.coverColor) {
                    ForumMediaThreadsScreen(
                        mediaTitle = route.mediaTitle,
                        onBackClick = popBack,
                        onThreadClick = { threadId, threadTitle ->
                            navController.navigate(
                                ForumThreadDetail(
                                    threadId,
                                    threadTitle,
                                    coverColor = route.coverColor,
                                    from = Morphs.take(Morphs.THREAD, threadId)
                                )
                            )
                        },
                        onThreadCommentClick = { threadId, commentId ->
                            navController.navigate(
                                ForumThreadDetail(threadId, "", commentId, route.coverColor)
                            )
                        },
                        onUserClick = navigateToUserProfile,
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

            // --- Settings screens ---

            // Settings Hub
            page<Settings>(transitions) {
                SettingsListDetail(
                    navController = navController,
                    onBackClick = popBack
                )
            }

            // General settings
            page<SettingsGeneral>(transitions) {
                GeneralScreen(
                    onBackClick = popBack,
                    onNavigateToLanguage = { navController.navigate(SettingsLanguage) }
                )
            }

            // Look and Feel Settings
            page<SettingsLookAndFeel>(transitions) {
                LookAndFeelScreen(
                    onBackClick = popBack
                )
            }

            // App language picker
            page<SettingsLanguage>(transitions) {
                LanguageScreen(
                    onBackClick = popBack
                )
            }

            // AniList settings (account management + AniList account options)
            page<SettingsAniList>(transitions) {
                AniListSettingsScreen(
                    onLogout = {
                        navController.navigate(Login) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onBackClick = popBack
                )
            }

            // Notifications Settings
            page<SettingsNotifications>(transitions) {
                NotificationsScreen(
                    onBackClick = popBack
                )
            }

            page<SettingsRecaps>(transitions) {
                RecapsScreen(
                    onBackClick = popBack,
                    onOpenNotifications = { navController.navigate(SettingsNotifications) }
                )
            }

            // Storage Settings
            page<SettingsStorage>(transitions) {
                StorageScreen(
                    onBackClick = popBack
                )
            }

            // About Settings
            page<SettingsAbout>(transitions) {
                AboutScreen(
                    onBackClick = popBack,
                    onNavigateToOpenSourceLicenses = { navController.navigate(SettingsOpenSourceLicenses) },
                    onNavigateToAcknowledgments = { navController.navigate(SettingsAcknowledgments) },
                    onNavigateToLinks = { navController.navigate(SettingsLinks) },
                    onNavigateToSupport = { navController.navigate(SettingsSupport) }
                )
            }

            // Support AniSync
            page<SettingsSupport>(transitions) {
                SupportScreen(
                    onBackClick = popBack
                )
            }

            // Open Source Licenses
            page<SettingsOpenSourceLicenses>(transitions) {
                OpenSourceLicensesScreen(
                    onBackClick = popBack
                )
            }

            // Acknowledgments
            page<SettingsAcknowledgments>(transitions) {
                AcknowledgmentsScreen(
                    onBackClick = popBack
                )
            }

            // Updates Screen
            page<SettingsUpdates>(transitions) {
                UpdatesScreen(
                    onBackClick = popBack
                )
            }

            // Links Screen
            page<SettingsLinks>(transitions) {
                LinksScreen(
                    onBackClick = popBack
                )
            }

            // Developer Tools (debug builds only — route is only navigated to from debug UI)
            page<SettingsDeveloperTools>(transitions) {
                DeveloperToolsScreen(
                    onBackClick = popBack,
                    onFontPlaygroundClick = { navController.navigate(SettingsFontPlayground) },
                    onRecapBuilderClick = { navController.navigate(SettingsRecapBuilder) }
                )
            }

            // Font Playground (debug builds only — route is only navigated to from debug UI)
            page<SettingsFontPlayground>(transitions) {
                FontSettingsScreen(
                    onBackClick = popBack
                )
            }

            // Recap builder (Developer Tools)
            page<SettingsRecapBuilder>(transitions) {
                RecapBuilderScreen(
                    onBackClick = popBack,
                    onOpenStory = { navController.navigate(it) }
                )
            }

            // Media upload host config
            page<SettingsMediaUpload>(transitions) {
                MediaUploadSettingsScreen(
                    onBackClick = popBack
                )
            }
        }
        pushBack.Register()
        }
    }
}
