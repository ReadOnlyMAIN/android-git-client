package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.Branch
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.LineStats
import fr.readonlymain.gitclient.data.model.MergeMethod
import fr.readonlymain.gitclient.data.model.MergeOutcome
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.RepositoryState
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitMergeTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()
    private val identity = GitConfig(name = "Test", email = "test@example.invalid")
    private val feature = Branch("feature", isLocal = true, isRemote = false, localRef = "refs/heads/feature")
    private val fixture by lazy { GitTestFixture(temporary.root) }

    /** A trunk and a feature branch one commit ahead of it; [diverged] also moves the trunk on. */
    private fun branches(diverged: Boolean = false, conflicting: Boolean = false): File {
        val directory = fixture.repository()
        Git.open(directory).use { git ->
            git.checkout().setCreateBranch(true).setName("feature").call()
            File(directory, "file.txt").writeText("feature\n")
            fixture.commit(git, "feature work")
            git.checkout().setName("trunk").call()
            if (diverged) {
                File(directory, if (conflicting) "file.txt" else "other.txt").writeText("trunk\n")
                fixture.commit(git, "trunk work")
            }
        }
        return directory
    }

    private suspend fun merge(directory: File, method: MergeMethod) =
        repository.merge(directory.path, feature, method, identity)

    private fun head(directory: File) = Git.open(directory).use { git ->
        git.log().setMaxCount(1).call().first()
    }

    @Test fun `a branch ahead is fast-forwarded unless a merge commit is asked for`() = runTest {
        val directory = branches()

        assertThat(merge(directory, MergeMethod.FAST_FORWARD).getOrThrow()).isEqualTo(MergeOutcome.FAST_FORWARDED)
        assertThat(head(directory).shortMessage).isEqualTo("feature work")
        assertThat(merge(directory, MergeMethod.MERGE_COMMIT).getOrThrow()).isEqualTo(MergeOutcome.UP_TO_DATE)
    }

    @Test fun `always merging creates a signed commit with both parents`() = runTest {
        val directory = branches()

        assertThat(merge(directory, MergeMethod.MERGE_COMMIT).getOrThrow()).isEqualTo(MergeOutcome.MERGED)

        val commit = head(directory)
        assertThat(commit.parentCount).isEqualTo(2)
        assertThat(commit.authorIdent.emailAddress).isEqualTo(identity.email)
    }

    @Test fun `diverged branches are merged, except with fast-forward only`() = runTest {
        val directory = branches(diverged = true)

        assertThat(merge(directory, MergeMethod.FAST_FORWARD_ONLY).isFailure).isTrue()
        assertThat(head(directory).shortMessage).isEqualTo("trunk work")

        assertThat(merge(directory, MergeMethod.FAST_FORWARD).getOrThrow()).isEqualTo(MergeOutcome.MERGED)
        assertThat(head(directory).parentCount).isEqualTo(2)
    }

    @Test fun `squash brings the changes in without committing`() = runTest {
        for (diverged in listOf(false, true)) {
            temporary.root.listFiles()?.forEach { it.deleteRecursively() }
            val directory = branches(diverged)
            val before = head(directory).name

            assertThat(merge(directory, MergeMethod.SQUASH).getOrThrow()).isEqualTo(MergeOutcome.SQUASHED)

            assertThat(head(directory).name).isEqualTo(before)
            assertThat(repository.getRepoStatus(directory.path).staged).containsExactly("file.txt")
            assertThat(File(directory, "file.txt").readText()).isEqualTo("feature\n")
        }
    }

    @Test fun `a merge is foreseen without touching anything`() = runTest {
        val directory = branches(diverged = true, conflicting = true)
        val before = head(directory).name

        val preview = repository.previewMerge(directory.path, feature)

        assertThat(preview.conflicts).isEqualTo(1)
        assertThat(preview.fastForward).isFalse()
        assertThat(preview.commits).isEqualTo(1)
        assertThat(preview.files).isEqualTo(1)
        assertThat(head(directory).name).isEqualTo(before)
        assertThat(repository.getRepoStatus(directory.path).conflicts).isEmpty()
    }

    @Test fun `a typed message is kept through conflicts`() = runTest {
        val directory = branches(diverged = true, conflicting = true)

        repository.merge(directory.path, feature, MergeMethod.MERGE_COMMIT, identity, "my message").getOrThrow()

        val state = repository.getMergeState(directory.path)!!
        assertThat(state.message).isEqualTo("my message")
        assertThat(state.incoming).isEqualTo(feature.name)
    }

    @Test fun `conflicts of a merge are left to be resolved`() = runTest {
        val directory = branches(diverged = true, conflicting = true)

        assertThat(merge(directory, MergeMethod.FAST_FORWARD).getOrThrow()).isEqualTo(MergeOutcome.CONFLICTS)

        assertThat(repository.getRepoStatus(directory.path).conflicts).containsExactly("file.txt")
        assertThat(repository.getMergeState(directory.path)!!.incoming).isNotEmpty()
    }

    @Test fun `conflicts undo a squash and keep unrelated work`() = runTest {
        for (method in listOf(MergeMethod.SQUASH)) {
            temporary.root.listFiles()?.forEach { it.deleteRecursively() }
            val directory = branches(diverged = true, conflicting = true)
            File(directory, "untracked.txt").writeText("mine\n")

            val failure = merge(directory, method).exceptionOrNull()

            assertThat((failure as GitOperationException).kind).isEqualTo(GitFailureKind.CONFLICT)
            assertThat(failure.message).contains("file.txt")
            assertThat(File(directory, "file.txt").readText()).isEqualTo("trunk\n")
            assertThat(File(directory, "untracked.txt").readText()).isEqualTo("mine\n")
            val status = repository.getRepoStatus(directory.path)
            assertThat(status.conflicts).isEmpty()
            assertThat(status.staged).isEmpty()
            Git.open(directory).use {
                assertThat(it.repository.repositoryState).isEqualTo(RepositoryState.SAFE)
            }
        }
    }

    @Test fun `uncommitted changes of a merged file stop the merge untouched`() = runTest {
        for (diverged in listOf(false, true)) {
            temporary.root.listFiles()?.forEach { it.deleteRecursively() }
            val directory = branches(diverged)
            File(directory, "file.txt").writeText("uncommitted\n")

            assertThat(merge(directory, MergeMethod.FAST_FORWARD).isFailure).isTrue()

            assertThat(File(directory, "file.txt").readText()).isEqualTo("uncommitted\n")
        }
    }

    @Test fun `a merge commit needs an identity`() = runTest {
        val directory = branches(diverged = true)

        assertThat(repository.merge(directory.path, feature, MergeMethod.FAST_FORWARD, GitConfig()).isFailure).isTrue()
        assertThat(head(directory).shortMessage).isEqualTo("trunk work")
    }

    @Test fun `commit details count lines and name the branch that contains the commit`() = runTest {
        val directory = branches()
        val tip = Git.open(directory).use { it.repository.resolve("feature").name }

        val outside = repository.getCommitDetails(directory.path, tip)
        merge(directory, MergeMethod.FAST_FORWARD).getOrThrow()
        val inside = repository.getCommitDetails(directory.path, tip)

        assertThat(outside.lineStats).containsExactly("file.txt", LineStats(1, 1))
        assertThat(outside.branch).isNull()
        assertThat(inside.branch).isEqualTo("trunk")
    }
}
