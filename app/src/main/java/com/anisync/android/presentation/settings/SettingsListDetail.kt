package com.anisync.android.presentation.settings

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.anisync.android.R
import com.anisync.android.presentation.navigation.AppTransitions
import com.anisync.android.presentation.navigation.DetailPanePlaceholder
import com.anisync.android.presentation.navigation.Login
import com.anisync.android.presentation.navigation.SettingsAbout
import com.anisync.android.presentation.navigation.SettingsAcknowledgments
import com.anisync.android.presentation.navigation.SettingsAniList
import com.anisync.android.presentation.navigation.SettingsDataUsage
import com.anisync.android.presentation.navigation.SettingsDeveloperTools
import com.anisync.android.presentation.navigation.SettingsFontPlayground
import com.anisync.android.presentation.navigation.SettingsGeneral
import com.anisync.android.presentation.navigation.SettingsLanguage
import com.anisync.android.presentation.navigation.SettingsLinks
import com.anisync.android.presentation.navigation.SettingsLookAndFeel
import com.anisync.android.presentation.navigation.SettingsMediaUpload
import com.anisync.android.presentation.navigation.SettingsNotifications
import com.anisync.android.presentation.navigation.SettingsOpenSourceLicenses
import com.anisync.android.presentation.navigation.SettingsRecapBuilder
import com.anisync.android.presentation.navigation.SettingsRecaps
import com.anisync.android.presentation.navigation.SettingsSentFollowRequests
import com.anisync.android.presentation.navigation.SettingsStorage
import com.anisync.android.presentation.navigation.SettingsSupport
import com.anisync.android.presentation.navigation.SettingsUpdates
import com.anisync.android.presentation.navigation.TwoPaneListDetailScaffold
import com.anisync.android.presentation.navigation.UserProfile
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalPaneIsRoot
import com.anisync.android.presentation.util.TwoPaneDefaults

/**
 * The Settings hub. Compact and medium widths push each subscreen full-screen, while expanded and
 * wider windows host categories in [TwoPaneListDetailScaffold] with Material 3 pane motion.
 */
@Composable
fun SettingsListDetail(
    navController: NavHostController,
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by rememberSaveable(stateSaver = SettingsCategorySaver) {
        mutableStateOf<SettingsCategory?>(null)
    }

    if (!LocalAdaptiveInfo.current.supportsTwoPane) {
        SettingsScreen(
            onCategorySelected = { navController.navigate(it.toPaneRoute()) },
            onBackClick = onBackClick,
            modifier = modifier,
        )
        return
    }

    TwoPaneListDetailScaffold(
        selected = selectedCategory,
        onSelectedChange = { selectedCategory = it },
        modifier = modifier,
        gutterPadding = TwoPaneDefaults.GutterPadding,
        placeholderPane = {
            DetailPanePlaceholder(
                icon = Icons.Outlined.Settings,
                text = stringResource(R.string.pane_placeholder_settings),
            )
        },
        listPane = { selected, onSelect ->
            SettingsScreen(
                onCategorySelected = onSelect,
                onBackClick = onBackClick,
                selectedCategory = selected,
            )
        },
        detailPane = { category, onClose ->
            SettingsDetailPane(category = category, navController = navController, onClose = onClose)
        },
    )
}

/** A Settings category that opens its own subscreen in the detail pane. */
enum class SettingsCategory {
    General,
    LookAndFeel,
    AniList,
    Notifications,
    Recaps,
    Storage,
    DataUsage,
    MediaUpload,
    Updates,
    Support,
    About,
    DeveloperTools,
}

private fun SettingsCategory.toPaneRoute(): Any = when (this) {
    SettingsCategory.General -> SettingsGeneral
    SettingsCategory.LookAndFeel -> SettingsLookAndFeel
    SettingsCategory.AniList -> SettingsAniList
    SettingsCategory.Notifications -> SettingsNotifications
    SettingsCategory.Recaps -> SettingsRecaps
    SettingsCategory.Storage -> SettingsStorage
    SettingsCategory.DataUsage -> SettingsDataUsage
    SettingsCategory.MediaUpload -> SettingsMediaUpload
    SettingsCategory.Updates -> SettingsUpdates
    SettingsCategory.Support -> SettingsSupport
    SettingsCategory.About -> SettingsAbout
    SettingsCategory.DeveloperTools -> SettingsDeveloperTools
}

private val SettingsCategorySaver = Saver<SettingsCategory?, String>(
    save = { it?.name ?: "" },
    restore = { if (it.isEmpty()) null else SettingsCategory.valueOf(it) },
)

