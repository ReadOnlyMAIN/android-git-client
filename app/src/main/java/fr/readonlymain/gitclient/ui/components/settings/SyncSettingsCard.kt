package fr.readonlymain.gitclient.ui.components.settings

import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.FetchInterval
import fr.readonlymain.gitclient.data.model.SyncSettings

@Composable
fun SyncSettingsCard(settings: SyncSettings, onChange: (SyncSettings) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright)
    ) {
        SwitchItem(R.string.sync_on_open, R.string.sync_explanation, settings.fetchOnOpen) {
            onChange(settings.copy(fetchOnOpen = it))
        }
        Text(
            stringResource(R.string.sync_periodic),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp)
        )
        Column(Modifier.selectableGroup()) {
            FetchInterval.entries.forEach { interval ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(settings.interval == interval, role = Role.RadioButton) {
                            onChange(settings.copy(interval = interval))
                        }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = spacedBy(12.dp)
                ) {
                    RadioButton(selected = settings.interval == interval, onClick = null)
                    Text(stringResource(interval.label))
                }
            }
        }
        if (settings.interval != FetchInterval.OFF) {
            SwitchItem(R.string.sync_unmetered, R.string.sync_battery, settings.unmeteredOnly) {
                onChange(settings.copy(unmeteredOnly = it))
            }
        }
    }
}

@Composable
private fun SwitchItem(title: Int, explanation: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.toggleable(value = checked, onValueChange = onChange, role = Role.Switch),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        supportingContent = { Text(stringResource(explanation), style = MaterialTheme.typography.bodySmall) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) }
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
    }
}

private val FetchInterval.label: Int
    get() = when (this) {
        FetchInterval.OFF -> R.string.sync_off
        FetchInterval.HOURLY -> R.string.sync_hourly
        FetchInterval.SIX_HOURS -> R.string.sync_six_hours
        FetchInterval.DAILY -> R.string.sync_daily
    }
