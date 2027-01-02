package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.RepositorySummary
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RepositorySummaryTest {
    @get:Rule val temporary = TemporaryFolder()

    private lateinit var fixture: GitTestFixture
    private val repository = DefaultGitRepository()

    @Before fun setup() {
        fixture = GitTestFixture(temporary.root)
    }

    @Test fun `a branch without a remote has nothing to push or pull`() = runBlocking {
        val work = fixture.repository()
        File(work, "file.txt").writeText("changed\n")
        File(work, "new.txt").writeText("new\n")

        assertThat(repository.readSummary(work.path).getOrThrow())
            .isEqualTo(RepositorySummary("trunk", 0, 0, 2))
    }

    @Test fun `a tracked branch counts the commits on both sides`() = runBlocking {
        val (remote, seed) = fixture.remoteWithSeed()
        val work = fixture.clone(remote, "clone")
        Git.open(seed).use { git ->
            File(seed, "theirs.txt").writeText("theirs\n")
            fixture.commit(git, "theirs")
            git.push().setRemote("origin").call()
        }
        Git.open(work).use { git ->
            git.fetch().call()
            repeat(2) {
                File(work, "ours$it.txt").writeText("ours\n")
                fixture.commit(git, "ours $it")
            }
        }

        assertThat(repository.readSummary(work.path).getOrThrow())
            .isEqualTo(RepositorySummary("trunk", 2, 1, 0))
    }

    @Test fun `an empty repository has its initial branch`() = runBlocking {
        val work = temporary.newFolder("empty")
        Git.init().setDirectory(work).setInitialBranch("trunk").call().close()

        assertThat(repository.readSummary(work.path).getOrThrow())
            .isEqualTo(RepositorySummary("trunk", 0, 0, 0))
    }

    @Test fun `a folder that is gone or holds no repository has no summary`() = runBlocking {
        assertThat(repository.readSummary(File(temporary.root, "gone").path).isFailure).isTrue()
        assertThat(repository.readSummary(temporary.newFolder("plain").path).isFailure).isTrue()
    }
}
