package fr.readonlymain.gitclient.ui.screen

import android.content.Intent
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.canonicalRepositoryPath
import fr.readonlymain.gitclient.data.model.repositoryLocation
import fr.readonlymain.gitclient.ui.components.EmptyPage
import fr.readonlymain.gitclient.ui.components.ObserveUiEvents
import fr.readonlymain.gitclient.ui.components.ScreenTitle
import fr.readonlymain.gitclient.ui.components.repositories.CloneCard
import fr.readonlymain.gitclient.ui.components.repositories.CloneRepositorySheet
import fr.readonlymain.gitclient.ui.components.repositories.DeleteRepositoryDialog
import fr.readonlymain.gitclient.ui.components.repositories.EditRepositoryDialog
import fr.readonlymain.gitclient.ui.components.repositories.ImportRepositorySheet
import fr.readonlymain.gitclient.ui.components.repositories.RepositoryCard
import fr.readonlymain.gitclient.ui.components.segmentShape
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
 * The saved repositories: a list on phones, a grid on larger screens. Repositories are cloned,
 * imported, edited and removed from here.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RepositoriesScreen(
    snackbarHostState: SnackbarHostState,
    viewModel: RepositoriesViewModel = hiltViewModel(),
    openRepository: String? = null,
    isCompact: Boolean = true,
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

    ObserveUiEvents(viewModel.uiEvent, snackbarHostState)

    LifecycleResumeEffect(repositories, hasManageStoragePermission) {
        if (hasManageStoragePermission) viewModel.refreshSummaries(repositories)
        onPauseOrDispose { }
    }

    val cloning = viewModel.isCloning
    val empty = repositories.isEmpty() && !cloning
    val title = stringResource(R.string.destination_repositories)
    val subtitle = listOfNotNull(
        if (repositories.isEmpty()) stringResource(R.string.no_repository)
        else pluralStringResource(R.plurals.repositories_count, repositories.size, repositories.size),
        stringResource(R.string.one_cloning).takeIf { cloning }
    ).joinToString(" · ")
    val storage = Environment.getExternalStorageDirectory().path

    @Composable
    fun card(repository: Repository, shape: Shape) {
        RepositoryCard(
            repository = repository,
            location = repositoryLocation(repository, storage),
            summary = viewModel.summaries[repository.id],
            isOpen = openRepository == canonicalRepositoryPath(repository.localPath),
            shape = shape,
            onOpen = { onOpen(repository) },
            onEdit = { activeDialog = RepositoryDialogState.Edit(repository) },
            onDelete = { activeDialog = RepositoryDialogState.Delete(repository) }
        )
    }

    @Composable
    fun cloneCard(shape: Shape) {
        CloneCard(viewModel.cloneName, viewModel.progressTask, viewModel.progress, shape, viewModel::cancelClone)
    }

    val content = @Composable {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                ScreenTitle(title, subtitle, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp))
                if (!hasManageStoragePermission) {
                    EmptyPage(
                        R.drawable.ic_filled_folder,
                        stringResource(R.string.permission_required),
                        stringResource(R.string.permission_explanation),
                        Modifier.fillMaxSize()
                    ) {
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                        data = "package:${context.packageName}".toUri()
                                    }
                                )
                            },
                            shapes = ButtonDefaults.shapes()
                        ) { Text(stringResource(R.string.permission_allow)) }
                    }
                } else if (empty) {
                    EmptyPage(
                        R.drawable.ic_filled_folder_open,
                        stringResource(R.string.repositories_empty),
                        stringResource(R.string.repositories_empty_hint),
                        Modifier.fillMaxSize()
                    ) {
                        Button(
                            onClick = { activeDialog = RepositoryDialogState.Clone },
                            shapes = ButtonDefaults.shapes()
                        ) { Text(stringResource(R.string.action_clone)) }
                        FilledTonalButton(
                            onClick = { activeDialog = RepositoryDialogState.Import },
                            shapes = ButtonDefaults.shapes()
                        ) { Text(stringResource(R.string.action_import)) }
                    }
                } else if (isCompact) {
                    val count = repositories.size + if (cloning) 1 else 0
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                        verticalArrangement = spacedBy(2.dp)
                    ) {
                        itemsIndexed(repositories, key = { _, it -> it.id }) { index, repository ->
                            card(repository, segmentShape(index, count))
                        }
                        if (cloning) item { cloneCard(segmentShape(count - 1, count)) }
                    }
                } else {
                    LazyVerticalGrid(
                        GridCells.Adaptive(280.dp),
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                        horizontalArrangement = spacedBy(12.dp),
                        verticalArrangement = spacedBy(12.dp)
                    ) {
                        items(repositories, key = { it.id }) { card(it, MaterialTheme.shapes.largeIncreased) }
                        if (cloning) item { cloneCard(MaterialTheme.shapes.largeIncreased) }
                    }
                }
            }

            val expandedState = stringResource(R.string.state_expanded)
            val collapsedState = stringResource(R.string.state_collapsed)
            val addMenuLabel = stringResource(R.string.add_repository_menu)
            FloatingActionButtonMenu(
                modifier = Modifier.align(Alignment.BottomEnd),
                expanded = fabMenuExpanded,
                button = {
                    ToggleFloatingActionButton(
                        modifier = Modifier
                            .semantics {
                                traversalIndex = -1f
                                stateDescription = if (fabMenuExpanded) expandedState else collapsedState
                                contentDescription = addMenuLabel
                            }
                            .animateFloatingActionButton(
                                // An empty list offers both actions itself.
                                visible = !empty && hasManageStoragePermission || fabMenuExpanded,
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
                    icon = { Icon(painterResource(R.drawable.ic_filled_folder_open), contentDescription = null) },
                    text = { Text(stringResource(R.string.action_import)) }
                )
                // One clone at a time.
                if (!cloning) {
                    FloatingActionButtonMenuItem(
                        onClick = {
                            fabMenuExpanded = false
                            activeDialog = RepositoryDialogState.Clone
                        },
                        icon = { Icon(painterResource(R.drawable.ic_filled_cloud_download), contentDescription = null) },
                        text = { Text(stringResource(R.string.action_clone)) }
                    )
                }
            }
        }
    }

    if (isCompact) {
        content()
    } else {
        Surface(
            Modifier.fillMaxSize().padding(top = 12.dp, end = 12.dp, bottom = 12.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) { content() }
    }

    val defaultDirectory by viewModel.cloneDirectory.collectAsStateWithLifecycle()
    when (val dialog = activeDialog) {
        RepositoryDialogState.Clone -> CloneRepositorySheet(
            onDismiss = { activeDialog = RepositoryDialogState.None },
            repositories = repositories,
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

        RepositoryDialogState.Import -> ImportRepositorySheet(
            inspect = viewModel::inspectFolder,
            onUnsupported = viewModel::unsupportedDirectory,
            onDismiss = { activeDialog = RepositoryDialogState.None },
            onConfirm = { path ->
                activeDialog = RepositoryDialogState.None
                viewModel.startImport(path)
            }
        )

        is RepositoryDialogState.Edit -> EditRepositoryDialog(
            repository = dialog.repository,
            onDismiss = { activeDialog = RepositoryDialogState.None },
            onConfirm = { updatedRepo ->
                activeDialog = RepositoryDialogState.None
                viewModel.editRepository(updatedRepo)
            }
        )

        is RepositoryDialogState.Delete -> DeleteRepositoryDialog(
            repository = dialog.repository,
            onDismiss = { activeDialog = RepositoryDialogState.None },
            onConfirm = { deleteFiles ->
                activeDialog = RepositoryDialogState.None
                viewModel.deleteRepository(dialog.repository, deleteFiles)
            }
        )

        RepositoryDialogState.None -> {}
    }
}
