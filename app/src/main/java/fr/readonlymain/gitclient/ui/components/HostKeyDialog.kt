package fr.readonlymain.gitclient.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import fr.readonlymain.gitclient.ui.components.settings.CodeBox
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.ssh.SavedSshAccess
import kotlinx.coroutines.launch

/** Asks once whether an unknown SSH server is the expected one. */
@Composable
fun HostKeyDialog(ssh: SavedSshAccess) {
    val pending by ssh.unknownHost.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val host = pending ?: return
    AlertDialog(
        onDismissRequest = ssh::reject,
        title = { Text(stringResource(R.string.ssh_trust_title, host.host)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacedBy(16.dp)) {
                Text(stringResource(R.string.ssh_trust_text))
                CodeBox("${host.type}\n${host.fingerprint}")
                Text(stringResource(R.string.ssh_trust_retry))
            }
        },
        confirmButton = {
            TextButton(onClick = { scope.launch { ssh.trust(host) } }) { Text(stringResource(R.string.ssh_trust)) }
        },
        dismissButton = { TextButton(onClick = ssh::reject) { Text(stringResource(R.string.cancel)) } }
    )
}
