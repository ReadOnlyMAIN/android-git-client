package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.UiText
import fr.readonlymain.gitclient.data.model.SyncSettings
import fr.readonlymain.gitclient.data.preferences.SyncPreferences
import fr.readonlymain.gitclient.data.model.DEFAULT_PROVIDER_URL
import fr.readonlymain.gitclient.data.model.isValidProviderUrl
import kotlinx.coroutines.flow.first
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.GitCredential
import fr.readonlymain.gitclient.data.model.MergeMethod
import fr.readonlymain.gitclient.data.model.UiEvent
import fr.readonlymain.gitclient.data.preferences.CredentialsPreferences
import fr.readonlymain.gitclient.data.preferences.GitConfigPreferences
import fr.readonlymain.gitclient.data.preferences.ThemePreferences
import fr.readonlymain.gitclient.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/** Only public metadata is exposed to Compose, never saved credential tokens. */
data class CredentialSummary(
    val id: String,
    val accountName: String,
    val username: String,
    val providerUrl: String = DEFAULT_PROVIDER_URL
)

/** What the credential form returns; a null [id] is a new credential. */
data class CredentialDraft(
    val id: String?,
    val accountName: String,
    val username: String,
    /** Blank when editing keeps the saved token. */
    val token: String,
    val providerUrl: String
)

data class SettingsUiState(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val gitConfig: GitConfig = GitConfig(),
    val credentials: List<CredentialSummary> = emptyList(),
    val credentialsReadable: Boolean = false,
    val isSaving: Boolean = false,
    /** Null until read: no picture must be requested before knowing the user's choice. */
    val showAvatars: Boolean? = null,
    val sync: SyncSettings = SyncSettings(),
    val compactGraph: Boolean = false,
    val mergeMethod: MergeMethod = MergeMethod.FAST_FORWARD
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val credentialsPreferences: CredentialsPreferences,
    private val gitConfigPreferences: GitConfigPreferences,
    private val themePreferences: ThemePreferences,
    private val syncPreferences: SyncPreferences
) : ViewModel() {
    private val state = MutableStateFlow(SettingsUiState())
    val uiState = state.asStateFlow()
    private val events = Channel<UiEvent>(Channel.BUFFERED)
    val uiEvent = events.receiveAsFlow()
    private val writes = Mutex()
    private val observers = mutableListOf<Job>()

    init { reload() }

    fun reload() {
        observers.forEach { it.cancel() }
        observers.clear()
        state.update { it.copy(credentialsReadable = false) }
        observe(credentialsPreferences.credentialsFlow, R.string.error_read_saved_credentials, {
            state.update { it.copy(credentialsReadable = false) }
        }) { credentials ->
            state.update { it.copy(credentialsReadable = true, credentials = credentials.map { item ->
                CredentialSummary(item.id, item.accountName, item.username, item.providerUrl)
            }) }
        }
        observe(gitConfigPreferences.gitConfigurationFlow, R.string.error_read_git_configuration) { config ->
            state.update { it.copy(gitConfig = config) }
        }
        observe(gitConfigPreferences.mergeMethodFlow, R.string.error_read_git_configuration) { method ->
            state.update { it.copy(mergeMethod = method) }
        }
        observe(syncPreferences.syncSettingsFlow, R.string.error_read_synchronization_settings) { sync ->
            state.update { it.copy(sync = sync) }
        }
        observe(themePreferences.getTheme(), R.string.error_read_theme_preferences) { theme ->
            state.update { it.copy(theme = theme) }
        }
        observe(themePreferences.getCompactGraph(), R.string.error_read_theme_preferences) { compact ->
            state.update { it.copy(compactGraph = compact) }
        }
        observe(themePreferences.getShowAvatars(), R.string.error_read_avatar_preference) { show ->
            state.update { it.copy(showAvatars = show) }
        }
    }

    private fun <T> observe(flow: Flow<T>, failure: Int, onFailure: () -> Unit = {}, accept: (T) -> Unit) {
        observers += viewModelScope.launch {
            try {
                flow.collect { accept(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onFailure()
                // Exception payloads can contain sensitive data; never expose them here.
                events.send(UiEvent.Error(UiText.Res(failure)))
            }
        }
    }

    fun setSyncSettings(settings: SyncSettings) =
        write(R.string.error_save_synchronization_settings) { syncPreferences.setSyncSettings(settings) }

    fun addCredential(name: String, username: String, token: String, onSuccess: () -> Unit = {}) =
        saveCredential(CredentialDraft(null, name, username, token, DEFAULT_PROVIDER_URL), onSuccess)

    fun saveCredential(draft: CredentialDraft, onSuccess: () -> Unit = {}) =
        write(R.string.error_save_git_credential, onSuccess) {
            check(state.value.credentialsReadable)
            val provider = draft.providerUrl.trim()
            require(draft.accountName.isNotBlank() && draft.username.isNotBlank() && isValidProviderUrl(provider))
            if (draft.id == null) {
                require(draft.token.isNotBlank())
                credentialsPreferences.addCredential(
                    GitCredential(
                        accountName = draft.accountName, username = draft.username,
                        token = draft.token, providerUrl = provider
                    )
                )
            } else {
                val saved = credentialsPreferences.credentialsFlow.first().first { it.id == draft.id }
                // A saved token is never redirected to another address without being typed again.
                require(draft.token.isNotBlank() || provider == saved.providerUrl)
                credentialsPreferences.updateCredential(
                    saved.copy(
                        accountName = draft.accountName, username = draft.username,
                        token = draft.token.ifBlank { saved.token }, providerUrl = provider
                    )
                )
            }
        }

    fun deleteCredential(id: String) = write(R.string.error_delete_git_credential) {
        check(state.value.credentialsReadable)
        credentialsPreferences.deleteCredential(id)
    }

    fun setGitConfig(name: String, email: String, onSuccess: () -> Unit = {}) =
        write(R.string.error_save_git_configuration, onSuccess) {
            require(name.isNotBlank() && email.isNotBlank())
            gitConfigPreferences.setGitConfig(state.value.gitConfig.copy(name = name, email = email))
        }

    fun setMergeMethod(method: MergeMethod) =
        write(R.string.error_save_git_configuration) { gitConfigPreferences.setMergeMethod(method) }

    fun setTheme(theme: ThemeMode) = write(R.string.error_save_theme_preference) { themePreferences.setTheme(theme) }

    fun setCompactGraph(compact: Boolean) =
        write(R.string.error_save_theme_preference) { themePreferences.setCompactGraph(compact) }

    fun setShowAvatars(show: Boolean) =
        write(R.string.error_save_avatar_preference) { themePreferences.setShowAvatars(show) }

    private fun write(failure: Int, onSuccess: () -> Unit = {}, action: suspend () -> Unit): Job =
        viewModelScope.launch {
            writes.withLock {
                state.update { it.copy(isSaving = true) }
                try {
                    action()
                    onSuccess()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    events.send(UiEvent.Error(UiText.Res(failure)))
                } finally {
                    state.update { it.copy(isSaving = false) }
                }
            }
        }
}
