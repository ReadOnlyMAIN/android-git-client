package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.CommitStatus
import fr.readonlymain.gitclient.data.model.GitConfig
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.transport.RefSpec
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitWorkflowRegressionTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()
    private val author = GitConfig(name = "Test", email = "test@example.invalid")
    private val fixture by lazy { GitTestFixture(temporary.root) }

    /** A clone of a remote that also has a "feature/x" branch changing file.txt. */
    private fun setUp(): Pair<File, File> {
        val (remote, seed) = fixture.remoteWithSeed()
        Git.open(seed).use { git ->
            git.checkout().setCreateBranch(true).setName("feature/x").call()
            File(seed, "file.txt").writeText("feature\n")
            fixture.commit(git, "feature")
            git.push().setRemote("origin").setRefSpecs(RefSpec("refs/heads/feature/x:refs/heads/feature/x")).call()
        }
        return remote to fixture.clone(remote, "work")
    }

    private suspend fun branch(directory: File, name: String) =
        repository.getBranches(directory.path).getOrThrow().single { it.name == name }

    private suspend fun createConflict(): File {
        val (remote, work) = setUp()
        val other = fixture.clone(remote, "other")
        Git.open(other).use {
            File(other, "file.txt").writeText("theirs\n")
            File(other, "added.txt").writeText("added\n")
            fixture.commit(it, "theirs")
        }
        repository.push(other.path, emptyList()).getOrThrow()
        Git.open(work).use {
            File(work, "file.txt").writeText("ours\n")
            fixture.commit(it, "ours")
        }
        File(work, "untouched.txt").writeText("keep me")
        val failure = repository.pull(work.path, emptyList(), GitConfig(name = "Test", email = "test@example.invalid")).exceptionOrNull() as GitOperationException
        assertThat(failure.kind).isEqualTo(GitFailureKind.CONFLICT)
        return work
    }

    @Test fun `failed checkout of a remote branch leaves no local branch and can be retried`() = runTest {
        val (_, work) = setUp()
        File(work, "file.txt").writeText("dirty\n")
        val remoteOnly = branch(work, "feature/x")

        assertThat(repository.checkoutBranch(work.path, remoteOnly).isFailure).isTrue()
        assertThat(branch(work, "feature/x").isLocal).isFalse()

        File(work, "file.txt").writeText("initial\n")
        assertThat(repository.checkoutBranch(work.path, remoteOnly).getOrThrow()).isEqualTo("feature/x")
        assertThat(repository.getTrackingStatus(work.path, "feature/x").getOrThrow()).isEqualTo(0 to 0)
    }

    @Test fun `checkout with a stale remote-only entry uses the existing local branch`() = runTest {
        val (_, work) = setUp()
        val stale = branch(work, "feature/x")
        repository.checkoutBranch(work.path, stale).getOrThrow()
        repository.checkoutBranch(work.path, branch(work, "trunk")).getOrThrow()

        assertThat(repository.checkoutBranch(work.path, stale).getOrThrow()).isEqualTo("feature/x")
    }

    @Test fun `first push publishes the branch and records its upstream`() = runTest {
        val (remote, work) = setUp()
        repository.createBranch(work.path, "brand-new", branch(work, "trunk")).getOrThrow()
        repository.checkoutBranch(work.path, branch(work, "brand-new")).getOrThrow()
        Git.open(work).use {
            File(work, "new.txt").writeText("new")
            fixture.commit(it, "new")
        }
        assertThat(repository.getTrackingStatus(work.path, "brand-new").getOrThrow()).isEqualTo(1 to 0)

        repository.push(work.path, emptyList()).getOrThrow()

        Git.open(remote).use { assertThat(it.repository.resolve("refs/heads/brand-new")).isNotNull() }
        Git.open(work).use {
            assertThat(it.repository.config.getString("branch", "brand-new", "merge"))
                .isEqualTo("refs/heads/brand-new")
        }
        assertThat(repository.getTrackingStatus(work.path, "brand-new").getOrThrow()).isEqualTo(0 to 0)
    }

    @Test fun `branch created from a differently named remote branch does not track it`() = runTest {
        val (_, work) = setUp()
        repository.createBranch(work.path, "copy", branch(work, "feature/x")).getOrThrow()

        Git.open(work).use { assertThat(it.repository.config.getString("branch", "copy", "merge")).isNull() }
    }

    @Test fun `fetch removes branches deleted on the remote`() = runTest {
        val (remote, work) = setUp()
        Git.open(remote).use { it.branchDelete().setBranchNames("refs/heads/feature/x").setForce(true).call() }

        repository.fetch(work.path, emptyList()).getOrThrow()

        assertThat(repository.getBranches(work.path).getOrThrow().map { it.name }).containsExactly("trunk")
    }

    @Test fun `conflicts are reported and stage all leaves them unresolved`() = runTest {
        val work = createConflict()

        repository.stageAll(work.path).getOrThrow()
        val status = repository.getRepoStatus(work.path)

        assertThat(status.conflicts).containsExactly("file.txt")
        assertThat(status.operationInProgress).isTrue()
        assertThat(repository.commit(work.path, author, "merge").isFailure).isTrue()
    }

    @Test fun `resolved conflict can be committed even when it keeps our version`() = runTest {
        val work = createConflict()
        File(work, "file.txt").writeText("ours\n")

        repository.stageFiles(work.path, listOf("file.txt")).getOrThrow()
        repository.commit(work.path, author, "merge").getOrThrow()

        assertThat(repository.getRepoStatus(work.path).operationInProgress).isFalse()
    }

    @Test fun `unstage all keeps the merge in progress`() = runTest {
        val work = createConflict()

        repository.unstageFiles(work.path, null).getOrThrow()

        assertThat(repository.getRepoStatus(work.path).operationInProgress).isTrue()
    }

    @Test fun `abort restores the branch and keeps unrelated files`() = runTest {
        val work = createConflict()

        repository.abortOperation(work.path).getOrThrow()

        val status = repository.getRepoStatus(work.path)
        assertThat(status.operationInProgress).isFalse()
        assertThat(status.conflicts).isEmpty()
        assertThat(status.staged).isEmpty()
        assertThat(status.unstaged).containsExactly("untouched.txt")
        assertThat(File(work, "file.txt").readText()).isEqualTo("ours\n")
        assertThat(File(work, "added.txt").exists()).isFalse()
    }

    @Test fun `history is limited and keeps commit status`() = runTest {
        val (_, work) = setUp()
        Git.open(work).use {
            repeat(3) { index ->
                File(work, "n.txt").writeText("$index")
                fixture.commit(it, "local $index")
            }
        }

        assertThat(repository.getCommits(work.path, "trunk", 2).map { it.status })
            .containsExactly(CommitStatus.LOCAL_ONLY, CommitStatus.LOCAL_ONLY)
        val all = repository.getCommits(work.path, "trunk")
        assertThat(all).hasSize(4)
        assertThat(all.last().status).isEqualTo(CommitStatus.SYNCED)
        assertThat(repository.readWorkspace(work.path, 2).commits).hasSize(2)
    }

    @Test fun `history marks commits that exist only on the remote`() = runTest {
        val (remote, work) = setUp()
        val other = fixture.clone(remote, "other")
        Git.open(other).use {
            File(other, "r.txt").writeText("r")
            fixture.commit(it, "remote")
        }
        repository.push(other.path, emptyList()).getOrThrow()
        repository.fetch(work.path, emptyList()).getOrThrow()

        assertThat(repository.getCommits(work.path, "trunk").map { it.status })
            .containsExactly(CommitStatus.REMOTE_ONLY, CommitStatus.SYNCED).inOrder()
    }
}
