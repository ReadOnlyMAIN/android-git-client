package fr.readonlymain.gitclient.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.readonlymain.gitclient.data.model.FetchInterval
import fr.readonlymain.gitclient.data.model.SyncSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class DataStoreSyncPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) : SyncPreferences {
    private val onOpen = booleanPreferencesKey("fetch_on_open")
    private val interval = stringPreferencesKey("fetch_interval")
    private val unmeteredOnly = booleanPreferencesKey("fetch_unmetered_only")

    override val syncSettingsFlow: Flow<SyncSettings> = context.dataStore.data.map { values ->
        SyncSettings(
            fetchOnOpen = values[onOpen] ?: false,
            interval = FetchInterval.entries.find { it.name == values[interval] } ?: FetchInterval.OFF,
            unmeteredOnly = values[unmeteredOnly] ?: true
        )
    }.distinctUntilChanged()

    override suspend fun setSyncSettings(settings: SyncSettings) {
        context.dataStore.edit { values ->
            values[onOpen] = settings.fetchOnOpen
            values[interval] = settings.interval.name
            values[unmeteredOnly] = settings.unmeteredOnly
        }
    }
}
