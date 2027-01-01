package fr.readonlymain.gitclient.data.preferences

import kotlinx.coroutines.flow.flowOf
import fr.readonlymain.gitclient.data.model.CommitDraft
import fr.readonlymain.gitclient.data.model.Repository
import kotlinx.coroutines.flow.Flow

interface RepositoriesPreferences {
    val repositoriesFlow: Flow<List<Repository>>
    val selectedRepoFlow: Flow<String?>
    val selectedBranchFlow: Flow<String?>
    /** Parent folder proposed for new clones. */
    val cloneDirectoryFlow: Flow<String?>

    suspend fun readCommitDraft(id: String): CommitDraft
    suspend fun saveCommitDraft(id: String, draft: CommitDraft)

    suspend fun addRepository(repository: Repository)
    suspend fun updateRepository(repository: Repository)
    suspend fun deleteRepository(id: String)
    suspend fun saveSelectedRepo(path: String)
    suspend fun saveSelectedBranch(branchName: String)
    suspend fun resetSelectedRepo()
    suspend fun resetSelectedBranch()
    suspend fun saveCloneDirectory(path: String?)

    /** Whether the history shows every branch instead of the current one. */
    val showAllBranchesFlow: Flow<Boolean> get() = flowOf(false)
    suspend fun saveShowAllBranches(show: Boolean) {}

    /** Branches left out of the graph of one repository. */
    fun hiddenBranchesFlow(path: String): Flow<Set<String>> = flowOf(emptySet())
    suspend fun saveHiddenBranches(path: String, branches: Set<String>) {}

    /** The color given to each branch of one repository. */
    fun branchColorsFlow(path: String): Flow<Map<String, Int>> = flowOf(emptyMap())
    suspend fun saveBranchColors(path: String, colors: Map<String, Int>) {}
}
