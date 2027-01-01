package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictSide
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.Resolution
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.RepositoryState
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitConflictsTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()
    private val identity = GitConfig(name = "Test", email = "test@example.invalid")

    private fun script(first: String, second: String) =
        "func _ready():\n\tspeed = $first\n" + "\n".repeat(8) + "func _process(delta):\n\tposition = $second\n"

    /** Both branches change two lines of a script and a binary file, and one deletes a file. */
    private fun conflicted(): File {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository()
        fun write(name: String, text: String) = File(directory, name).writeText(text)
        Git.open(directory).use { git ->
            write("player.gd", script("1", "a"))
            File(directory, "icon.png").writeBytes(byteArrayOf(0, 1))
            write("notes.txt", "notes\n")
            fixture.commit(git, "base")
            val trunk = git.repository.branch
            git.checkout().setCreateBranch(true).setName("feature").call()
            write("player.gd", script("2", "b"))
            File(directory, "icon.png").writeBytes(byteArrayOf(0, 2))
            write("notes.txt", "changed\n")
            fixture.commit(git, "theirs")
            git.checkout().setName(trunk).call()
            write("player.gd", script("3", "c"))
            File(directory, "icon.png").writeBytes(byteArrayOf(0, 3))
            git.rm().addFilepattern("notes.txt").call()
            fixture.commit(git, "ours")
            git.repository.config.apply {
                setString("user", null, "name", "Test")
                setString("user", null, "email", "test@example.invalid")
            }
            git.merge().include(git.repository.resolve("feature")).call()
        }
        return directory
    }

    private suspend fun state(directory: File) = repository.getMergeState(directory.path)!!

    @Test fun `conflicts are listed with what can be done to each`() = runTest {
        val directory = conflicted()

        val files = state(directory).unresolved.associateBy { it.path }

        assertThat(files.getValue("player.gd").blocks).isEqualTo(2)
        assertThat(files.getValue("player.gd").binary).isFalse()
        assertThat(files.getValue("icon.png").binary).isTrue()
        assertThat(files.getValue("notes.txt").binary).isTrue()
        val conflict = repository.getConflict(directory.path, "player.gd")
        assertThat(conflict.blocks.map { it.heading }).containsExactly("_ready", "_process").inOrder()
        assertThat(conflict.blocks[0].ours).containsExactly("\tspeed = 3")
        assertThat(conflict.blocks[0].theirs).containsExactly("\tspeed = 2")
        assertThat(repository.getConflict(directory.path, "notes.txt").ours).isNull()
    }

    @Test fun `blocks are written as chosen and the resolution can be undone`() = runTest {
        val directory = conflicted()
        val file = File(directory, "player.gd")
        val marked = file.readText()
        val conflict = repository.getConflict(directory.path, "player.gd")

        repository.resolveBlocks(
            directory.path, "player.gd", conflict.version, listOf(BlockChoice.THEIRS, BlockChoice.BOTH)
        ).getOrThrow()

        assertThat(file.readText())
            .isEqualTo(script("2", "c").removeSuffix("\n") + "\n\tposition = b\n")
        assertThat(repository.getRepoStatus(directory.path).conflicts).doesNotContain("player.gd")
        assertThat(state(directory).resolved.single().resolution).isEqualTo(Resolution.BLOCKS)

        repository.undoResolution(directory.path, "player.gd").getOrThrow()

        assertThat(file.readText()).isEqualTo(marked)
        assertThat(repository.getRepoStatus(directory.path).conflicts).contains("player.gd")
        assertThat(state(directory).resolved).isEmpty()
    }

    @Test fun `a file edited after it was read is not overwritten`() = runTest {
        val directory = conflicted()
        val conflict = repository.getConflict(directory.path, "player.gd")
        val file = File(directory, "player.gd")
        file.appendText("# edited\n")
        val edited = file.readText()

        val result = repository.resolveBlocks(
            directory.path, "player.gd", conflict.version, listOf(BlockChoice.OURS, BlockChoice.OURS)
        )

        assertThat(result.isFailure).isTrue()
        assertThat(file.readText()).isEqualTo(edited)
    }

    @Test fun `whole versions and deletions settle the merge, which can be committed`() = runTest {
        val directory = conflicted()

        repository.resolveWithSide(directory.path, "icon.png", ConflictSide.THEIRS).getOrThrow()
        repository.resolveWithSide(directory.path, "notes.txt", ConflictSide.OURS).getOrThrow()
        File(directory, "player.gd").writeText(script("4", "d"))
        repository.markResolved(directory.path, "player.gd").getOrThrow()

        assertThat(File(directory, "icon.png").readBytes()).isEqualTo(byteArrayOf(0, 2))
        assertThat(File(directory, "notes.txt").exists()).isFalse()
        assertThat(state(directory).unresolved).isEmpty()
        assertThat(state(directory).resolved).hasSize(3)

        repository.commitSelection(directory.path, identity, "merge", emptySet()).getOrThrow()

        assertThat(repository.getMergeState(directory.path)).isNull()
        assertThat(File(directory, ".git/agit-resolutions.json").exists()).isFalse()
        Git.open(directory).use {
            assertThat(it.repository.repositoryState).isEqualTo(RepositoryState.SAFE)
            assertThat(it.log().setMaxCount(1).call().first().parentCount).isEqualTo(2)
        }
    }

    @Test fun `a deleted side can be brought back and undone`() = runTest {
        val directory = conflicted()
        val file = File(directory, "notes.txt")
        val before = file.takeIf { it.exists() }?.readText()

        repository.resolveWithSide(directory.path, "notes.txt", ConflictSide.THEIRS).getOrThrow()
        assertThat(file.readText()).isEqualTo("changed\n")
        repository.undoResolution(directory.path, "notes.txt").getOrThrow()

        assertThat(file.takeIf { it.exists() }?.readText()).isEqualTo(before)
        assertThat(repository.getRepoStatus(directory.path).conflicts).contains("notes.txt")
    }
}
