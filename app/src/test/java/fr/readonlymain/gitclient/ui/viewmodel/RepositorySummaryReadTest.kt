package fr.readonlymain.gitclient.ui.viewmodel

import java.nio.file.Files
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import fr.readonlymain.gitclient.data.repository.GitRepository
import fr.readonlymain.gitclient.data.repository.FakeGitRepository
import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.Repository
import fr.readonlymain.gitclient.data.model.RepositorySummary
import fr.readonlymain.gitclient.data.preferences.FakeCredentialsPreferences
import fr.readonlymain.gitclient.data.preferences.FakeRepositoriesPreferences
import fr.readonlymain.gitclient.data.repository.DefaultGitRepository
import fr.readonlymain.gitclient.data.repository.RepositoryOperationCoordinator
import fr.readonlymain.gitclient.data.repository.SerializedGitRepository
import fr.readonlymain.gitclient.transfer.TransferManager
import fr.readonlymain.gitclient.util.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.util.SystemReader
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** The list of repositories against real temporary repositories. */
@OptIn(ExperimentalCoroutinesApi::class)
class RepositorySummaryReadTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()
    @get:Rule val temporary = TemporaryFolder()

    @Test fun `each repository is opened once for its summary`() = runBlocking {
        val repositories = List(3) { index ->
            val directory = temporary.newFolder("repo$index")
            Git.init().setDirectory(directory).setInitialBranch("trunk").call().close()
            File(directory, "new.txt").writeText("new\n")
            Repository(name = "repo$index", localPath = directory.canonicalPath)
        }
        val viewModel = viewModel(SerializedGitRepository(DefaultGitRepository(), RepositoryOperationCoordinator()))

        val opens = countRepositoryOpens {
            viewModel.refreshSummaries(repositories)
            withTimeout(30_000) { while (viewModel.summaries.size < repositories.size) delay(10) }
        }

        assertThat(viewModel.summaries.values.toSet()).containsExactly(RepositorySummary("trunk", 0, 0, 1))
        assertThat(opens).isEqualTo(repositories.size)
    }

    @Test fun `summaries are published one by one and unreadable repositories have none`() = runBlocking {
        val held = CompletableDeferred<Unit>()
        val reads = mutableListOf<String>()
        val viewModel = viewModel(object : GitRepository by FakeGitRepository() {
            override suspend fun readSummary(repoPath: String): Result<RepositorySummary> {
                reads += repoPath
                if (repoPath == "/held") held.await()
                return if (repoPath == "/broken") Result.failure(IllegalStateException("unreadable"))
                else Result.success(summary)
            }
        })
        val repositories = listOf("/first", "/held", "/broken").map { Repository(id = it, localPath = it) }

        viewModel.refreshSummaries(repositories)
        withTimeout(30_000) { while ("/held" !in reads) delay(10) }
        assertThat(viewModel.summaries.keys).containsExactly("/first")

        held.complete(Unit)
        withTimeout(30_000) { while (reads.size < 3) delay(10) }
        assertThat(viewModel.summaries.keys).containsExactly("/first", "/held")
        assertThat(reads).containsExactly("/first", "/held", "/broken").inOrder()
    }

    @Test fun `a new list cancels the reads of the former one`() = runBlocking {
        val held = CompletableDeferred<Unit>()
        var cancelled = false
        val reads = mutableListOf<String>()
        val viewModel = viewModel(object : GitRepository by FakeGitRepository() {
            override suspend fun readSummary(repoPath: String): Result<RepositorySummary> {
                reads += repoPath
                if (repoPath == "/held") try {
                    held.await()
                } catch (e: CancellationException) {
                    cancelled = true
                    throw e
                }
                return Result.success(summary)
            }
        })
        val old = Repository(id = "held", localPath = "/held")
        val never = Repository(id = "never", localPath = "/never")
        val new = Repository(id = "new", localPath = "/new")

        viewModel.refreshSummaries(listOf(old, never))
        withTimeout(30_000) { while ("/held" !in reads) delay(10) }
        viewModel.refreshSummaries(listOf(new))
        withTimeout(30_000) { while (viewModel.summaries.isEmpty()) delay(10) }
        held.complete(Unit)

        assertThat(cancelled).isTrue()
        assertThat(viewModel.summaries.keys).containsExactly("new")
        assertThat(reads).containsExactly("/held", "/new").inOrder()
    }

    @Test fun `the open repository is recognized through a link`() = runBlocking {
        val directory = temporary.newFolder("target").canonicalFile
        val link = File(temporary.root, "link")
        Files.createSymbolicLink(link.toPath(), directory.toPath())
        val viewModel = viewModel(FakeGitRepository())
        val linked = Repository(localPath = link.absolutePath)

        viewModel.refreshSummaries(listOf(linked))
        withTimeout(30_000) { while (viewModel.summaries.isEmpty()) delay(10) }

        assertThat(viewModel.isOpen(linked, directory.path)).isTrue()
        assertThat(viewModel.isOpen(linked, null)).isFalse()
        assertThat(viewModel.isOpen(linked, directory.path + "-other")).isFalse()
    }

    private val summary = RepositorySummary("trunk", 0, 0, 0)

    private fun viewModel(repository: GitRepository) = RepositoriesViewModel(
        repository, FakeRepositoriesPreferences(), FakeCredentialsPreferences(), TransferManager()
    )

    /** Counts the configurations that the constructor of a JGit repository asks for, one each time. */
    private suspend fun countRepositoryOpens(block: suspend () -> Unit): Int {
        val original = SystemReader.getInstance()
        val opens = AtomicInteger()
        SystemReader.setInstance(object : SystemReader.Delegate(original) {
            override fun getUserConfig() = original.userConfig.also {
                val caller = Throwable().stackTrace.getOrNull(1)
                if (caller?.className?.endsWith(".FileRepository") == true && caller.methodName == "<init>") {
                    opens.incrementAndGet()
                }
            }
        })
        try {
            block()
        } finally {
            SystemReader.setInstance(original)
        }
        return opens.get()
    }
}
