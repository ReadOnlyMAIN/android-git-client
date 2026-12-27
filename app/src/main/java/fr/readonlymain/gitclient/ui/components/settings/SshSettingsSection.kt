package fr.readonlymain.gitclient.ui.components.settings

import androidx.compose.foundation.layout.imePadding
import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.ui.components.ObserveUiEvents
import fr.readonlymain.gitclient.ui.viewmodel.SshViewModel
import kotlinx.coroutines.launch

@Composable
fun SshSettingsSection(snackbarHostState: SnackbarHostState, viewModel: SshViewModel = hiltViewModel()) {
    val keys by viewModel.keys.collectAsStateWithLifecycle()
    val hosts by viewModel.hosts.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var adding by rememberSaveable { mutableStateOf(false) }

    ObserveUiEvents(viewModel.uiEvent, snackbarHostState)

    Text(
        stringResource(R.string.ssh_keys),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp)
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright)
    ) {
        keys.forEach { key ->
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(key.name, style = MaterialTheme.typography.bodyLarge)
                Text(key.host, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = spacedBy(8.dp)) {
                    TextButton(onClick = {
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("ssh_public_key", key.publicKey)))
                        }
                    }) { Text(stringResource(R.string.ssh_copy_public_key)) }
                    TextButton(onClick = { viewModel.delete(key.id) }) {
                        Text(stringResource(R.string.ssh_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            HorizontalDivider()
        }
        TextButton(onClick = { adding = true }, modifier = Modifier.padding(8.dp)) {
            Text(stringResource(R.string.ssh_add_key))
        }
    }

    if (hosts.isNotEmpty()) {
        Text(
            stringResource(R.string.ssh_hosts),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp, start = 4.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright)
        ) {
            hosts.forEach { host ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(host.host, style = MaterialTheme.typography.bodyLarge)
                    Text("${host.type} ${host.fingerprint}", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { viewModel.forget(host) }) { Text(stringResource(R.string.ssh_forget)) }
                }
            }
        }
    }

    if (adding) {
        SshKeyDialog(
            onDismiss = { adding = false },
            onGenerate = { name, host -> viewModel.generate(name, host) { adding = false } },
            onImport = { name, host, key, passphrase ->
                viewModel.import(name, host, key, passphrase) { adding = false }
            }
        )
    }
}

/** Leaving the private key empty generates a new one. */
@Composable
private fun SshKeyDialog(
    onDismiss: () -> Unit,
    onGenerate: (String, String) -> Unit,
    onImport: (String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("github.com") }
    var privateKey by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }

    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, decorFitsSystemWindows = false),
        title = { Text(stringResource(R.string.ssh_add_key)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacedBy(12.dp)) {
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
                    privateKey, { privateKey = it }, Modifier.fillMaxWidth(), maxLines = 5,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    label = { Text(stringResource(R.string.ssh_private_key)) },
                    supportingText = { Text(stringResource(R.string.ssh_private_key_help)) }
                )
                if (privateKey.isNotBlank()) {
                    OutlinedTextField(
                        passphrase, { passphrase = it }, Modifier.fillMaxWidth(), singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(stringResource(R.string.ssh_passphrase)) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && host.isNotBlank(),
                onClick = {
                    if (privateKey.isBlank()) onGenerate(name, host)
                    else onImport(name, host, privateKey, passphrase)
                }
            ) {
                Text(stringResource(if (privateKey.isBlank()) R.string.ssh_generate else R.string.ssh_import))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } }
    )
}
