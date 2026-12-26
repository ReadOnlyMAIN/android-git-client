package fr.readonlymain.gitclient.transfer

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

class TransferManagerTest {
    private val key = TransferKey(TransferKind.FETCH, "/repo")

    private class RecordingHost : TransferHost {
        var started = 0
        val finished = mutableListOf<Pair<Transfer, Throwable?>>()
        override fun onTransferStarted() { started++ }
        override fun onTransferFinished(transfer: Transfer, failure: Throwable?) {
            finished += transfer to failure
        }
    }

    private val host = RecordingHost()

    private fun TestScope.manager() =
        TransferManager(host, CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob()))

    @Test
    fun `progress is published until the transfer ends`() = runTest {
        val manager = manager()
        val gate = CompletableDeferred<Unit>()
        val result = manager.start(key, "repo") { onProgress ->
            onProgress("Receiving objects", 0.5f)
            gate.await()
            Result.success(Unit)
        }

        assertThat(manager.transfers.value)
            .containsExactly(Transfer(key, "repo", "Receiving objects", 0.5f))
        gate.complete(Unit)

        assertThat(result.await().isSuccess).isTrue()
        assertThat(manager.transfers.value).isEmpty()
        assertThat(host.finished.single().second).isNull()
    }

    @Test
    fun `the same transfer is not started twice`() = runTest {
        val manager = manager()
        var runs = 0
        val operation: suspend ((String, Float) -> Unit) -> Result<Unit> = {
            runs++
            awaitCancellation()
        }

        val first = manager.start(key, "repo", operation)
        val second = manager.start(key, "repo", operation)

        assertThat(second).isSameInstanceAs(first)
        assertThat(runs).isEqualTo(1)
        assertThat(host.started).isEqualTo(1)
        manager.cancelAll()
    }

    @Test
    fun `cancelling the caller leaves the transfer running`() = runTest {
        val manager = manager()
        val transfer = manager.start<Unit>(key, "repo") { awaitCancellation() }
        val caller = launch { transfer.await() }

        caller.cancel()

        assertThat(manager.isRunning(key)).isTrue()
        manager.cancel(key)
        assertThat(manager.isRunning(key)).isFalse()
        assertThat(host.finished).isEmpty()
    }

    @Test
    fun `failures are reported to the host`() = runTest {
        val manager = manager()
        val failure = IllegalStateException("rejected")

        val result = manager.start<Unit>(key, "repo") { throw failure }.await()

        assertThat(result.exceptionOrNull()).isSameInstanceAs(failure)
        assertThat(host.finished.single().second).isSameInstanceAs(failure)
    }
}

