package fr.readonlymain.gitclient.ui.viewmodel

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
    }.catch { report("Cannot read saved SSH keys") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hosts = store.hostsFlow.catch { report("Cannot read trusted SSH servers") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun generate(name: String, host: String, onSuccess: () -> Unit) =
        save("Cannot generate the SSH key", onSuccess) { generateSshKey(name.trim(), host.trim()) }

    fun import(name: String, host: String, privateKey: String, passphrase: String, onSuccess: () -> Unit) =
        save("Cannot import the SSH key. Use an RSA or ECDSA private key and its passphrase.", onSuccess) {
            importSshKey(name.trim(), host.trim(), privateKey, passphrase)
        }

    fun delete(id: String) = write("Cannot delete the SSH key") { store.deleteKey(id) }

    fun forget(host: HostKey) = write("Cannot forget the SSH server") { store.forgetHost(host) }

    private fun save(failure: String, onSuccess: () -> Unit, create: () -> SshKey) = write(failure) {
        store.addKey(withContext(Dispatchers.Default) { create() })
        onSuccess()
    }

    private fun write(failure: String, action: suspend () -> Unit) = viewModelScope.launch {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Exception payloads can contain key material.
            report(failure)
        }
    }

    private suspend fun report(message: String) = events.send(UiEvent.Error(message))
}
