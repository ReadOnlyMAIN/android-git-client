package fr.readonlymain.gitclient.data.preferences

import kotlinx.coroutines.flow.flowOf
import fr.readonlymain.gitclient.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow

interface ThemePreferences {
    fun getTheme(): Flow<ThemeMode>
    suspend fun setTheme(mode: ThemeMode)

    /** Whether commit author pictures may be requested from GitHub and Gravatar. */
    fun getShowAvatars(): Flow<Boolean>
    suspend fun setShowAvatars(show: Boolean)

    /** Whether the graph of all branches draws dots instead of author pictures. */
    fun getCompactGraph(): Flow<Boolean> = flowOf(false)
    suspend fun setCompactGraph(compact: Boolean) {}
}
