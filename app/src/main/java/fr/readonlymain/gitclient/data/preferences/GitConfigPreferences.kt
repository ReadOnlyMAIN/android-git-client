package fr.readonlymain.gitclient.data.preferences

import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.MergeMethod
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.Flow

interface GitConfigPreferences {
    val gitConfigurationFlow: Flow<GitConfig>

    suspend fun setGitConfig(config: GitConfig)

    /** The method offered first when merging a branch. */
    val mergeMethodFlow: Flow<MergeMethod> get() = flowOf(MergeMethod.FAST_FORWARD)
    suspend fun setMergeMethod(method: MergeMethod) {}
}