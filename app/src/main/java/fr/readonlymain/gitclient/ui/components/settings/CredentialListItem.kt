package fr.readonlymain.gitclient.ui.components.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import fr.readonlymain.gitclient.R

/**
 * A composable component that represents a single credential entry within a list.
 *
 * Displays account information including a display name and username, along with
 * an action to delete the credential.
 *
 * @param accountName The display name of the account or service.
 * @param username The username associated with the credential.
 * @param onEdit Callback to be invoked when the user requests to edit the credential.
 * @param onDelete Callback to be invoked when the user requests to delete the credential.
 */
@Composable
fun CredentialListItem(
    accountName: String,
    username: String,
    providerUrl: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    ListItem(
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent
        ),
        supportingContent = {
            Text("$username\n${providerUrl.removePrefix("https://")}", style = MaterialTheme.typography.bodySmall)
        },
        leadingContent = {
            Icon(
                painterResource(id = R.drawable.ic_filled_account_circle),
                contentDescription = null
            )
        },
        trailingContent = {
            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        painterResource(id = R.drawable.ic_outlined_edit),
                        contentDescription = stringResource(R.string.credential_edit, accountName)
                    )
                }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(R.string.delete))
                }
            }
        }
    ) { Text(accountName) }
}