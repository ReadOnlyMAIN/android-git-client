package fr.readonlymain.gitclient.ui.screen

import androidx.compose.ui.res.stringResource
import fr.readonlymain.gitclient.ui.components.repositories.DeleteRepositoryDialog
import androidx.compose.material3.TextButton
import android.content.Intent
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.canonicalRepositoryPath
import fr.readonlymain.gitclient.data.preferences.DataStoreRepositoriesPreferences
import fr.readonlymain.gitclient.ui.components.ObserveUiEvents
import fr.readonlymain.gitclient.ui.components.repositories.CloneRepositoryDialog
import fr.readonlymain.gitclient.ui.components.repositories.EditRepositoryDialog
import fr.readonlymain.gitclient.ui.components.repositories.ImportRepositoryDialog
import fr.readonlymain.gitclient.ui.components.repositories.ManageStoragePermissionWarning
import fr.readonlymain.gitclient.ui.components.repositories.RepositoryCard
import fr.readonlymain.gitclient.ui.viewmodel.RepositoriesViewModel
import fr.readonlymain.gitclient.utils.resolveUriToPath

/**
 * Represents the different UI states for repository-related dialogs in the [RepositoriesScreen].
 */
sealed class RepositoryDialogState {
    data object None : RepositoryDialogState()
    data object Clone : RepositoryDialogState()
    data object Import : RepositoryDialogState()
    data class Edit(val repository: Repository) : RepositoryDialogState()
    data class Delete(val repository: Repository) : RepositoryDialogState()
}

