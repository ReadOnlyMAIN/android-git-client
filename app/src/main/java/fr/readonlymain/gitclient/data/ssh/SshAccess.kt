package fr.readonlymain.gitclient.data.ssh

import fr.readonlymain.gitclient.data.model.HostKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import org.eclipse.jgit.transport.SshSessionFactory
import javax.inject.Inject
import javax.inject.Singleton

fun interface SshAccess {
    /** A factory holding the keys and trusted servers saved at the time of the call. */
    suspend fun sessionFactory(): SshSessionFactory

    companion object {
        /** No key and no trusted server: SSH remotes are refused. */
        val None = SshAccess { JschSessionFactory(emptyList(), emptyList()) {} }
    }
}

@Singleton
class SavedSshAccess @Inject constructor(private val store: SshStore) : SshAccess {
    private val unknown = MutableStateFlow<HostKey?>(null)

    /** The server waiting for the user to accept or reject its identity. */
    val unknownHost = unknown.asStateFlow()

    override suspend fun sessionFactory(): SshSessionFactory =
        JschSessionFactory(store.keysFlow.first(), store.hostsFlow.first()) { unknown.value = it }

    suspend fun trust(host: HostKey) {
        store.trustHost(host)
        unknown.value = null
    }

    fun reject() {
        unknown.value = null
    }
}
