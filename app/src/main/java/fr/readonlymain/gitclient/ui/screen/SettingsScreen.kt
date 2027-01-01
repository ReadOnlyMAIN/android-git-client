package fr.readonlymain.gitclient.ui.screen

import androidx.compose.foundation.clickable
import fr.readonlymain.gitclient.data.model.SyncSettings
import fr.readonlymain.gitclient.ui.components.settings.SyncSettingsCard
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.ui.viewmodel.CredentialSummary
import fr.readonlymain.gitclient.ui.viewmodel.CredentialDraft
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.ui.components.settings.CredentialListItem
import fr.readonlymain.gitclient.ui.components.settings.GitConfigDialog
import fr.readonlymain.gitclient.ui.components.settings.GitCredentialDialog
import fr.readonlymain.gitclient.ui.theme.ThemeMode
import fr.readonlymain.gitclient.ui.viewmodel.SettingsUiState

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    state: SettingsUiState,
    onSaveCredential: (CredentialDraft, () -> Unit) -> Unit,
    onDeleteCredential: (String) -> Unit,
    onSaveGitConfig: (String, String, () -> Unit) -> Unit,
    onShowAvatarsChange: (Boolean) -> Unit = {},
    onCompactGraphChange: (Boolean) -> Unit = {},
    onSyncChange: (SyncSettings) -> Unit = {},
    sshSection: @Composable () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    val credentials = state.credentials
    val gitConfig = state.gitConfig

    val cardsContainerColor = MaterialTheme.colorScheme.surfaceBright

    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var editedCredential by remember { mutableStateOf<CredentialSummary?>(null) }
    var showGitConfigDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .verticalScroll(scrollState)
            .fillMaxSize()
    ) {
        Text(
            text = stringResource(R.string.settings_theme),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = cardsContainerColor
            )
        ) {
            Column {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    ListItem(
                        modifier = Modifier
                            .selectable(
                                selected = (themeMode == mode),
                                onClick = { onThemeChange(mode) },
                                role = Role.RadioButton
                            ),
                        colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent
                        ),
                        leadingContent = {
                            RadioButton(
                                selected = (themeMode == mode),
                                onClick = null
                            )
                        }
                    ) {
                            Text(
                                text = when (mode) {
                                    ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                                    ThemeMode.DARK -> stringResource(R.string.theme_dark)
                                    ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    if (index < ThemeMode.entries.size - 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = cardsContainerColor)
        ) {
            ListItem(
                modifier = Modifier.toggleable(
                    value = state.compactGraph,
                    onValueChange = onCompactGraphChange,
                    role = Role.Switch
                ),
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                supportingContent = {
                    Text(stringResource(R.string.compact_graph_explanation), style = MaterialTheme.typography.bodySmall)
                },
                trailingContent = { Switch(checked = state.compactGraph, onCheckedChange = null) }
            ) {
                Text(stringResource(R.string.compact_graph), style = MaterialTheme.typography.bodyLarge)
            }
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.settings_privacy),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = cardsContainerColor
            )
        ) {
            val showAvatars = state.showAvatars != false
            ListItem(
                modifier = Modifier.toggleable(
                    value = showAvatars,
                    onValueChange = onShowAvatarsChange,
                    role = Role.Switch
                ),
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                supportingContent = {
                    Text(
                        stringResource(R.string.avatars_explanation),
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                trailingContent = { Switch(checked = showAvatars, onCheckedChange = null) }
            ) {
                Text(stringResource(R.string.avatars_download), style = MaterialTheme.typography.bodyLarge)
            }
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.sync_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
        )

        SyncSettingsCard(state.sync, onSyncChange)

        Spacer(Modifier.height(24.dp))

        sshSection()

        Spacer(Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.settings_git_configuration),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = cardsContainerColor
            )
        ) {
            Column {
                ListItem(
                    modifier = Modifier.clickable(
                        onClick = { showGitConfigDialog = true },
                        role = Role.Button
                    ),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    supportingContent = {
                        Text(
                            gitConfig.email,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                ) {
                        Text(
                            when {
                                gitConfig.name.isNotBlank() -> gitConfig.name
                                else -> stringResource(R.string.settings_no_configuration)
                            }
                        )
                    }
            }
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.settings_credentials),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = cardsContainerColor
            )
        ) {
            Column {
                credentials.forEach { credential ->
                    CredentialListItem(
                        username = credential.username,
                        accountName = credential.accountName,
                        providerUrl = credential.providerUrl,
                        onEdit = { editedCredential = credential },
                        onDelete = {
                            onDeleteCredential(credential.id)
                        }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                ListItem(
                    modifier = Modifier.clickable(
                        onClick = { showAddDialog = true },
                        role = Role.Button
                    ),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_filled_add),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                ) {
                        Text(
                            stringResource(R.string.settings_add_credential),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
            }
        }
    }

    if (showAddDialog) {
        GitCredentialDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { draft -> onSaveCredential(draft) { showAddDialog = false } }
        )
    }

    editedCredential?.let { credential ->
        GitCredentialDialog(
            edited = credential,
            onDismiss = { editedCredential = null },
            onConfirm = { draft -> onSaveCredential(draft) { editedCredential = null } }
        )
    }

    if (showGitConfigDialog) {
        GitConfigDialog(
            previousConfig = gitConfig,
            onDismiss = { showGitConfigDialog = false },
            onConfirm = { name, email ->
                onSaveGitConfig(name, email) { showGitConfigDialog = false }
            }
        )
    }
}
