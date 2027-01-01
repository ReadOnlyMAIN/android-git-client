package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.data.model.commitMessage
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitCommitDetailsTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()

    @Test fun `details give the full message and the files changed since the parent`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository()
        File(directory, "file.txt").delete()
        File(directory, "new.txt").writeText("new")
        val message = commitMessage(" summary ", "Why it changed.\n")
        val head = Git.open(directory).use { git ->
            git.rm().addFilepattern("file.txt").call()
            fixture.commit(git, message)
            git.repository.resolve("HEAD").name
        }

        var previewReceived = false
        val details = repository.getCommitDetails(directory.path, head) { preview ->
            assertThat(preview.lineStats).isEmpty()
            assertThat(preview.files).hasSize(2)
            previewReceived = true
        }
        assertThat(previewReceived).isTrue()
        assertThat(details.lineStats.getValue("new.txt").added).isEqualTo(1)
        assertThat(repository.getCommitDetails(directory.path, head, includeStats = false).lineStats).isEmpty()

        assertThat(details.message).isEqualTo("summary\n\nWhy it changed.")
        assertThat(details.parents).hasSize(1)
        assertThat(details.files).containsExactly("file.txt", FileChange.DELETED, "new.txt", FileChange.ADDED)
    }

    @Test fun `a description needs a summary`() {
        assertThat(commitMessage("", "text")).isEmpty()
        assertThat(commitMessage("summary", "  ")).isEqualTo("summary")
    }
}
