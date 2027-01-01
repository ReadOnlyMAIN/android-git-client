package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.UiText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.readonlymain.gitclient.data.model.CloneResult
import fr.readonlymain.gitclient.data.model.GitCredential
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.RepositorySummary
import fr.readonlymain.gitclient.data.model.canonicalRepositoryPath
import fr.readonlymain.gitclient.data.model.UiEvent
import fr.readonlymain.gitclient.data.preferences.RepositoriesPreferences
import fr.readonlymain.gitclient.data.preferences.CredentialsPreferences
import fr.readonlymain.gitclient.data.repository.GitRepository
import fr.readonlymain.gitclient.transfer.TransferKey
import fr.readonlymain.gitclient.transfer.TransferKind
import fr.readonlymain.gitclient.transfer.TransferManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * ViewModel responsible for managing repository-related operations such as cloning and importing.
 *
 * It tracks the state of ongoing operations and provides progress updates to the UI.
 *
 * @property gitRepository The [GitRepository] used to perform the actual Git operations.
 * @property isCloning Indicates whether a cloning operation is currently in progress.
 * @property progressTask A description of the current task being performed during cloning.
 * @property progress The completion percentage (from 0.0 to 1.0) of the current cloning task.
 * @property uiEvent A shared flow that emits [CloneResult] events to notify the UI of operation outcomes.
 */
