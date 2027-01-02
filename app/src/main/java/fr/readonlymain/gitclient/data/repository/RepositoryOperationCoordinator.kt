package fr.readonlymain.gitclient.data.repository

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import fr.readonlymain.gitclient.data.model.canonicalRepositoryPath
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RepositoryOperationCoordinator internal constructor(private val io: CoroutineDispatcher) {
    @Inject
    constructor() : this(Dispatchers.IO)

    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun <T> withRepository(path: String, operation: suspend () -> T): T {
        // Resolved for each operation, away from the caller, as links can change.
        val key = withContext(io) { canonicalRepositoryPath(path) }
        return locks.getOrPut(key) { Mutex() }.withLock { operation() }
    }
}
