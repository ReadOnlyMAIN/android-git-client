package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R

@Composable
internal fun AbortMergeDialog(onDismiss: () -> Unit, onAbort: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.abort_merge_title)) },
        text = { Text(stringResource(R.string.abort_merge_text)) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onAbort()
            }) { Text(stringResource(R.string.abort_merge), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
