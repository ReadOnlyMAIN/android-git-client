package fr.readonlymain.gitclient.ui.components.repositories

import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.folderLabel
import fr.readonlymain.gitclient.ui.components.AppSheet
import fr.readonlymain.gitclient.ui.components.SheetButton
import fr.readonlymain.gitclient.utils.resolveUriToPath

private sealed interface Folder {
    data object Checking : Folder
    data class Repository(val branch: String) : Folder
    data object NoRepository : Folder
}

/** Picks a folder of the device and checks that it holds a repository before importing it. */
@Composable
fun ImportRepositorySheet(
    inspect: suspend (String) -> String?,
    onUnsupported: () -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var path by remember { mutableStateOf<String?>(null) }
    var folder by remember { mutableStateOf<Folder>(Folder.Checking) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val resolved = resolveUriToPath(uri)
            if (resolved == null) onUnsupported() else path = resolved
        }
    }
    LaunchedEffect(path) {
        folder = Folder.Checking
        path?.let { folder = inspect(it)?.let(Folder::Repository) ?: Folder.NoRepository }
    }

    AppSheet(
        title = stringResource(R.string.import_title),
        onDismiss = onDismiss,
        footer = {
            SheetButton(
                stringResource(R.string.action_import),
                onClick = { path?.let(onConfirm) },
                enabled = folder is Folder.Repository
            )
        }
    ) {
        val chosen = path
        val found = folder
        FolderRow(
            title = chosen?.trimEnd('/')?.substringAfterLast('/') ?: stringResource(R.string.folder),
            text = chosen?.let { folderLabel(it, Environment.getExternalStorageDirectory().path) }
                ?: stringResource(R.string.no_folder_chosen),
            action = stringResource(if (chosen == null) R.string.choose else R.string.change),
            onClick = { picker.launch(null) },
            icon = if (found is Folder.Repository) R.drawable.ic_outlined_inventory_2
            else R.drawable.ic_filled_folder,
            status = if (chosen == null) null else when (found) {
                Folder.Checking -> null
                is Folder.Repository -> stringResource(R.string.git_repository_branch, found.branch)
                Folder.NoRepository -> stringResource(R.string.no_git_repository)
            },
            failed = chosen != null && found == Folder.NoRepository
        )
    }
}
