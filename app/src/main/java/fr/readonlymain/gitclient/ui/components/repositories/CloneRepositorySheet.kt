package fr.readonlymain.gitclient.ui.components.repositories

import android.net.Uri
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.findRepositoryByRemote
import fr.readonlymain.gitclient.data.model.folderLabel
import fr.readonlymain.gitclient.ui.components.AppSheet
import fr.readonlymain.gitclient.ui.components.SheetButton
import fr.readonlymain.gitclient.ui.components.WarningBox
import fr.readonlymain.gitclient.utils.resolveUriToPath

/**
 * Asks which repository to clone and where. [onConfirm] gets a null directory when the default one
 * is kept.
 */
@Composable
fun CloneRepositorySheet(
    onConfirm: (url: String, directory: Uri?, useAsDefault: Boolean) -> Unit,
    onDismiss: () -> Unit,
    repositories: List<Repository> = emptyList(),
    defaultDirectory: String? = null
) {
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        if (it != null) selectedUri = it
    }
    var url by remember { mutableStateOf("") }
    // Null until ticked or unticked: the default folder is ticked while it is the one in use.
    var defaultChoice by remember { mutableStateOf<Boolean?>(null) }
    val useAsDefault = defaultChoice ?: (selectedUri == null && defaultDirectory != null)
    val existing = findRepositoryByRemote(repositories, url)
    val folder = (selectedUri?.let { resolveUriToPath(it) ?: it.path.orEmpty() } ?: defaultDirectory)
        ?.let { folderLabel(it, Environment.getExternalStorageDirectory().path) }

    AppSheet(
        title = stringResource(R.string.clone_title),
        onDismiss = onDismiss,
        footer = {
            SheetButton(
                stringResource(if (existing == null) R.string.action_clone else R.string.clone_anyway),
                onClick = { onConfirm(url.trim(), selectedUri, useAsDefault) },
                enabled = url.isNotBlank() && folder != null
            )
        }
    ) {
        OutlinedTextField(
            value = url,
            onValueChange = { url = it.replace("\n", "") },
            label = { Text(stringResource(R.string.clone_url)) },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        if (existing != null) {
            WarningBox(stringResource(R.string.clone_duplicate, existing.name, existing.localPath))
        }
        FolderRow(
            title = stringResource(R.string.folder),
            text = folder ?: stringResource(R.string.no_folder_chosen),
            action = stringResource(if (folder == null) R.string.choose else R.string.change),
            onClick = { picker.launch(null) }
        )
        if (folder != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(useAsDefault, role = Role.Checkbox) { defaultChoice = it }
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = spacedBy(12.dp)
            ) {
                Checkbox(checked = useAsDefault, onCheckedChange = null)
                Text(stringResource(R.string.clone_use_as_default))
            }
        }
    }
}

/** The chosen folder, and the button that picks another. */
@Composable
internal fun FolderRow(
    title: String,
    text: String,
    action: String,
    onClick: () -> Unit,
    icon: Int = R.drawable.ic_filled_folder,
    status: String? = null,
    failed: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerHigh) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(14.dp)
        ) {
            Icon(painterResource(icon), null, tint = if (failed) colors.error else colors.primary)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium)
                if (status != null) {
                    Text(
                        status,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (failed) colors.error else colors.primary
                    )
                }
            }
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}
