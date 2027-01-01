package fr.readonlymain.gitclient.ui.viewmodel

import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.UiText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.readonlymain.gitclient.data.model.HostKey
import fr.readonlymain.gitclient.data.model.SshKey
import fr.readonlymain.gitclient.data.model.UiEvent
import fr.readonlymain.gitclient.data.ssh.SshStore
import fr.readonlymain.gitclient.data.ssh.generateSshKey
import fr.readonlymain.gitclient.data.ssh.importSshKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** What the screen needs of a key: the private part stays out of the UI. */
data class SshKeySummary(val id: String, val name: String, val host: String, val publicKey: String)

@HiltViewModel
class SshViewModel @Inject constructor(private val store: SshStore) : ViewModel() {
    private val events = Channel<UiEvent>(Channel.BUFFERED)
    val uiEvent = events.receiveAsFlow()

    val keys = kotlinx.coroutines.flow.flow {
        store.keysFlow.collect { saved -> emit(saved.map { SshKeySummary(it.id, it.name, it.host, it.publicKey) }) }
    }.catch { report(R.string.error_read_ssh_keys) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hosts = store.hostsFlow.catch { report(R.string.error_read_ssh_hosts) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun generate(name: String, host: String, onSuccess: (SshKeySummary) -> Unit) =
        save(R.string.error_generate_ssh_key, onSuccess) { generateSshKey(name.trim(), host.trim()) }

    fun import(name: String, host: String, privateKey: String, passphrase: String, onSuccess: (SshKeySummary) -> Unit) =
        save(R.string.error_import_ssh_key, onSuccess) {
            importSshKey(name.trim(), host.trim(), privateKey, passphrase)
        }

    fun delete(id: String) = write(R.string.error_delete_ssh_key) { store.deleteKey(id) }

    fun forget(host: HostKey) = write(R.string.error_forget_ssh_host) { store.forgetHost(host) }

    private fun save(failure: Int, onSuccess: (SshKeySummary) -> Unit, create: () -> SshKey) = write(failure) {
        val key = withContext(Dispatchers.Default) { create() }
        store.addKey(key)
        onSuccess(SshKeySummary(key.id, key.name, key.host, key.publicKey))
    }

    private fun write(failure: Int, action: suspend () -> Unit) = viewModelScope.launch {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Exception payloads can contain key material.
            report(failure)
        }
    }

    private suspend fun report(message: Int) = events.send(UiEvent.Error(UiText.Res(message)))
}
