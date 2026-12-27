package fr.readonlymain.gitclient.data.ssh

import fr.readonlymain.gitclient.data.model.HostKey
import fr.readonlymain.gitclient.data.model.SshKey
import kotlinx.coroutines.flow.Flow

interface SshStore {
    val keysFlow: Flow<List<SshKey>>
    val hostsFlow: Flow<List<HostKey>>

    suspend fun addKey(key: SshKey)
    suspend fun deleteKey(id: String)
    suspend fun trustHost(host: HostKey)
    suspend fun forgetHost(host: HostKey)
}
