package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.BlockSelection
import fr.readonlymain.gitclient.data.model.DiffLineKind
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.data.model.GitConfig
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.treewalk.TreeWalk
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitBlocksTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()
    private val identity = GitConfig(name = "Test", email = "test@example.invalid")

    private val original = (1..30).map { "line $it" }
    /** Three changes far apart: one line replaced, one added, one removed. */
    private val edited = original.toMutableList().apply {
        set(2, "changed 3")
        add(15, "added")
        removeAt(27)
    }

    private fun text(lines: List<String>, end: String = "\n") = lines.joinToString(end, postfix = end)

    private fun repositoryWith(before: String, after: String): File {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository()
        Git.open(directory).use {
            File(directory, "code.gd").writeText(before)
            fixture.commit(it, "code")
        }
        File(directory, "code.gd").writeText(after)
        return directory
    }

    private fun committed(directory: File) = Git.open(directory).use { git ->
        val repo = git.repository
        TreeWalk.forPath(repo, "code.gd", git.log().setMaxCount(1).call().first().tree).use {
            String(repo.open(it!!.getObjectId(0)).bytes)
        }
    }

    private suspend fun diff(directory: File) = repository.getDiff(directory.path, "code.gd", DiffSource.Changes)

    private suspend fun commit(directory: File, vararg blocks: Int) = repository.commitSelection(
        directory.path, identity, "partial", setOf("code.gd"),
        mapOf("code.gd" to BlockSelection(diff(directory).blockVersion!!, blocks.toSet()))
    )

    @Test fun `only the picked blocks are committed and the file is left alone`() = runTest {
        val directory = repositoryWith(text(original), text(edited))
        assertThat(diff(directory).blockCount).isEqualTo(3)

        commit(directory, 0, 2).getOrThrow()

        val expected = original.toMutableList().apply { set(2, "changed 3"); removeAt(26) }
        assertThat(committed(directory)).isEqualTo(text(expected))
        assertThat(File(directory, "code.gd").readText()).isEqualTo(text(edited))
        val rest = diff(directory)
        assertThat(rest.lines.filter { it.kind == DiffLineKind.ADDED }.map { it.text }).containsExactly("+added")
        assertThat(repository.getRepoStatus(directory.path).staged).isEmpty()
    }

    @Test fun `line endings and a missing final newline are kept`() = runTest {
        val before = text(original, "\r\n").removeSuffix("\r\n")
        val after = text(edited, "\r\n") + "last"
        val directory = repositoryWith(before, after)

        commit(directory, 0).getOrThrow()

        val expected = original.toMutableList().apply { set(2, "changed 3") }
        assertThat(committed(directory)).isEqualTo(text(expected, "\r\n").removeSuffix("\r\n"))
    }

    @Test fun `lines added after an unterminated line do not join it`() = runTest {
        val directory = repositoryWith("one\ntwo", "one\ntwo\nthree\n")

        commit(directory, 0).getOrThrow()

        assertThat(committed(directory)).isEqualTo("one\ntwo\nthree\n")
    }

    @Test fun `a file edited after its blocks were picked is not committed`() = runTest {
        val directory = repositoryWith(text(original), text(edited))
        val selection = mapOf("code.gd" to BlockSelection(diff(directory).blockVersion!!, setOf(0)))
        File(directory, "code.gd").writeText(text(original) + "other\n")
        val head = committed(directory)

        val result = repository.commitSelection(directory.path, identity, "stale", setOf("code.gd"), selection)

        assertThat(result.exceptionOrNull()?.message).contains("changed since its blocks were picked")
        assertThat(committed(directory)).isEqualTo(head)
    }

    @Test fun `new, deleted and unchanged sides cannot be split`() = runTest {
        val directory = repositoryWith(text(original), text(edited))
        File(directory, "new.gd").writeText("new\n")
        File(directory, "file.txt").delete()

        assertThat(repository.getDiff(directory.path, "new.gd", DiffSource.Changes).blockVersion).isNull()
        assertThat(repository.getDiff(directory.path, "file.txt", DiffSource.Changes).blockVersion).isNull()
    }

    @Test fun `lines carry their numbers on each side`() = runTest {
        val directory = repositoryWith(text(original), text(edited))

        val lines = diff(directory).lines

        assertThat(lines.first().text).startsWith("@@ -1,6 +1,6 @@")
        val replaced = lines.first { it.kind == DiffLineKind.ADDED }
        assertThat(replaced.newNumber).isEqualTo(3)
        assertThat(lines.first { it.kind == DiffLineKind.REMOVED }.oldNumber).isEqualTo(3)
    }
}