/**
 * Composable screen that displays and manages the list of Git repositories.
 *
 * This screen provides functionality to:
 * - List all saved repositories from [DataStoreRepositoriesPreferences].
 * - Clone a new repository from a remote URL.
 * - Import an existing local Git repository.
 * - Manage storage permissions required for file system access (especially for Android 11+).
 * - Monitor and display real-time cloning progress.
 * - Delete repository references from the local list.
 *
 * @param viewModel The [RepositoriesViewModel] handling the business logic for cloning and importing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RepositoriesScreen(
    snackbarHostState: SnackbarHostState,
    viewModel: RepositoriesViewModel = hiltViewModel(),
    openRepository: String? = null,
    onOpen: (Repository) -> Unit = {}
) {
    val context = LocalContext.current
    val repositories by viewModel.repositories.collectAsStateWithLifecycle()

    // MANAGE_EXTERNAL_STORAGE permission verification
    var hasManageStoragePermission by remember {
        mutableStateOf(Environment.isExternalStorageManager())
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasManageStoragePermission = Environment.isExternalStorageManager()
    }

    var activeDialog by remember { mutableStateOf<RepositoryDialogState>(RepositoryDialogState.None) }

    val focusRequester = remember { FocusRequester() }
    var fabMenuExpanded by rememberSaveable { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    ObserveUiEvents(viewModel.uiEvent, snackbarHostState)

    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        if (!hasManageStoragePermission) {
            ManageStoragePermissionWarning(
                onAskPermission = {
                    val intent =
                        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = "package:${context.packageName}".toUri()
                        }
                    permissionLauncher.launch(intent)
                }
            )

            return@Box
        }

        if (viewModel.isCloning) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = viewModel.progressTask,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (viewModel.progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { viewModel.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TextButton(onClick = viewModel::cancelClone) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }
        } else if (repositories.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = stringResource(R.string.repositories_empty),
                    modifier = Modifier
                        .align(Alignment.Center),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = spacedBy(16.dp)
            ) {
                repositories.forEach { repo ->
                    RepositoryCard(
                        modifier = Modifier.fillMaxWidth(),
                        repositoryData = repo,
                        isOpen = openRepository == canonicalRepositoryPath(repo.localPath),
                        onOpen = { onOpen(repo) },
                        onEdit = {
                            activeDialog = RepositoryDialogState.Edit(repo)
                        },
                        onDelete = {
                            activeDialog = RepositoryDialogState.Delete(repo)
                        }
                    )
                }
                Spacer(modifier = Modifier.height(72.dp))
            }
        }

        val expandedState = stringResource(R.string.state_expanded)
        val collapsedState = stringResource(R.string.state_collapsed)
        val addMenuLabel = stringResource(R.string.add_repository_menu)
        FloatingActionButtonMenu(
            modifier = Modifier
                .align(Alignment.BottomEnd),
            expanded = fabMenuExpanded,
            button = {
                ToggleFloatingActionButton(
                    modifier =
                        Modifier
                            .semantics {
                                traversalIndex = -1f
                                stateDescription =
                                    if (fabMenuExpanded) expandedState else collapsedState
                                contentDescription = addMenuLabel
                            }
                            .animateFloatingActionButton(
                                visible = !viewModel.isCloning && hasManageStoragePermission || fabMenuExpanded,
                                alignment = Alignment.BottomEnd,
                            )
                            .focusRequester(focusRequester),
                    checked = fabMenuExpanded,
                    onCheckedChange = { fabMenuExpanded = !fabMenuExpanded },
                ) {
                    val iconId =
                        if (checkedProgress > 0.5f) R.drawable.ic_filled_close else R.drawable.ic_filled_add
                    Icon(
                        painter = painterResource(id = iconId),
                        contentDescription = null,
                        modifier = Modifier.animateIcon({ checkedProgress }),
                    )
                }
            }
        ) {
            FloatingActionButtonMenuItem(
                onClick = {
                    fabMenuExpanded = false
                    activeDialog = RepositoryDialogState.Import
                },
                icon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_filled_folder_open),
                        contentDescription = null
                    )
                },
                text = { Text(stringResource(R.string.action_import)) }
            )

            FloatingActionButtonMenuItem(
                onClick = {
                    fabMenuExpanded = false
                    activeDialog = RepositoryDialogState.Clone
                },
                icon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_filled_cloud_download),
                        contentDescription = null
                    )
                },
                text = { Text(stringResource(R.string.action_clone)) }
            )
        }
    }

    val defaultDirectory by viewModel.cloneDirectory.collectAsStateWithLifecycle()
    when (activeDialog) {
        is RepositoryDialogState.Clone -> {
            CloneRepositoryDialog(
                onDismiss = { activeDialog = RepositoryDialogState.None },
                repositories = viewModel.repositories.collectAsStateWithLifecycle().value,
                defaultDirectory = defaultDirectory,
                onConfirm = { typedUrl, selectedUri, useAsDefault ->
                    activeDialog = RepositoryDialogState.None
                    val path = if (selectedUri != null) resolveUriToPath(selectedUri) else defaultDirectory
                    if (path != null) {
                        viewModel.startClone(typedUrl, path, useAsDefault)
                    } else {
                        viewModel.unsupportedDirectory()
                    }
                }
            )
        }

        is RepositoryDialogState.Import -> {
            ImportRepositoryDialog(
                onDismiss = { activeDialog = RepositoryDialogState.None },
                onConfirm = { selectedUri ->
                    activeDialog = RepositoryDialogState.None
                    if (selectedUri != null) {
                        val path = resolveUriToPath(selectedUri)
                        if (path != null) {
                            viewModel.startImport(path)
                        } else {
                            viewModel.unsupportedDirectory()
                        }
                    }
                }
            )
        }

        is RepositoryDialogState.Edit -> {
            EditRepositoryDialog(
                repository = (activeDialog as RepositoryDialogState.Edit).repository,
                onDismiss = { activeDialog = RepositoryDialogState.None },
                onConfirm = { updatedRepo ->
                    activeDialog = RepositoryDialogState.None
                    viewModel.editRepository(updatedRepo)
                }
            )
        }

        is RepositoryDialogState.Delete -> {
            val repository = (activeDialog as RepositoryDialogState.Delete).repository
            DeleteRepositoryDialog(
                repository = repository,
                onDismiss = { activeDialog = RepositoryDialogState.None },
                onConfirm = { deleteFiles ->
                    activeDialog = RepositoryDialogState.None
                    viewModel.deleteRepository(repository, deleteFiles)
                }
            )
        }

        else -> {}
    }
}
