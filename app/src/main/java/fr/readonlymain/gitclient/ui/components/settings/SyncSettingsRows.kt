package fr.readonlymain.gitclient.ui.components.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.FetchInterval
import fr.readonlymain.gitclient.data.model.SyncSettings
import fr.readonlymain.gitclient.ui.components.segmentShape

/** The two first rows of the synchronization group, which [count] rows make up. */
@Composable
internal fun SyncSettingsRows(settings: SyncSettings, onChange: (SyncSettings) -> Unit, count: Int) {
    SwitchRow(
        stringResource(R.string.sync_on_open),
        stringResource(R.string.sync_explanation),
        settings.fetchOnOpen,
        { onChange(settings.copy(fetchOnOpen = it)) },
        segmentShape(0, count),
        Modifier.toggleable(settings.fetchOnOpen, role = Role.Switch) { onChange(settings.copy(fetchOnOpen = it)) }
    )

    var expanded by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
    Surface(shape = segmentShape(1, count), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            SettingsRow(
                stringResource(R.string.sync_periodic),
                segmentShape(1, count),
                Modifier.clickable(role = Role.Button) { expanded = !expanded }
                    .semantics { stateDescription = state },
                stringResource(settings.interval.label),
                trailing = {
                    Icon(
                        painterResource(
                            if (expanded) R.drawable.ic_filled_keyboard_arrow_up
                            else R.drawable.ic_filled_keyboard_arrow_down
                        ),
                        contentDescription = null
                    )
                }
            )
            if (expanded) {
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
                    SwitchRow(
                        stringResource(R.string.sync_unmetered),
                        stringResource(R.string.sync_battery),
                        settings.unmeteredOnly,
                        { onChange(settings.copy(unmeteredOnly = it)) },
                        segmentShape(1, count),
                        Modifier.toggleable(settings.unmeteredOnly, role = Role.Switch) {
                            onChange(settings.copy(unmeteredOnly = it))
                        }
                    )
                }
            }
        }
    }
}

private val FetchInterval.label: Int
    get() = when (this) {
        FetchInterval.OFF -> R.string.sync_off
        FetchInterval.HOURLY -> R.string.sync_hourly
        FetchInterval.SIX_HOURS -> R.string.sync_six_hours
        FetchInterval.DAILY -> R.string.sync_daily
    }
