package fr.readonlymain.gitclient.data.preferences

import fr.readonlymain.gitclient.data.model.SyncSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSyncPreferences : SyncPreferences {
    private val settings = MutableStateFlow(SyncSettings())
    override val syncSettingsFlow: Flow<SyncSettings> = settings

    override suspend fun setSyncSettings(settings: SyncSettings) {
        this.settings.value = settings
    }
}
