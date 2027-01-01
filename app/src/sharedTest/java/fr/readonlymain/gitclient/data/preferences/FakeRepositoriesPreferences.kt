package fr.readonlymain.gitclient.data.preferences

import fr.readonlymain.gitclient.data.model.CommitDraft
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.requireUniqueRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

class FakeRepositoriesPreferences : RepositoriesPreferences {
    override val showAllBranchesFlow = MutableStateFlow(false)

    override suspend fun saveShowAllBranches(show: Boolean) {
        showAllBranchesFlow.value = show
    }

    private val branchColors = mutableMapOf<String, Map<String, Int>>()

    override fun branchColorsFlow(path: String) = flow { emit(branchColors[path].orEmpty()) }

    override suspend fun saveBranchColors(path: String, colors: Map<String, Int>) {
        branchColors[path] = colors
    }

    private val _repositories = MutableStateFlow<List<Repository>>(emptyList())
    override val repositoriesFlow: Flow<List<Repository>> = _repositories.asStateFlow()

    private val _selectedRepo = MutableStateFlow<String?>(null)
    override val selectedRepoFlow: Flow<String?> = _selectedRepo.asStateFlow()

    private val _selectedBranch = MutableStateFlow<String?>(null)
    override val selectedBranchFlow: Flow<String?> = _selectedBranch.asStateFlow()

    private val _cloneDirectory = MutableStateFlow<String?>(null)
    override val cloneDirectoryFlow: Flow<String?> = _cloneDirectory.asStateFlow()

    override suspend fun saveCloneDirectory(path: String?) {
        _cloneDirectory.value = path
    }

    override suspend fun addRepository(repository: Repository) {
        _repositories.update {
            requireUniqueRepository(it, repository)
            it + repository
        }
    }

    override suspend fun updateRepository(repository: Repository) {
        _repositories.update { list ->
            list.map { if (it.id == repository.id) repository else it }
        }
    }

    private val drafts = mutableMapOf<String, CommitDraft>()

    override suspend fun readCommitDraft(id: String) = drafts[id] ?: CommitDraft()

    override suspend fun saveCommitDraft(id: String, draft: CommitDraft) {
        if (_repositories.value.any { it.id == id }) drafts[id] = draft
    }

    override suspend fun deleteRepository(id: String) {
        drafts.remove(id)
        _repositories.update { list -> list.filter { it.id != id } }
    }

    override suspend fun saveSelectedRepo(path: String) {
        _selectedRepo.value = path
    }

    override suspend fun saveSelectedBranch(branchName: String) {
        _selectedBranch.value = branchName
    }

    override suspend fun resetSelectedRepo() {
        _selectedRepo.value = null
        resetSelectedBranch()
    }

    override suspend fun resetSelectedBranch() {
        _selectedBranch.value = null
    }
}
