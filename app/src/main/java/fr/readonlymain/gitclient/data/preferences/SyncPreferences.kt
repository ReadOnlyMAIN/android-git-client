package fr.readonlymain.gitclient.data.preferences

import fr.readonlymain.gitclient.data.model.SyncSettings
import kotlinx.coroutines.flow.Flow

interface SyncPreferences {
    val syncSettingsFlow: Flow<SyncSettings>
    suspend fun setSyncSettings(settings: SyncSettings)
}
