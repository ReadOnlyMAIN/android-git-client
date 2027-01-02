package fr.readonlymain.gitclient.data.preferences

import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import fr.readonlymain.gitclient.data.model.canonicalRepositoryPath
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.readonlymain.gitclient.data.model.CommitDraft
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.requireUniqueRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * Manages the persistent storage and retrieval of [Repository] objects using Android DataStore.
 *
 * This class handles the serialization of the repository list into a JSON string for storage
 * and provides a reactive [Flow] for observing changes. It allows for asynchronous
 * operations to add or remove repositories from the local preferences.
 *
 * @property context The application context used to access the DataStore instance.
 */
class DataStoreRepositoriesPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) : RepositoriesPreferences {
    companion object {
        private val REPOSITORIES_KEY = stringPreferencesKey("repositories_json")
        private val SHOW_ALL_BRANCHES_KEY = booleanPreferencesKey("show_all_branches")
        private val SELECTED_REPO_KEY = stringPreferencesKey("selected_repo")
        private val SELECTED_BRANCH_KEY = stringPreferencesKey("selected_branch")
        private val CLONE_DIRECTORY_KEY = stringPreferencesKey("clone_directory")
    }

    /**
     * A [Flow] that emits the list of saved [Repository] objects from the DataStore.
     *
     * The data is stored as a JSON string and decoded into a list. If no repositories
     * are found or if the JSON decoding fails, the flow fails instead of hiding (and later overwriting) the data.
     */
    override val repositoriesFlow: Flow<List<Repository>> = context.dataStore.data
        .map { it[REPOSITORIES_KEY] }
        .distinctUntilChanged()
        .map(::decode)

    private fun draftKey(id: String) = stringPreferencesKey("commit_draft:$id")

    override suspend fun readCommitDraft(id: String): CommitDraft =
        context.dataStore.data.first()[draftKey(id)]?.let { Json.decodeFromString<CommitDraft>(it) }
            ?: CommitDraft()

    override suspend fun saveCommitDraft(id: String, draft: CommitDraft) {
        context.dataStore.edit { preferences ->
            val key = draftKey(id)
            if (draft == CommitDraft()) preferences.remove(key)
            // A final save on screen disposal must not resurrect a removed repository's draft.
            else if (decode(preferences[REPOSITORIES_KEY]).any { it.id == id }) {
                preferences[key] = Json.encodeToString(draft)
            }
        }
    }

    override val selectedRepoFlow: Flow<String?> =
        context.dataStore.data.map { it[SELECTED_REPO_KEY] }
    override val cloneDirectoryFlow: Flow<String?> =
        context.dataStore.data.map { it[CLONE_DIRECTORY_KEY] }

    override val showAllBranchesFlow: Flow<Boolean> =
        context.dataStore.data.map { it[SHOW_ALL_BRANCHES_KEY] ?: false }

    override suspend fun saveShowAllBranches(show: Boolean) {
        context.dataStore.edit { it[SHOW_ALL_BRANCHES_KEY] = show }
    }

    private fun hiddenKey(path: String) = stringSetPreferencesKey("hidden_branches:" + canonicalRepositoryPath(path))

    override fun hiddenBranchesFlow(path: String): Flow<Set<String>> = flow {
        val key = hiddenKey(path)
        emitAll(context.dataStore.data.map { it[key].orEmpty() })
    }.flowOn(Dispatchers.IO)

    override suspend fun saveHiddenBranches(path: String, branches: Set<String>) {
        val key = withContext(Dispatchers.IO) { hiddenKey(path) }
        context.dataStore.edit { it[key] = branches }
    }

    private fun colorsKey(path: String) = stringPreferencesKey("branch_colors:" + canonicalRepositoryPath(path))

    // Losing the colors is harmless, so unreadable ones are assigned again.
    override fun branchColorsFlow(path: String): Flow<Map<String, Int>> = flow {
        val key = colorsKey(path)
        emitAll(context.dataStore.data.map { preferences ->
            preferences[key]?.let { runCatching { Json.decodeFromString<Map<String, Int>>(it) }.getOrNull() }.orEmpty()
        })
    }.flowOn(Dispatchers.IO)

    override suspend fun saveBranchColors(path: String, colors: Map<String, Int>) {
        val key = withContext(Dispatchers.IO) { colorsKey(path) }
        context.dataStore.edit { it[key] = Json.encodeToString(colors) }
    }

    override suspend fun saveCloneDirectory(path: String?) {
        context.dataStore.edit { preferences ->
            if (path == null) preferences.remove(CLONE_DIRECTORY_KEY) else preferences[CLONE_DIRECTORY_KEY] = path
        }
    }

    override val selectedBranchFlow: Flow<String?> =
        context.dataStore.data.map { it[SELECTED_BRANCH_KEY] }

    /**
     * Adds a new repository to the persistent storage.
     *
     * This function retrieves the current list of repositories from the DataStore,
     * appends the new [repository] to the collection, and saves the serialized
     * updated list back to preferences.
     *
     * @param repository The [Repository] object to be added.
     */
    override suspend fun addRepository(repository: Repository) {
        // The uniqueness rule resolves every saved path, inside the transaction.
        withContext(Dispatchers.IO) {
            context.dataStore.edit { preferences ->
                val json = preferences[REPOSITORIES_KEY]
                val currentList = decode(json)
                requireUniqueRepository(currentList, repository)
                val newList = currentList + repository
                preferences[REPOSITORIES_KEY] = Json.encodeToString(newList)
            }
        }
    }

    /**
     * Updates an existing repository in the persistent storage.
     *
     * @param repository The [Repository] object with updated information.
     */
    override suspend fun updateRepository(repository: Repository) {
        context.dataStore.edit { preferences ->
            val json = preferences[REPOSITORIES_KEY]
            val currentList = decode(json)
            val newList = currentList.map {
                if (it.id == repository.id) repository else it
            }
            preferences[REPOSITORIES_KEY] = Json.encodeToString(newList)
        }
    }

    /**
     * Deletes a repository from the persistent storage by its unique identifier.
     *
     * This function retrieves the current list of repositories from the DataStore,
     * filters out the repository that matches the provided [id], and saves the
     * updated list back to preferences.
     *
     * @param id The unique identifier of the [Repository] to be removed.
     */
    override suspend fun deleteRepository(id: String) {
        context.dataStore.edit { preferences ->
            val json = preferences[REPOSITORIES_KEY]
            val currentList = decode(json)
            val newList = currentList.filter { it.id != id }
            preferences.remove(draftKey(id))
            preferences[REPOSITORIES_KEY] = Json.encodeToString(newList)
        }
    }

    override suspend fun saveSelectedRepo(path: String) {
        context.dataStore.edit { preferences ->
            preferences[SELECTED_REPO_KEY] = path
        }
    }

    override suspend fun saveSelectedBranch(branchName: String) {
        context.dataStore.edit { preferences ->
            preferences[SELECTED_BRANCH_KEY] = branchName
        }
    }

    override suspend fun resetSelectedRepo() {
        context.dataStore.edit { preferences ->
            preferences.remove(SELECTED_REPO_KEY)
        }
        resetSelectedBranch()
    }

    override suspend fun resetSelectedBranch() {
        context.dataStore.edit { preferences ->
            preferences.remove(SELECTED_BRANCH_KEY)
        }
    }

    private fun decode(json: String?): List<Repository> {
        if (json == null) return emptyList()
        return try {
            Json.decodeFromString<List<Repository>>(json)
        } catch (e: SerializationException) {
            throw IllegalStateException("Saved repository list is unreadable", e)
        }
    }
}