@Composable
private fun SettingsDetailPane(
    category: SettingsCategory,
    navController: NavHostController,
    onClose: () -> Unit,
) {
    val paneNav = rememberNavController()
    val popOrClose: () -> Unit = { if (!paneNav.popBackStack()) onClose() }

    val currentPaneEntry by paneNav.currentBackStackEntryAsState()
    val paneIsRoot = currentPaneEntry == null || paneNav.previousBackStackEntry == null

    BackHandler(enabled = true) { popOrClose() }

    var isFirstSelection by remember { mutableStateOf(true) }
    LaunchedEffect(category) {
        if (isFirstSelection) {
            isFirstSelection = false
        } else {
            paneNav.navigate(category.toPaneRoute()) { popUpTo(0) { inclusive = true } }
        }
    }

    val motionScheme = MaterialTheme.motionScheme
    val transitions = remember(motionScheme, paneNav) {
        AppTransitions(motionScheme, currentEntryId = { paneNav.currentBackStackEntry?.id })
    }

    CompositionLocalProvider(LocalPaneIsRoot provides paneIsRoot) {
        NavHost(
            navController = paneNav,
            startDestination = remember { category.toPaneRoute() },
            enterTransition = {
                with(transitions) {
                    if (paneNav.previousBackStackEntry == null) peerEnter() else enter()
                }
            },
            exitTransition = {
                with(transitions) {
                    if (paneNav.previousBackStackEntry == null) peerExit() else exit()
                }
            },
            popEnterTransition = { with(transitions) { popEnter() } },
            popExitTransition = { with(transitions) { popExit() } },
        ) {
            composable<SettingsGeneral> {
                GeneralScreen(
                    onBackClick = popOrClose,
                    onNavigateToLanguage = { paneNav.navigate(SettingsLanguage) },
                )
            }
            composable<SettingsLookAndFeel> {
                LookAndFeelScreen(
                    onBackClick = popOrClose,
                )
            }
            composable<SettingsLanguage> { LanguageScreen(onBackClick = popOrClose) }
            composable<SettingsAniList> {
                AniListSettingsScreen(
                    onLogout = { navController.navigate(Login) { popUpTo(0) { inclusive = true } } },
                    onBackClick = popOrClose,
                    onOpenSentFollowRequests = { paneNav.navigate(SettingsSentFollowRequests) },
                )
            }
            composable<SettingsSentFollowRequests> {
                SentFollowRequestsScreen(
                    onBackClick = popOrClose,
                    onUserClick = { name -> navController.navigate(UserProfile(name)) },
                )
            }
            composable<SettingsNotifications> { NotificationsScreen(onBackClick = popOrClose) }
            composable<SettingsRecaps> {
                RecapsScreen(onBackClick = popOrClose, onOpenNotifications = { paneNav.navigate(SettingsNotifications) })
            }
            composable<SettingsStorage> { StorageScreen(onBackClick = popOrClose) }
            composable<SettingsDataUsage> { DataUsageScreen(onBackClick = popOrClose) }
            composable<SettingsMediaUpload> { MediaUploadSettingsScreen(onBackClick = popOrClose) }
            composable<SettingsUpdates> { UpdatesScreen(onBackClick = popOrClose) }
            composable<SettingsSupport> { SupportScreen(onBackClick = popOrClose) }
            composable<SettingsAbout> {
                AboutScreen(
                    onBackClick = popOrClose,
                    onNavigateToOpenSourceLicenses = { paneNav.navigate(SettingsOpenSourceLicenses) },
                    onNavigateToAcknowledgments = { paneNav.navigate(SettingsAcknowledgments) },
                    onNavigateToLinks = { paneNav.navigate(SettingsLinks) },
                    onNavigateToSupport = { paneNav.navigate(SettingsSupport) },
                )
            }
            composable<SettingsOpenSourceLicenses> { OpenSourceLicensesScreen(onBackClick = popOrClose) }
            composable<SettingsAcknowledgments> { AcknowledgmentsScreen(onBackClick = popOrClose) }
            composable<SettingsLinks> { LinksScreen(onBackClick = popOrClose) }
            composable<SettingsDeveloperTools> {
                DeveloperToolsScreen(
                    onBackClick = popOrClose,
                    onFontPlaygroundClick = { paneNav.navigate(SettingsFontPlayground) },
                    onRecapBuilderClick = { paneNav.navigate(SettingsRecapBuilder) },
                )
            }
            composable<SettingsFontPlayground> { FontSettingsScreen(onBackClick = popOrClose) }
            composable<SettingsRecapBuilder> {
                RecapBuilderScreen(onBackClick = popOrClose, onOpenStory = { navController.navigate(it) })
            }
        }
    }
}
