package fr.readonlymain.gitclient.ui.components

import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Errors, which carry a "Copy" action, use the error container roles. */
@Composable
fun AppSnackbar(data: SnackbarData) {
    val isError = data.visuals.actionLabel == stringResource(R.string.copy)
    val scheme = MaterialTheme.colorScheme

    Snackbar(
        modifier = Modifier.padding(12.dp),
        containerColor = if (isError) scheme.errorContainer else SnackbarDefaults.color,
        contentColor = if (isError) scheme.onErrorContainer else SnackbarDefaults.contentColor,
        action = data.visuals.actionLabel?.let { actionLabel ->
            {
                TextButton(
                    onClick = { data.performAction() },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = if (isError) scheme.onErrorContainer else SnackbarDefaults.actionColor
                    )
                ) {
                    Text(actionLabel)
                }
            }
        }
    ) {
        Text(text = data.visuals.message, maxLines = 6, overflow = TextOverflow.Ellipsis)
    }
}
