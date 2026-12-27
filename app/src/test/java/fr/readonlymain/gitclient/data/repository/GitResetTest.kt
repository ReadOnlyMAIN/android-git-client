package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.ResetMode
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitResetTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()

    /** Two commits, the second one only on the current branch. */
    private fun history(): Pair<File, String> {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository()
        val first = Git.open(directory).use { git ->
            val first = git.repository.resolve("HEAD").name
            File(directory, "file.txt").writeText("second\n")
            File(directory, "added.txt").writeText("added\n")
            fixture.commit(git, "second")
            first
        }
        return directory to first
    }

    @Test fun `preview counts what leaves the branch and hard reset applies it`() = runTest {
        val (directory, first) = history()
        File(directory, "file.txt").writeText("uncommitted\n")

        val preview = repository.getResetPreview(directory.path, first)

        assertThat(preview.removedCommits).isEqualTo(1)
        assertThat(preview.lostCommits).isEqualTo(1)
        assertThat(preview.changedFiles).isEqualTo(1)
        repository.reset(directory.path, preview, ResetMode.HARD).getOrThrow()
        assertThat(File(directory, "file.txt").readText()).isEqualTo("initial\n")
        assertThat(File(directory, "added.txt").exists()).isFalse()
    }

    @Test fun `soft and mixed resets keep the files`() = runTest {
        val (directory, first) = history()

        repository.reset(directory.path, repository.getResetPreview(directory.path, first), ResetMode.SOFT).getOrThrow()
        assertThat(repository.getRepoStatus(directory.path).staged).containsExactly("file.txt", "added.txt")

        repository.reset(directory.path, repository.getResetPreview(directory.path, first), ResetMode.MIXED).getOrThrow()
        assertThat(repository.getRepoStatus(directory.path).staged).isEmpty()
        assertThat(File(directory, "file.txt").readText()).isEqualTo("second\n")
    }

    @Test fun `a commit kept by another branch is not reported as lost`() = runTest {
        val (directory, first) = history()
        Git.open(directory).use { it.branchCreate().setName("backup").call() }

        assertThat(repository.getResetPreview(directory.path, first).lostCommits).isEqualTo(0)
    }

    @Test fun `a stale preview and an overwritten untracked file are refused`() = runTest {
        val (directory, first) = history()
        val second = Git.open(directory).use { it.repository.resolve("HEAD").name }
        val stale = repository.getResetPreview(directory.path, first)
        File(directory, "file.txt").writeText("edited since\n")
        assertThat(repository.reset(directory.path, stale, ResetMode.HARD).isFailure).isTrue()
        assertThat(File(directory, "file.txt").readText()).isEqualTo("edited since\n")

        Git.open(directory).use { it.reset().setMode(org.eclipse.jgit.api.ResetCommand.ResetType.HARD).setRef(first).call() }
        File(directory, "added.txt").writeText("untracked\n")
        val preview = repository.getResetPreview(directory.path, second)
        assertThat(preview.overwrittenFiles).containsExactly("added.txt")
        assertThat(repository.reset(directory.path, preview, ResetMode.HARD).isFailure).isTrue()
        assertThat(File(directory, "added.txt").readText()).isEqualTo("untracked\n")
    }
}
