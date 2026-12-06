package com.anisync.android.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.data.network.LedgerEntry
import com.anisync.android.data.network.LedgerState
import com.anisync.android.data.network.RequestOutcome
import com.anisync.android.data.network.SourceTotals
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val RECENT_SHOWN = 50

/**
 * What the app has asked AniList for, who asked and what it cost, from [LedgerState].
 *
 * Debug readout only. It sits under the request budget card because the two answer the same
 * question from either end: the budget says how much is left, this says where it went.
 */
@Composable
internal fun RequestLedgerCard(
    state: LedgerState,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.dev_ledger_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
            Spacer(modifier = Modifier.height(12.dp))

            RateLimitReadout(
                (state.today?.units ?: 0).toString(),
                R.string.dev_ledger_units_today,
            )
            RateLimitReadout(state.totalUnits.toString(), R.string.dev_ledger_units_session)
            RateLimitReadout(state.unexplainedUnits.toString(), R.string.dev_ledger_unexplained)

            Spacer(modifier = Modifier.height(16.dp))
            SourceTable(state.bySource)

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                stringResource(R.string.dev_ledger_recent, RECENT_SHOWN),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (state.recent.isEmpty()) {
                Text(
                    stringResource(R.string.dev_ledger_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val formatter = remember {
                    DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
                }
                state.recent.take(RECENT_SHOWN).forEach { entry ->
                    RecentRow(entry, formatter)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.dev_ledger_clear))
            }
        }
    }
}

@Composable
private fun SourceTable(rows: List<SourceTotals>) {
    Text(
        stringResource(R.string.dev_ledger_by_source),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(8.dp))
    if (rows.isEmpty()) {
        Text(
            stringResource(R.string.dev_ledger_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.weight(1f))
        ColumnLabel(R.string.dev_ledger_col_requests)
        ColumnLabel(R.string.dev_ledger_col_units)
        ColumnLabel(R.string.dev_ledger_col_repeats)
    }
    rows.forEach { row ->
        Column(modifier = Modifier.padding(vertical = 2.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    row.source,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ColumnValue(row.requests)
                ColumnValue(row.units)
                ColumnValue(row.repeatUnits)
            }
            if (row.rateLimited > 0 || row.deferred > 0) {
                Text(
                    stringResource(R.string.dev_ledger_source_flags, row.rateLimited, row.deferred),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ColumnLabel(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.End,
        modifier = Modifier.width(52.dp)
    )
}

@Composable
private fun ColumnValue(value: Int) {
    Text(
        value.toString(),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.End,
        modifier = Modifier.width(52.dp)
    )
}

@Composable
private fun RecentRow(entry: LedgerEntry, formatter: DateTimeFormatter) {
    val ok = entry.outcome == RequestOutcome.Ok
    Column(modifier = Modifier.padding(vertical = 3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                entry.operation,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(R.string.dev_ledger_entry_cost, entry.units, entry.outcome.name),
                style = MaterialTheme.typography.bodyMedium,
                color = if (ok) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }
        Text(
            stringResource(
                R.string.dev_ledger_entry_detail,
                formatter.format(Instant.ofEpochMilli(entry.atMs)),
                entry.source,
                entry.priority.name,
                entry.waitedMs,
                entry.remaining?.toString() ?: "-",
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
