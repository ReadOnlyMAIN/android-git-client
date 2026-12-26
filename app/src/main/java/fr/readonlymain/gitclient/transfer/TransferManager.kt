package fr.readonlymain.gitclient.transfer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Owns long-running network operations, so that they outlive the screen that started them.
 * [start] and [cancel] must be called from the main thread; progress may come from any thread.
 */
class TransferManager(
    private val host: TransferHost = TransferHost.None,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val state = MutableStateFlow<List<Transfer>>(emptyList())
    val transfers: StateFlow<List<Transfer>> = state.asStateFlow()

    private val running = mutableMapOf<TransferKey, Deferred<Result<*>>>()

    fun isRunning(key: TransferKey): Boolean = state.value.any { it.key == key }

    /**
     * Runs [operation], unless a transfer with the same [key] is already running,
     * in which case that one is returned. Cancelling the caller does not cancel the transfer.
     */
    @Suppress("UNCHECKED_CAST")
    fun <T> start(
        key: TransferKey,
        label: String,
        operation: suspend (onProgress: (String, Float) -> Unit) -> Result<T>
    ): Deferred<Result<T>> {
        running[key]?.let { return it as Deferred<Result<T>> }

        var failure: Throwable? = null
        val deferred = scope.async(start = CoroutineStart.LAZY) {
            val result = try {
                operation { task, progress -> report(key, task, progress) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            failure = result.exceptionOrNull()
            result
        }
        running[key] = deferred
        state.update { it + Transfer(key, label) }
        deferred.invokeOnCompletion { cause ->
            running.remove(key)
            val finished = state.value.find { it.key == key }
            state.update { list -> list.filterNot { it.key == key } }
            // A cancellation was asked for by the user: there is nothing to report.
            if (finished != null && cause !is CancellationException) {
                host.onTransferFinished(finished, cause ?: failure)
            }
        }
        host.onTransferStarted()
        deferred.start()
        return deferred
    }

    fun cancel(key: TransferKey) {
        running[key]?.cancel()
    }

    fun cancelAll() {
        running.values.toList().forEach { it.cancel() }
    }

    private fun report(key: TransferKey, task: String, progress: Float) {
        state.update { list ->
            list.map { if (it.key == key) it.copy(task = task, progress = progress) else it }
        }
    }
}
