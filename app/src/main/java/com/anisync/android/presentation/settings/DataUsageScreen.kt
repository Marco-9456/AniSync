package com.anisync.android.presentation.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DataSaverOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.R
import com.anisync.android.data.WhatsNewItem
import com.anisync.android.domain.NotificationIntervals
import com.anisync.android.domain.RefreshMode
import com.anisync.android.presentation.components.LocalWhatsNew
import com.anisync.android.presentation.settings.components.InfoNotice
import com.anisync.android.presentation.settings.components.NotificationPermissionBanner
import com.anisync.android.presentation.settings.components.SettingsPickerSheet
import com.anisync.android.presentation.util.pluralStringResourceOrDefault
import com.anisync.android.presentation.util.rememberCopyToClipboard

/**
 * Data usage: how eagerly the app refreshes, how often it checks for notifications, whether the
 * widgets keep their data current, whether a link to a user is looked up, and what that has cost
 * AniList's limit this minute.
 */
@Composable
fun DataUsageScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DataUsageViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val budget by viewModel.budget.collectAsStateWithLifecycle()
    val onAction = viewModel::onAction
    val whatsNewStore = LocalWhatsNew.current
    val copyToClipboard = rememberCopyToClipboard()
    val reportClipLabel = stringResource(R.string.clip_label_usage_report)
    LaunchedEffect(Unit) { whatsNewStore.markSeen(WhatsNewItem.SETTINGS_DATA_USAGE) }
    // Back from the system's notification settings the answer may differ from the one on screen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onAction(DataUsageAction.Resumed) }

    var showCheckSheet by rememberSaveable { mutableStateOf(false) }
    var pendingMinutes by rememberSaveable { mutableIntStateOf(NotificationIntervals.DEFAULT) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            onAction(DataUsageAction.SetNotificationMinutes(pendingMinutes))
            onAction(DataUsageAction.SetNotificationsEnabled(true))
        }
    }

    if (showCheckSheet) {
        SettingsPickerSheet<Int?>(
            title = stringResource(R.string.data_usage_check_title),
            items = listOf(null) + NotificationIntervals.CHOICES,
            selected = uiState.checkMinutes,
            itemLabel = { checkLabel(it) },
            onSelect = { minutes ->
                showCheckSheet = false
                when {
                    minutes == null -> onAction(DataUsageAction.SetNotificationsEnabled(false))
                    uiState.checkMinutes != null -> onAction(DataUsageAction.SetNotificationMinutes(minutes))
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                        pendingMinutes = minutes
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }

                    else -> {
                        onAction(DataUsageAction.SetNotificationMinutes(minutes))
                        onAction(DataUsageAction.SetNotificationsEnabled(true))
                    }
                }
            },
            onDismiss = { showCheckSheet = false },
        )
    }

    SettingsScreenScaffold(
        title = stringResource(R.string.settings_data_usage),
        onBackClick = onBackClick,
        modifier = modifier,
    ) {
        SettingsSectionLabel(stringResource(R.string.data_usage_section_refresh))
        SettingsGroup(modifier = Modifier.selectableGroup()) {
            RefreshMode.entries.forEach { mode ->
                RadioSettingsItem(
                    title = stringResource(mode.title()),
                    subtitle = stringResource(mode.description()),
                    icon = mode.icon(),
                    selected = uiState.refreshMode == mode,
                    onClick = { onAction(DataUsageAction.SetRefreshMode(mode)) },
                )
            }
        }
        if (uiState.androidDataSaver && uiState.refreshMode == RefreshMode.Automatic) {
            InfoNotice(text = stringResource(R.string.data_usage_android_saver))
        }

        Spacer(Modifier.height(8.dp))
        SettingsSectionLabel(stringResource(R.string.data_usage_section_notifications))
        SettingsGroup {
            SelectionSettingsItem(
                icon = Icons.Outlined.NotificationsActive,
                title = stringResource(R.string.data_usage_check_title),
                currentValue = checkLabel(uiState.checkMinutes),
                onClick = { showCheckSheet = true },
            )
        }
        NotificationPermissionBanner(visible = uiState.notificationsBlocked)
        Text(
            text = stringResource(R.string.data_usage_check_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Spacer(Modifier.height(8.dp))
        SettingsSectionLabel(stringResource(R.string.data_usage_section_widgets))
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Outlined.Widgets,
                title = stringResource(R.string.data_usage_widgets_title),
                subtitle = stringResource(R.string.data_usage_widgets_desc),
                checked = uiState.widgetsUpdateInBackground,
                onCheckedChange = { onAction(DataUsageAction.SetWidgetsUpdate(it)) },
            )
        }

        Spacer(Modifier.height(8.dp))
        SettingsSectionLabel(stringResource(R.string.data_usage_section_links))
        SettingsGroup {
            SwitchSettingsItem(
                icon = Icons.Outlined.AccountCircle,
                title = stringResource(R.string.data_usage_links_users_title),
                subtitle = stringResource(R.string.data_usage_links_users_desc),
                checked = uiState.userLinkPreviews,
                onCheckedChange = { onAction(DataUsageAction.SetUserLinkPreviews(it)) },
            )
        }

        Spacer(Modifier.height(8.dp))
        SettingsSectionLabel(stringResource(R.string.data_usage_section_requests))
        RequestBudgetCard(budget)
        SettingsGroup {
            SettingsItem(
                title = stringResource(R.string.data_usage_report_title),
                subtitle = stringResource(R.string.data_usage_report_desc),
                icon = Icons.Outlined.ContentCopy,
                onClick = { copyToClipboard(reportClipLabel, viewModel.usageReport()) },
            )
        }
    }
}

