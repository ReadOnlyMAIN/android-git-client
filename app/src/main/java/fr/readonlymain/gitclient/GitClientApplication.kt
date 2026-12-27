package fr.readonlymain.gitclient

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import fr.readonlymain.gitclient.data.preferences.SyncPreferences
import fr.readonlymain.gitclient.sync.FetchJobService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GitClientApplication : Application() {
    @Inject lateinit var syncPreferences: SyncPreferences

    override fun onCreate() {
        super.onCreate()
        MainScope().launch {
            // Unreadable preferences are reported by the settings screen.
            syncPreferences.syncSettingsFlow.flowOn(Dispatchers.IO).catch { }
                .collect { FetchJobService.schedule(this@GitClientApplication, it) }
        }
    }
}