@HiltViewModel
class RepositoriesViewModel @Inject constructor(
    private val gitRepository: GitRepository,
    private val repositoriesPreferences: RepositoriesPreferences,
    private val credentialsPreferences: CredentialsPreferences,
    private val transfers: TransferManager
) : ViewModel() {

    val repositories: StateFlow<List<Repository>> =
        repositoriesPreferences.repositoriesFlow.catch { error ->
            if (error is CancellationException) throw error
            _uiEvent.send(UiEvent.Error(UiText.Res(R.string.error_read_repositories)))
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    val cloneDirectory: StateFlow<String?> =
        repositoriesPreferences.cloneDirectoryFlow.catch { error ->
            if (error is CancellationException) throw error
            _uiEvent.send(UiEvent.Error(UiText.Res(R.string.error_read_clone_folder)))
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    var isCloning by mutableStateOf(false)
        private set

    var progressTask by mutableStateOf("")
        private set

    var progress by mutableFloatStateOf(0f)
        private set

    /** The name of the repository being cloned. */
    var cloneName by mutableStateOf("")
        private set

    /** Keyed by repository id; a repository that cannot be read has none. */
    var summaries by mutableStateOf(emptyMap<String, RepositorySummary>())
        private set

    private var summaryJob: Job? = null

    /** Reads what each repository currently holds, one after the other. */
    fun refreshSummaries(repositories: List<Repository>) {
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            summaries = summaries.filterKeys { id -> repositories.any { it.id == id } }
            repositories.forEach { repository ->
                val summary = try {
                    val path = repository.localPath
                    val branch = gitRepository.getCurrentBranch(path).getOrThrow()
                    // A branch without a remote has nothing to push or pull.
                    val (ahead, behind) = gitRepository.getTrackingStatus(path, branch).getOrDefault(0 to 0)
                    RepositorySummary(branch, ahead, behind, gitRepository.getRepoStatus(path).changedFiles.size)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                summaries = if (summary == null) summaries - repository.id else summaries + (repository.id to summary)
            }
        }
    }

    /** The branch of the Git repository in [localPath], or null if there is none. Changes nothing. */
    suspend fun inspectFolder(localPath: String): String? =
        if (gitRepository.importExistingRepo(localPath).isSuccess) {
            gitRepository.getCurrentBranch(localPath).getOrNull()
        } else null

    private val _uiEvent = Channel<UiEvent>(Channel.BUFFERED)
    val uiEvent = _uiEvent.receiveAsFlow()

    init {
        // Also picks up a clone started before this screen was recreated.
        viewModelScope.launch {
            transfers.transfers.collect { running ->
                val clone = running.find { it.key.kind == TransferKind.CLONE }
                if (clone != null) {
                    cloneName = clone.label
                    progressTask = clone.task
                    progress = clone.progress
                }
                isCloning = clone != null
            }
        }
    }

    /**
     * Initiates the cloning process of a Git repository from a remote URL.
     * The clone keeps running if this screen or the app goes to the background.
     */
    fun startClone(url: String, localPath: String, useAsDefault: Boolean = false) {
        if (isCloning) return
        launchOperation {
            if (useAsDefault) repositoriesPreferences.saveCloneDirectory(localPath)
            // Unticking the box on the default folder forgets it.
            else if (localPath == cloneDirectory.value) repositoriesPreferences.saveCloneDirectory(null)
        }
        isCloning = true
        progress = 0f
        progressTask = ""
        cloneName = url.trimEnd('/').substringAfterLast('/').removeSuffix(".git")
        val key = TransferKey(TransferKind.CLONE, localPath)
        val label = cloneName
        val clone = transfers.start(key, label) { onProgress ->
            val credentials = credentialsPreferences.credentialsFlow.first()
            val result = gitRepository.cloneRepo(url, credentials, localPath, onProgress)
                .getOrElse { return@start Result.failure(it) }
            // Saved here so that the repository is listed even if the screen is gone.
            saveRepoData(result.repoUrl, result.folderPath, result.username)
        }
        launchOperation {
            try {
                clone.await().onSuccess {
                    _uiEvent.send(UiEvent.Success(UiText.Res(R.string.cloned)))
                }.onFailure { error ->
                    _uiEvent.send(UiEvent.Error(UiText.Res(R.string.error_clone, userMessage(error)), errorDetail(error)))
                }
            } finally {
                isCloning = false
            }
        }
    }

    /** The partially cloned directory is removed by the repository layer. */
    fun cancelClone() {
        transfers.transfers.value.filter { it.key.kind == TransferKind.CLONE }
            .forEach { transfers.cancel(it.key) }
    }

    /**
     * Starts the process of importing an existing Git repository from the specified local path.
     *
     * This function launches a coroutine to call the [GitRepository], and once the operation
     * is complete, it emits the resulting [CloneResult] to the [uiEvent] flow.
     *
     * @param localPath The absolute path representing the local directory of the existing repository to import.
     */
    fun startImport(localPath: String) {
        launchOperation {
            val result = gitRepository.importExistingRepo(localPath)
            result.onSuccess { cloneResult ->
                saveRepoData(cloneResult.repoUrl, cloneResult.folderPath, cloneResult.username)
                    .onSuccess { _uiEvent.send(UiEvent.Success(UiText.Res(R.string.imported))) }
                    .onFailure { _uiEvent.send(UiEvent.Error(UiText.Res(R.string.error_generic, userMessage(it)))) }
            }.onFailure { error ->
                _uiEvent.send(UiEvent.Error(UiText.Res(R.string.error_import, userMessage(error))))
            }
        }
    }

    private suspend fun saveRepoData(repoUrl: String, folderPath: String, username: String): Result<Unit> = try {
        repositoriesPreferences.addRepository(
            Repository(
                name = java.io.File(folderPath).name,
                remoteUrl = repoUrl,
                localPath = folderPath,
                username = username
            )
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    fun editRepository(updatedRepo: Repository) {
        launchOperation {
            val result = gitRepository.editRepository(updatedRepo)
            result.onSuccess {
                repositoriesPreferences.updateRepository(updatedRepo)
            }.onFailure { error ->
                _uiEvent.send(UiEvent.Error(UiText.Res(R.string.error_update, updatedRepo.name, userMessage(error))))
            }
        }
    }

    /** The entry is only removed once the requested file deletion has fully succeeded. */
    fun deleteRepository(repo: Repository, deleteFiles: Boolean = false) {
        launchOperation {
            try {
                val selectedRepo = repositoriesPreferences.selectedRepoFlow.first()

                if (deleteFiles) {
                    val root = java.io.File(canonicalRepositoryPath(repo.localPath)).toPath()
                    val nested = repositoriesPreferences.repositoriesFlow.first().filter {
                        it.id != repo.id && java.io.File(canonicalRepositoryPath(it.localPath)).toPath().startsWith(root)
                    }
                    require(nested.isEmpty()) {
                        "The folder also contains ${nested.joinToString { it.name }}"
                    }
                    gitRepository.deleteRepositoryFiles(repo.localPath).getOrThrow()
                }

                repositoriesPreferences.deleteRepository(repo.id)

                if (selectedRepo != null && canonicalRepositoryPath(repo.localPath) == canonicalRepositoryPath(selectedRepo)) {
                    repositoriesPreferences.resetSelectedRepo()
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiEvent.send(UiEvent.Error(UiText.Res(R.string.error_delete, repo.name, userMessage(e))))
            }
        }
    }

    fun unsupportedDirectory() {
        launchOperation { _uiEvent.send(UiEvent.Error(UiText.Res(R.string.error_unsupported_directory))) }
    }

    private fun launchOperation(operation: suspend () -> Unit) = viewModelScope.launch {
        try {
            operation()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiEvent.send(UiEvent.Error(UiText.Res(R.string.error_generic, userMessage(e)), errorDetail(e)))
        }
    }
}