@Composable
private fun RequestBudgetCard(budget: RequestBudget, modifier: Modifier = Modifier) {
    SettingsGroup(modifier = modifier) {
        // One node for the card, so a screen reader reads the figure with what it is a figure of.
        SettingsBlock(modifier = Modifier.semantics(mergeDescendants = true) {}) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = budget.used.toString(),
                    fontSize = 40.sp,
                    color = if (budget.blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = pluralStringResourceOrDefault(R.plurals.data_usage_budget_limit, budget.limit, budget.limit),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            LinearProgressIndicator(
                progress = { budget.used.toFloat() / budget.limit },
                color = if (budget.blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = when {
                    budget.blocked -> pluralStringResourceOrDefault(
                        R.plurals.data_usage_budget_blocked, budget.blockedForMs.inSeconds(), budget.blockedForMs.inSeconds(),
                    )
                    budget.resetsInMs > 0 -> pluralStringResourceOrDefault(
                        R.plurals.data_usage_budget_resets, budget.resetsInMs.inSeconds(), budget.resetsInMs.inSeconds(),
                    )
                    else -> stringResource(R.string.data_usage_budget_idle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (budget.apiPaused) {
                Text(
                    text = stringResource(R.string.data_usage_budget_paused),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            BudgetRow(stringResource(R.string.data_usage_budget_today), budget.unitsToday.toString())
            BudgetRow(stringResource(R.string.data_usage_budget_blocks), budget.blockedToday.toString())
            if (budget.sharedShown) {
                Text(
                    text = stringResource(R.string.data_usage_budget_shared, budget.sharedUnits),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.data_usage_budget_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BudgetRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun Long.inSeconds(): Int = ((this + 999) / 1000).toInt()

@Composable
private fun checkLabel(minutes: Int?): String = stringResource(
    when (minutes) {
        null -> R.string.data_usage_check_off
        30 -> R.string.data_usage_check_30
        60 -> R.string.data_usage_check_60
        180 -> R.string.data_usage_check_180
        else -> R.string.data_usage_check_15
    }
)

private fun RefreshMode.title(): Int = when (this) {
    RefreshMode.Automatic -> R.string.data_usage_refresh_automatic
    RefreshMode.DataSaver -> R.string.data_usage_refresh_saver
    RefreshMode.Manual -> R.string.data_usage_refresh_manual
}

private fun RefreshMode.description(): Int = when (this) {
    RefreshMode.Automatic -> R.string.data_usage_refresh_automatic_desc
    RefreshMode.DataSaver -> R.string.data_usage_refresh_saver_desc
    RefreshMode.Manual -> R.string.data_usage_refresh_manual_desc
}

private fun RefreshMode.icon() = when (this) {
    RefreshMode.Automatic -> Icons.Outlined.Autorenew
    RefreshMode.DataSaver -> Icons.Outlined.DataSaverOn
    RefreshMode.Manual -> Icons.Outlined.TouchApp
}
