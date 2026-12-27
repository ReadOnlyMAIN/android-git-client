package fr.readonlymain.gitclient.data.ssh

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.readonlymain.gitclient.data.model.HostKey
import fr.readonlymain.gitclient.data.model.SshKey
import fr.readonlymain.gitclient.data.preferences.AndroidKeystoreCredentialCipher
import fr.readonlymain.gitclient.data.preferences.CredentialStorageException
import fr.readonlymain.gitclient.data.preferences.dataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** Private keys are encrypted with the Android Keystore; server identities are public. */
class DataStoreSshStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cipher: AndroidKeystoreCredentialCipher
) : SshStore {
    private val keys = stringPreferencesKey("ssh_keys_encrypted")
    private val hosts = stringPreferencesKey("ssh_known_hosts")

    override val keysFlow: Flow<List<SshKey>> =
        context.dataStore.data.map { decodeKeys(it[keys]) }.flowOn(Dispatchers.IO)

    override val hostsFlow: Flow<List<HostKey>> =
        context.dataStore.data.map { decodeHosts(it[hosts]) }.flowOn(Dispatchers.IO)

    override suspend fun addKey(key: SshKey) = updateKeys { it + key }

    override suspend fun deleteKey(id: String) = updateKeys { list -> list.filter { it.id != id } }

    override suspend fun trustHost(host: HostKey) = updateHosts { list ->
        list.filterNot { it.host == host.host && it.type == host.type } + host
    }

    override suspend fun forgetHost(host: HostKey) = updateHosts { it - host }

    private suspend fun updateKeys(transform: (List<SshKey>) -> List<SshKey>) {
        context.dataStore.edit { values ->
            values[keys] = cipher.encrypt(Json.encodeToString(transform(decodeKeys(values[keys]))))
        }
    }

    private suspend fun updateHosts(transform: (List<HostKey>) -> List<HostKey>) {
        context.dataStore.edit { values ->
            values[hosts] = Json.encodeToString(transform(decodeHosts(values[hosts])))
        }
    }

    private fun decodeKeys(payload: String?): List<SshKey> {
        if (payload == null) return emptyList()
        return try {
            Json.decodeFromString(cipher.decrypt(payload))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw CredentialStorageException("Cannot read saved SSH keys", e)
        }
    }

    private fun decodeHosts(payload: String?): List<HostKey> =
        if (payload == null) emptyList() else Json.decodeFromString(payload)
}
