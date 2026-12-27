package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.DiffLineKind
import fr.readonlymain.gitclient.data.model.DiffSource
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitDiffTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()

    private suspend fun changed(path: File, file: String, source: DiffSource) =
        repository.getDiff(path.path, file, source).lines
            .filter { it.kind == DiffLineKind.ADDED || it.kind == DiffLineKind.REMOVED }
            .map { it.text }

    @Test fun `staged and unstaged changes are compared separately`() = runTest {
        val directory = GitTestFixture(temporary.root).repository()
        File(directory, "file.txt").writeText("staged\n")
        Git.open(directory).use { it.add().addFilepattern("file.txt").call() }
        File(directory, "file.txt").writeText("unstaged\n")

        assertThat(changed(directory, "file.txt", DiffSource.Staged)).containsExactly("-initial", "+staged").inOrder()
        assertThat(changed(directory, "file.txt", DiffSource.Unstaged)).containsExactly("-staged", "+unstaged").inOrder()
    }

    @Test fun `untracked deleted and committed files have a diff`() = runTest {
        val directory = GitTestFixture(temporary.root).repository()
        File(directory, "new.txt").writeText("new\n")
        assertThat(changed(directory, "new.txt", DiffSource.Unstaged)).containsExactly("+new")
        File(directory, "file.txt").delete()
        assertThat(changed(directory, "file.txt", DiffSource.Unstaged)).containsExactly("-initial")

        val first = Git.open(directory).use { it.repository.resolve("HEAD").name }
        assertThat(changed(directory, "file.txt", DiffSource.Commit(first))).containsExactly("+initial")
    }

    @Test fun `binary and very long files are not dumped`() = runTest {
        val directory = GitTestFixture(temporary.root).repository()
        File(directory, "data.bin").writeBytes(byteArrayOf(0, 1, 2, 0, 3))
        assertThat(repository.getDiff(directory.path, "data.bin", DiffSource.Unstaged).binary).isTrue()

        File(directory, "long.txt").writeText("line\n".repeat(MAX_DIFF_LINES + 10))
        val long = repository.getDiff(directory.path, "long.txt", DiffSource.Unstaged)
        assertThat(long.truncated).isTrue()
        assertThat(long.lines).hasSize(MAX_DIFF_LINES)
    }
}
