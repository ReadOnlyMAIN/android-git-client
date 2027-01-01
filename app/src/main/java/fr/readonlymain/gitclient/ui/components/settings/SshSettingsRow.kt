package fr.readonlymain.gitclient.ui.components.settings

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.HostKey
import fr.readonlymain.gitclient.ui.components.AppSheet
import fr.readonlymain.gitclient.ui.components.ObserveUiEvents
import fr.readonlymain.gitclient.ui.components.SectionTitle
import fr.readonlymain.gitclient.ui.components.SheetButton
import fr.readonlymain.gitclient.ui.components.segmentShape
import fr.readonlymain.gitclient.ui.viewmodel.SshKeySummary
import fr.readonlymain.gitclient.ui.viewmodel.SshViewModel
import kotlinx.coroutines.launch

/** The row of the settings that opens the SSH keys and trusted servers. */
@Composable
fun SshSettingsRow(shape: Shape, snackbarHostState: SnackbarHostState, viewModel: SshViewModel = hiltViewModel()) {
    val keys by viewModel.keys.collectAsStateWithLifecycle()
    val hosts by viewModel.hosts.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var created by remember { mutableStateOf<SshKeySummary?>(null) }
    var deleted by remember { mutableStateOf<SshKeySummary?>(null) }
    fun copy(publicKey: String) {
        scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("ssh_public_key", publicKey))) }
    }

    ObserveUiEvents(viewModel.uiEvent, snackbarHostState)

    SettingsRow(
        stringResource(R.string.ssh_keys),
        shape,
        Modifier.clickable(role = Role.Button) { open = true },
        if (keys.isEmpty()) stringResource(R.string.no_keys)
        else pluralStringResource(R.plurals.keys_count, keys.size, keys.size),
        leading = { Icon(painterResource(R.drawable.ic_outlined_computer), null) }
    )

    if (open && !adding) {
        AppSheet(
            title = stringResource(R.string.ssh_keys),
            isList = true,
            onDismiss = { open = false },
            footer = {
                SheetButton(
                    stringResource(R.string.ssh_add_key),
                    onClick = { adding = true },
                    icon = R.drawable.ic_filled_add
                )
            }
        ) {
            if (keys.isNotEmpty()) {
                SectionTitle(stringResource(R.string.keys))
                Column(verticalArrangement = spacedBy(2.dp)) {
                    keys.forEachIndexed { index, key ->
                        SettingsRow(
                            key.name,
                            segmentShape(index, keys.size),
                            subtitle = key.host,
                            leading = { Icon(painterResource(R.drawable.ic_outlined_computer), null) },
                            trailing = {
                                IconButton(onClick = { copy(key.publicKey) }) {
                                    Icon(
                                        painterResource(R.drawable.ic_outlined_content_copy),
                                        stringResource(R.string.copy_public_key_of, key.name)
                                    )
                                }
                                IconButton(onClick = { deleted = key }) {
                                    Icon(
                                        painterResource(R.drawable.ic_outlined_delete),
                                        stringResource(R.string.delete_named, key.name),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        )
                    }
                }
            }
            TrustedServers(hosts, viewModel::forget)
        }
    }

    if (open && adding) {
        SshKeyForm(
            onDismiss = { adding = false },
            onGenerate = { name, host ->
                viewModel.generate(name, host) {
                    adding = false
                    created = it
                }
            },
            onImport = { name, host, key, passphrase ->
                viewModel.import(name, host, key, passphrase) { adding = false }
            }
        )
    }

    created?.let { key ->
        AlertDialog(
            onDismissRequest = { created = null },
            title = { Text(stringResource(R.string.ssh_key_created)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacedBy(16.dp)) {
                    Text(stringResource(R.string.ssh_key_created_text, key.host))
                    CodeBox(key.publicKey)
                }
            },
            confirmButton = {
                Button(onClick = {
                    copy(key.publicKey)
                    created = null
                }) { Text(stringResource(R.string.ssh_copy_public_key)) }
            },
            dismissButton = { TextButton(onClick = { created = null }) { Text(stringResource(R.string.done)) } }
        )
    }

    deleted?.let { key ->
        AlertDialog(
            onDismissRequest = { deleted = null },
            title = { Text(stringResource(R.string.delete_named_title, key.name)) },
            text = { Text(stringResource(R.string.delete_key_text, key.host)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(key.id)
                    deleted = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleted = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun TrustedServers(hosts: List<HostKey>, onForget: (HostKey) -> Unit) {
    if (hosts.isEmpty()) return
    SectionTitle(stringResource(R.string.ssh_hosts))
    Column(verticalArrangement = spacedBy(2.dp)) {
        hosts.forEachIndexed { index, host ->
            SettingsRow(
                host.host,
                segmentShape(index, hosts.size),
                // The whole fingerprint, to be compared with the published one.
                subtitle = "${host.type} · ${host.fingerprint}",
                leading = { Icon(painterResource(R.drawable.ic_outlined_computer), null) },
                trailing = {
                    TextButton(onClick = { onForget(host) }) { Text(stringResource(R.string.ssh_forget)) }
                }
            )
        }
    }
}

/** A key or a fingerprint, in fixed width and selectable. */
@Composable
fun CodeBox(text: String) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        SelectionContainer {
            Text(
                text,
                Modifier.padding(12.dp),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/** Leaving the private key empty generates a new one. */
@Composable
private fun SshKeyForm(
    onDismiss: () -> Unit,
    onGenerate: (String, String) -> Unit,
    onImport: (String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("github.com") }
    var privateKey by remember { mutableStateOf("") }
    val passphrase = remember { TextFieldState() }

    AppSheet(
        title = stringResource(R.string.ssh_add_key),
        onDismiss = onDismiss,
        secure = true,
        footer = {
            SheetButton(
                stringResource(if (privateKey.isBlank()) R.string.ssh_generate else R.string.ssh_import),
                onClick = {
                    if (privateKey.isBlank()) onGenerate(name, host)
                    else onImport(name, host, privateKey, passphrase.text.toString())
                },
                enabled = name.isNotBlank() && host.isNotBlank()
            )
        }
    ) {
        BackHandler(onBack = onDismiss)
        OutlinedTextField(
            name, { name = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.ssh_key_name)) }
        )
        OutlinedTextField(
            host, { host = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.ssh_key_host)) },
            supportingText = { Text(stringResource(R.string.ssh_key_host_help)) }
        )
        OutlinedTextField(
            privateKey, { privateKey = it }, Modifier.fillMaxWidth(), minLines = 3, maxLines = 5,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            label = { Text(stringResource(R.string.ssh_private_key)) },
            supportingText = { Text(stringResource(R.string.ssh_private_key_help)) }
        )
        if (privateKey.isNotBlank()) {
            OutlinedSecureTextField(
                passphrase, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ssh_passphrase)) }
            )
        }
    }
}
