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

    @Test fun `long files are shown whole and binary or huge ones give their versions`() = runTest {
        val directory = GitTestFixture(temporary.root).repository()
        File(directory, "data.bin").writeBytes(byteArrayOf(0, 1, 2, 0, 3))
        val binary = repository.getDiff(directory.path, "data.bin", DiffSource.Unstaged)
        assertThat(binary.binary).isTrue()
        assertThat(binary.before).isNull()
        assertThat(binary.after!!.bytes).isEqualTo(byteArrayOf(0, 1, 2, 0, 3))

        File(directory, "long.txt").writeText("line\n".repeat(5_000))
        val diff = repository.getDiff(directory.path, "long.txt", DiffSource.Unstaged)
        assertThat(diff.lines).hasSize(5_001)
        assertThat(diff.blockCount).isEqualTo(1)
        assertThat(diff.lineStats.added).isEqualTo(5_000)
        assertThat(diff.lineStats.removed).isEqualTo(0)
        assertThat(diff.lines.last().newNumber).isEqualTo(5_000)
        assertThat(diff.lines[42].newNumber).isEqualTo(42)
        assertThat(diff.lines.first().kind).isEqualTo(DiffLineKind.HUNK)

        File(directory, "huge.txt").writeText("line\n".repeat(300_000))
        val huge = repository.getDiff(directory.path, "huge.txt", DiffSource.Unstaged)
        assertThat(huge.binary).isTrue()
        assertThat(huge.after!!.size).isEqualTo(1_500_000)
    }

    @Test fun `a bounded read gives up on a file holding more than its limit`() {
        val file = temporary.newFile().apply { writeText("12345") }

        assertThat(file.readAtMost(5)).isEqualTo("12345".toByteArray())
        assertThat(file.readAtMost(4)).isNull()
    }
}
