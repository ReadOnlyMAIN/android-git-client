package fr.readonlymain.gitclient.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.MergeMethod
import fr.readonlymain.gitclient.data.model.SyncSettings
import fr.readonlymain.gitclient.ui.components.ScreenTitle
import fr.readonlymain.gitclient.ui.components.SectionTitle
import fr.readonlymain.gitclient.ui.components.segmentShape
import fr.readonlymain.gitclient.ui.components.settings.ChoiceButtons
import fr.readonlymain.gitclient.ui.components.settings.CredentialsSheet
import fr.readonlymain.gitclient.ui.components.settings.GitConfigDialog
import fr.readonlymain.gitclient.ui.components.settings.SettingsRow
import fr.readonlymain.gitclient.ui.components.settings.SwitchRow
import fr.readonlymain.gitclient.ui.components.settings.SyncSettingsRows
import fr.readonlymain.gitclient.ui.theme.ThemeMode
import fr.readonlymain.gitclient.ui.viewmodel.CredentialDraft
import fr.readonlymain.gitclient.ui.viewmodel.SettingsUiState

/** [sshRow] draws the row of the SSH keys, which have their own view model. */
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
    onMergeMethodChange: (MergeMethod) -> Unit = {},
    isCompact: Boolean = true,
    sshRow: @Composable (Shape) -> Unit = {}
) {
    var showCredentials by rememberSaveable { mutableStateOf(false) }
    var showGitConfigDialog by rememberSaveable { mutableStateOf(false) }

    val appearance = @Composable {
        Section(stringResource(R.string.settings_appearance)) {
            ChoiceButtons(
                title = stringResource(R.string.settings_theme),
                options = listOf(
                    ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                    ThemeMode.LIGHT to stringResource(R.string.theme_light),
                    ThemeMode.DARK to stringResource(R.string.theme_dark)
                ),
                selectedOption = themeMode,
                onSelect = onThemeChange,
                shape = segmentShape(0, 2)
            )
            SwitchRow(
                stringResource(R.string.compact_graph),
                stringResource(R.string.compact_graph_explanation),
                state.compactGraph,
                onCompactGraphChange,
                segmentShape(1, 2),
                Modifier.toggleable(state.compactGraph, role = Role.Switch, onValueChange = onCompactGraphChange)
            )
        }
    }
    val identity = @Composable {
        Section(stringResource(R.string.settings_git_configuration)) {
            val name = state.gitConfig.name
            SettingsRow(
                name.ifBlank { stringResource(R.string.settings_no_configuration) },
                segmentShape(0, 3),
                Modifier.clickable(role = Role.Button) { showGitConfigDialog = true },
                stringResource(if (name.isBlank()) R.string.identity_needed else R.string.identity_used),
                leading = {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            Text(name.take(1).uppercase().ifEmpty { "?" }, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            )
            sshRow(segmentShape(1, 3))
            val hosts = state.credentials.map { it.providerUrl.removePrefix("https://").substringBefore('/') }
            SettingsRow(
                stringResource(R.string.settings_credentials),
                segmentShape(2, 3),
                Modifier.clickable(role = Role.Button) { showCredentials = true },
                listOfNotNull(
                    if (state.credentials.isEmpty()) stringResource(R.string.no_accounts)
                    else pluralStringResource(R.plurals.accounts_count, state.credentials.size, state.credentials.size),
                    hosts.distinct().joinToString().ifEmpty { null }
                ).joinToString(" · "),
                leading = { Icon(painterResource(R.drawable.ic_outlined_cloud), null) }
            )
        }
    }
    val merge = @Composable {
        Section(stringResource(R.string.settings_merge)) {
            ChoiceButtons(
                title = stringResource(R.string.default_method),
                options = listOf(
                    MergeMethod.MERGE_COMMIT to stringResource(R.string.merge_commit),
                    MergeMethod.SQUASH to stringResource(R.string.squash),
                    MergeMethod.FAST_FORWARD to stringResource(R.string.fast_forward)
                ),
                selectedOption = state.mergeMethod,
                onSelect = onMergeMethodChange,
                shape = segmentShape(0, 1),
                explanation = stringResource(
                    when (state.mergeMethod) {
                        MergeMethod.MERGE_COMMIT -> R.string.merge_commit_always_explanation
                        MergeMethod.SQUASH -> R.string.merge_squash_explanation
                        else -> R.string.merge_fast_forward_explanation
                    }
                )
            )
        }
    }
    val synchronization = @Composable {
        Section(stringResource(R.string.settings_privacy)) {
            SyncSettingsRows(state.sync, onSyncChange, count = 3)
            val showAvatars = state.showAvatars != false
            SwitchRow(
                stringResource(R.string.avatars_download),
                stringResource(R.string.avatars_explanation),
                showAvatars,
                onShowAvatarsChange,
                segmentShape(2, 3),
                Modifier.toggleable(showAvatars, role = Role.Switch, onValueChange = onShowAvatarsChange)
            )
        }
    }

    val content = @Composable {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val twoColumns = !isCompact && maxWidth > maxHeight
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = if (twoColumns) 1040.dp else 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = spacedBy(16.dp)
            ) {
                ScreenTitle(stringResource(R.string.destination_settings))
                if (twoColumns) {
                    Row(horizontalArrangement = spacedBy(24.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = spacedBy(16.dp)) {
                            appearance()
                            synchronization()
                        }
                        Column(Modifier.weight(1f), verticalArrangement = spacedBy(16.dp)) {
                            identity()
                            merge()
                        }
                    }
                } else {
                    appearance()
                    identity()
                    merge()
                    synchronization()
                }
            }
        }
    }

    if (isCompact) {
        content()
    } else {
        Surface(
            Modifier.fillMaxSize().padding(top = 12.dp, end = 12.dp, bottom = 12.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) { content() }
    }

    if (showCredentials) {
        CredentialsSheet(
            credentials = state.credentials,
            onSave = onSaveCredential,
            onDelete = onDeleteCredential,
            onDismiss = { showCredentials = false }
        )
    }

    if (showGitConfigDialog) {
        GitConfigDialog(
            previousConfig = state.gitConfig,
            onDismiss = { showGitConfigDialog = false },
            onConfirm = { name, email ->
                onSaveGitConfig(name, email) { showGitConfigDialog = false }
            }
        )
    }
}

/** A titled group of rows. */
@Composable
private fun Section(title: String, rows: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionTitle(title, Modifier.padding(bottom = 8.dp))
        Column(verticalArrangement = spacedBy(2.dp)) { rows() }
    }
}
