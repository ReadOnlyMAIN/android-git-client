package fr.readonlymain.gitclient.ui.viewmodel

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
import fr.readonlymain.gitclient.data.model.canonicalRepositoryPath
import fr.readonlymain.gitclient.data.model.UiEvent
import fr.readonlymain.gitclient.data.preferences.RepositoriesPreferences
import fr.readonlymain.gitclient.data.preferences.CredentialsPreferences
import fr.readonlymain.gitclient.data.repository.GitRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
    private val credentialsPreferences: CredentialsPreferences
) : ViewModel() {

    val repositories: StateFlow<List<Repository>> =
        repositoriesPreferences.repositoriesFlow.catch { error ->
            if (error is CancellationException) throw error
            _uiEvent.send(UiEvent.Error("Cannot read saved repositories"))
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = emptyList()
        )

    var isCloning by mutableStateOf(false)
        private set

    var progressTask by mutableStateOf("")
        private set

    var progress by mutableFloatStateOf(0f)
        private set

    private var cloneJob: Job? = null

    private val _uiEvent = Channel<UiEvent>(Channel.BUFFERED)
    val uiEvent = _uiEvent.receiveAsFlow()

    /**
     * Initiates the cloning process of a Git repository from a remote URL.
     */
    fun startClone(url: String, localPath: String) {
        if (isCloning) return
        isCloning = true
        progress = 0f
        progressTask = ""
        cloneJob = launchOperation {
            try {
                val credentials = credentialsPreferences.credentialsFlow.first()
                val result = gitRepository.cloneRepo(url, credentials, localPath) { task, p ->
                    progressTask = task
                    progress = p
                }
                result.onSuccess { cloneResult ->
                    if (saveRepoData(cloneResult.repoUrl, cloneResult.folderPath, cloneResult.username)) {
                        _uiEvent.send(UiEvent.Success("Successfully cloned repository."))
                    }
                }.onFailure { error ->
                    _uiEvent.send(UiEvent.Error("Error: Can't clone repository (${error.localizedMessage})"))
                }
            } finally {
                isCloning = false
            }
        }
    }

    /** The partially cloned directory is removed by the repository layer. */
    fun cancelClone() {
        cloneJob?.cancel()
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
                if (saveRepoData(cloneResult.repoUrl, cloneResult.folderPath, cloneResult.username)) {
                    _uiEvent.send(UiEvent.Success("Successfully imported repository."))
                }
            }.onFailure { error ->
                _uiEvent.send(UiEvent.Error("Error: Can't import repository (${error.localizedMessage})"))
            }
        }
    }

    private suspend fun saveRepoData(repoUrl: String, folderPath: String, username: String): Boolean {
        val folderName = java.io.File(folderPath).name

        return try {
            repositoriesPreferences.addRepository(
                Repository(
                    name = folderName,
                    remoteUrl = repoUrl,
                    localPath = folderPath,
                    username = username
                )
            )
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiEvent.send(UiEvent.Error("Error: Can't save repository (${e.localizedMessage})"))
            false
        }
    }

    fun editRepository(updatedRepo: Repository) {
        launchOperation {
            val result = gitRepository.editRepository(updatedRepo)
            result.onSuccess {
                repositoriesPreferences.updateRepository(updatedRepo)
            }.onFailure { error ->
                _uiEvent.send(UiEvent.Error("Error: Can't update repository ${updatedRepo.name} (${error.localizedMessage})"))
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
                _uiEvent.send(UiEvent.Error("Error: Can't delete repository ${repo.name} (${e.localizedMessage})"))
            }
        }
    }

    fun unsupportedDirectory() {
        launchOperation { _uiEvent.send(UiEvent.Error("Select a supported local storage directory, not a cloud or document provider")) }
    }

    private fun launchOperation(operation: suspend () -> Unit) = viewModelScope.launch {
        try {
            operation()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiEvent.send(UiEvent.Error("Error: ${e.localizedMessage ?: "Unknown error"}"))
        }
    }
}
