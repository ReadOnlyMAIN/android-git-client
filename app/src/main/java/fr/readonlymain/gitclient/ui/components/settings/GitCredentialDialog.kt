package fr.readonlymain.gitclient.ui.components.settings

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.DEFAULT_PROVIDER_URL
import fr.readonlymain.gitclient.data.model.isValidProviderUrl
import fr.readonlymain.gitclient.ui.viewmodel.CredentialDraft
import fr.readonlymain.gitclient.ui.viewmodel.CredentialSummary
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy

/**
 * A dialog component that allows the user to input and save Git credentials.
 *
 * This dialog provides fields for an account name (to identify the set of credentials),
 * a username or email, and a Personal Access Token (PAT). The confirm button is only
 * enabled once all fields have been filled.
 *
 * @param onDismiss Callback invoked when the user cancels the dialog or dismisses it.
 * @param onConfirm Callback invoked when the user clicks the save button, providing the
 * entered account name, username, and token respectively.
 */
@Composable
fun GitCredentialDialog(
    onDismiss: () -> Unit,
    onConfirm: (CredentialDraft) -> Unit,
    edited: CredentialSummary? = null
) {
    var username by remember { mutableStateOf(edited?.username.orEmpty()) }
    var accountName by remember { mutableStateOf(edited?.accountName.orEmpty()) }
    var providerUrl by remember { mutableStateOf(edited?.providerUrl ?: DEFAULT_PROVIDER_URL) }
    var token by remember { mutableStateOf("") }
    val validUrl = isValidProviderUrl(providerUrl.trim())
    val keepsToken = edited != null && providerUrl.trim() == edited.providerUrl

    AlertDialog(
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = {
            Text(if (edited == null) stringResource(R.string.credential_add_title) else stringResource(R.string.credential_edit_title))
        },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, decorFitsSystemWindows = false),
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = accountName,
                    onValueChange = { accountName = it },
                    label = { Text(stringResource(R.string.credential_account)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.credential_username)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = providerUrl,
                    onValueChange = { providerUrl = it },
                    label = { Text(stringResource(R.string.credential_url)) },
                    supportingText = { Text(stringResource(R.string.credential_url_help)) },
                    isError = !validUrl,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(stringResource(R.string.credential_token)) },
                    supportingText = if (keepsToken) {
                        { Text(stringResource(R.string.credential_keep_token)) }
                    } else null,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(CredentialDraft(edited?.id, accountName, username, token, providerUrl.trim()))
                },
                enabled = accountName.isNotBlank() && username.isNotBlank() && validUrl &&
                    (keepsToken || token.isNotBlank())
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
