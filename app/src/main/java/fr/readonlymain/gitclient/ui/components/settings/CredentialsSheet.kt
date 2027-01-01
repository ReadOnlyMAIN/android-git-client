package fr.readonlymain.gitclient.ui.components.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.DEFAULT_PROVIDER_URL
import fr.readonlymain.gitclient.data.model.isValidProviderUrl
import fr.readonlymain.gitclient.ui.components.AppSheet
import fr.readonlymain.gitclient.ui.components.SectionTitle
import fr.readonlymain.gitclient.ui.components.SheetButton
import fr.readonlymain.gitclient.ui.components.segmentShape
import fr.readonlymain.gitclient.ui.viewmodel.CredentialDraft
import fr.readonlymain.gitclient.ui.viewmodel.CredentialSummary

private sealed interface Page {
    data object Accounts : Page
    data class Form(val edited: CredentialSummary?) : Page
}

/** The saved HTTPS accounts, and the form that adds or edits one. */
@Composable
fun CredentialsSheet(
    credentials: List<CredentialSummary>,
    onSave: (CredentialDraft, () -> Unit) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var page by remember { mutableStateOf<Page>(Page.Accounts) }
    var deleted by remember { mutableStateOf<CredentialSummary?>(null) }

    when (val current = page) {
        Page.Accounts -> AppSheet(
            title = stringResource(R.string.settings_credentials),
            isList = true,
            subtitle = stringResource(R.string.credentials_subtitle),
            onDismiss = onDismiss,
            secure = true,
            footer = {
                SheetButton(
                    stringResource(R.string.add_account),
                    onClick = { page = Page.Form(null) },
                    icon = R.drawable.ic_filled_add
                )
            }
        ) {
            Column(verticalArrangement = spacedBy(2.dp)) {
                credentials.forEachIndexed { index, credential ->
                    SettingsRow(
                        credential.accountName,
                        segmentShape(index, credentials.size),
                        subtitle = "${credential.username} · ${credential.providerUrl.removePrefix("https://")}",
                        leading = { Icon(painterResource(R.drawable.ic_outlined_cloud), null) },
                        trailing = {
                            IconButton(onClick = { page = Page.Form(credential) }) {
                                Icon(
                                    painterResource(R.drawable.ic_outlined_edit),
                                    stringResource(R.string.credential_edit, credential.accountName)
                                )
                            }
                            IconButton(onClick = { deleted = credential }) {
                                Icon(
                                    painterResource(R.drawable.ic_outlined_delete),
                                    stringResource(R.string.delete_named, credential.accountName),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    )
                }
            }
        }

        is Page.Form -> CredentialForm(
            edited = current.edited,
            onSave = { draft -> onSave(draft) { page = Page.Accounts } },
            onDismiss = { page = Page.Accounts }
        )
    }

    deleted?.let { credential ->
        AlertDialog(
            onDismissRequest = { deleted = null },
            title = { Text(stringResource(R.string.delete_named_title, credential.accountName)) },
            text = { Text(stringResource(R.string.delete_account_text)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(credential.id)
                    deleted = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleted = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun CredentialForm(
    edited: CredentialSummary?,
    onSave: (CredentialDraft) -> Unit,
    onDismiss: () -> Unit
) {
    var accountName by remember { mutableStateOf(edited?.accountName.orEmpty()) }
    var username by remember { mutableStateOf(edited?.username.orEmpty()) }
    var providerUrl by remember { mutableStateOf(edited?.providerUrl ?: DEFAULT_PROVIDER_URL) }
    val token = remember { TextFieldState() }
    val validUrl = isValidProviderUrl(providerUrl.trim())
    val keepsToken = edited != null && providerUrl.trim() == edited.providerUrl

    AppSheet(
        title = stringResource(if (edited == null) R.string.add_account else R.string.edit_account),
        onDismiss = onDismiss,
        secure = true,
        footer = {
            SheetButton(
                stringResource(R.string.save),
                onClick = {
                    onSave(CredentialDraft(edited?.id, accountName, username, token.text.toString(), providerUrl.trim()))
                },
                enabled = accountName.isNotBlank() && username.isNotBlank() && validUrl &&
                    (keepsToken || token.text.isNotBlank())
            )
        }
    ) {
        // Back returns to the list rather than closing the sheet.
        BackHandler(onBack = onDismiss)
        OutlinedTextField(
            value = accountName,
            onValueChange = { accountName = it },
            label = { Text(stringResource(R.string.credential_account)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text(stringResource(R.string.credential_username)) },
            singleLine = true,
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
        OutlinedSecureTextField(
            state = token,
            label = { Text(stringResource(R.string.credential_token)) },
            supportingText = if (keepsToken) {
                { Text(stringResource(R.string.credential_keep_token)) }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
