package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.BlockChoice
import fr.readonlymain.gitclient.data.model.ConflictSide
import fr.readonlymain.gitclient.data.model.GitConfig
import fr.readonlymain.gitclient.data.model.Resolution
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.ObjectInserter
import org.eclipse.jgit.lib.RepositoryState
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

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

    private fun indexOf(directory: File) = Git.open(directory).use { git ->
        val cache = git.repository.readDirCache()
        (0 until cache.entryCount).map(cache::getEntry)
            .map { "${it.stage} ${it.fileMode} ${it.objectId.name} ${it.pathString}" }
    }

    private fun journalOf(directory: File) = File(directory, ".git/agit-resolutions.json")

    /** The undo must be rejected and leave the file, the index and the journal as they are. */
    private suspend fun assertUndoRejected(directory: File, path: String) {
        val file = File(directory, path)
        fun content() = if (file.isFile) file.readBytes().toList() else null
        val content = content()
        val index = indexOf(directory)
        val journal = journalOf(directory).readText()

        val failure = repository.undoResolution(directory.path, path).exceptionOrNull()

        assertThat((failure as? GitOperationException)?.kind).isEqualTo(GitFailureKind.REJECTED)
        assertThat(content()).isEqualTo(content)
        assertThat(indexOf(directory)).isEqualTo(index)
        assertThat(journalOf(directory).readText()).isEqualTo(journal)
    }

    private suspend fun resolve(directory: File, resolution: Resolution) {
        when (resolution) {
            Resolution.OURS ->
                repository.resolveWithSide(directory.path, "player.gd", ConflictSide.OURS).getOrThrow()
            Resolution.THEIRS ->
                repository.resolveWithSide(directory.path, "player.gd", ConflictSide.THEIRS).getOrThrow()
            Resolution.BLOCKS -> repository.resolveBlocks(
                directory.path, "player.gd", repository.getConflict(directory.path, "player.gd").version,
                listOf(BlockChoice.OURS, BlockChoice.THEIRS)
            ).getOrThrow()
            Resolution.EXTERNAL -> {
                File(directory, "player.gd").writeText(script("4", "d"))
                repository.markResolved(directory.path, "player.gd").getOrThrow()
            }
        }
    }

    @Test fun `an edit made after a resolution is not overwritten by its undo`() = runTest {
        Resolution.entries.forEach { resolution ->
            val directory = conflicted()
            resolve(directory, resolution)
            File(directory, "player.gd").appendText("# edited elsewhere\n")

            assertUndoRejected(directory, "player.gd")
            temporary.root.listFiles()!!.forEach { it.deleteRecursively() }
        }
    }

    @Test fun `a resolution is undone after the repository is reopened`() = runTest {
        Resolution.entries.forEach { resolution ->
            val directory = conflicted()
            val file = File(directory, "player.gd")
            val marked = file.readText()
            val index = indexOf(directory)
            resolve(directory, resolution)
            val expected = if (resolution == Resolution.EXTERNAL) script("4", "d") else marked

            DefaultGitRepository().undoResolution(directory.path, "player.gd").getOrThrow()

            assertThat(file.readText()).isEqualTo(expected)
            assertThat(indexOf(directory)).isEqualTo(index)
            temporary.root.listFiles()!!.forEach { it.deleteRecursively() }
        }
    }

    @Test fun `a file deleted after its resolution is not brought back`() = runTest {
        val directory = conflicted()
        resolve(directory, Resolution.OURS)
        File(directory, "player.gd").delete()

        assertUndoRejected(directory, "player.gd")
    }

    @Test fun `a file recreated after a resolution removed it is not deleted`() = runTest {
        val directory = conflicted()
        repository.resolveWithSide(directory.path, "notes.txt", ConflictSide.OURS).getOrThrow()
        File(directory, "notes.txt").writeText("written again\n")

        assertUndoRejected(directory, "notes.txt")
    }

    @Test fun `a resolution staged again with other content is not undone`() = runTest {
        val directory = conflicted()
        resolve(directory, Resolution.OURS)
        val file = File(directory, "player.gd")
        val resolved = file.readText()
        file.writeText("staged elsewhere\n")
        Git.open(directory).use { it.add().addFilepattern("player.gd").call() }
        file.writeText(resolved)

        assertUndoRejected(directory, "player.gd")
    }

    @Test fun `a journal that does not tell what the resolution left is not trusted`() = runTest {
        val directory = conflicted()
        resolve(directory, Resolution.OURS)
        val journal = journalOf(directory)
        val old = journal.readText().replace(Regex(""","after":\{.*?"file":\{[^}]*\}\}"""), "")
        assertThat(old).doesNotContain("after")
        journal.writeText(old)

        assertThat(state(directory).resolved.single().path).isEqualTo("player.gd")
        assertUndoRejected(directory, "player.gd")
    }

    @Test fun `a missing backup leaves the resolution in place`() = runTest {
        val directory = conflicted()
        val marked = File(directory, "player.gd").readBytes()
        resolve(directory, Resolution.OURS)
        val id = ObjectInserter.Formatter().idFor(Constants.OBJ_BLOB, marked).name
        assertThat(File(directory, ".git/objects/${id.take(2)}/${id.drop(2)}").delete()).isTrue()
        val content = File(directory, "player.gd").readText()
        val index = indexOf(directory)

        val result = repository.undoResolution(directory.path, "player.gd")

        assertThat(result.isFailure).isTrue()
        assertThat(File(directory, "player.gd").readText()).isEqualTo(content)
        assertThat(indexOf(directory)).isEqualTo(index)
    }

    @Test fun `a file too large to preview is saved and restored byte for byte`() = runTest {
        val directory = conflicted()
        val file = File(directory, "icon.png")
        val large = ByteArray(53_000_000) { (it % 251).toByte() }
        file.writeBytes(large)
        repository.resolveWithSide(directory.path, "icon.png", ConflictSide.THEIRS).getOrThrow()

        repository.undoResolution(directory.path, "icon.png").getOrThrow()

        assertThat(file.readBytes().contentEquals(large)).isTrue()
        assertThat(repository.getRepoStatus(directory.path).conflicts).contains("icon.png")
    }

    @Test fun `a resolution that cannot be recorded in the index leaves the conflict`() = runTest {
        val directory = conflicted()
        val file = File(directory, "player.gd")
        val marked = file.readText()
        val version = repository.getConflict(directory.path, "player.gd").version
        val index = indexOf(directory)
        File(directory, ".git/index.lock").createNewFile()

        val results = listOf(
            repository.resolveBlocks(
                directory.path, "player.gd", version, listOf(BlockChoice.OURS, BlockChoice.OURS)
            ),
            repository.resolveWithSide(directory.path, "player.gd", ConflictSide.THEIRS),
            repository.markResolved(directory.path, "player.gd")
        )

        assertThat(results.none { it.isSuccess }).isTrue()
        assertThat(file.readText()).isEqualTo(marked)
        assertThat(indexOf(directory)).isEqualTo(index)
        assertThat(state(directory).resolved).isEmpty()
    }

    @Test fun `an undo that cannot write leaves the resolution in place`() = runTest {
        val directory = conflicted()
        resolve(directory, Resolution.OURS)
        val file = File(directory, "player.gd")
        val resolved = file.readText()
        val index = indexOf(directory)
        val journal = journalOf(directory).readText()
        val lock = File(directory, ".git/index.lock").apply { createNewFile() }

        assertThat(repository.undoResolution(directory.path, "player.gd").isFailure).isTrue()
        lock.delete()
        directory.setWritable(false)
        try {
            assertThat(repository.undoResolution(directory.path, "player.gd").isFailure).isTrue()
        } finally {
            directory.setWritable(true)
        }

        assertThat(file.readText()).isEqualTo(resolved)
        assertThat(indexOf(directory)).isEqualTo(index)
        assertThat(journalOf(directory).readText()).isEqualTo(journal)
    }

    @Test fun `a link is not followed out of the repository`() = runTest {
        val directory = conflicted()
        val file = File(directory, "player.gd")
        val outside = File(temporary.root, "outside.gd").apply { writeText(file.readText()) }
        val marked = outside.readText()
        file.delete()
        Files.createSymbolicLink(file.toPath(), outside.toPath())

        assertThat(state(directory).unresolved.single { it.path == "player.gd" }.blocks).isEqualTo(0)

        repository.resolveWithSide(directory.path, "player.gd", ConflictSide.OURS).getOrThrow()
        repository.undoResolution(directory.path, "player.gd").getOrThrow()

        assertThat(outside.readText()).isEqualTo(marked)
        assertThat(Files.isSymbolicLink(file.toPath())).isTrue()

        repository.resolveWithSide(directory.path, "player.gd", ConflictSide.OURS).getOrThrow()
        outside.writeText(file.readText())
        file.delete()
        Files.createSymbolicLink(file.toPath(), outside.toPath())

        assertUndoRejected(directory, "player.gd")
    }

    @Test fun `a file grown beyond the preview limit is not split into blocks`() = runTest {
        val directory = conflicted()
        val file = File(directory, "player.gd")
        file.appendText("#\n".repeat(10_000_001))
        val content = file.length()

        val conflict = repository.getConflict(directory.path, "player.gd")
        val result = repository.resolveBlocks(
            directory.path, "player.gd", conflict.version, listOf(BlockChoice.OURS, BlockChoice.OURS)
        )

        assertThat(conflict.blocks).isEmpty()
        assertThat(result.isFailure).isTrue()
        assertThat(file.length()).isEqualTo(content)
    }

    @Test fun `additions and deletions on both sides are listed together`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository("several")
        fun write(name: String, text: String) = File(directory, name).writeText(text)
        Git.open(directory).use { git ->
            write("removed.txt", "base\n")
            fixture.commit(git, "base")
            git.checkout().setCreateBranch(true).setName("feature").call()
            write("added.txt", "theirs\n")
            write("file.txt", "theirs\n")
            git.rm().addFilepattern("removed.txt").call()
            fixture.commit(git, "theirs")
            git.checkout().setName("trunk").call()
            write("added.txt", "ours\n")
            write("file.txt", "ours\n")
            write("removed.txt", "ours\n")
            fixture.commit(git, "ours")
            git.repository.config.apply {
                setString("user", null, "name", "Test")
                setString("user", null, "email", "test@example.invalid")
            }
            git.merge().include(git.repository.resolve("feature")).call()
        }

        val files = state(directory).unresolved

        assertThat(files.map { it.path }).containsExactly("added.txt", "file.txt", "removed.txt").inOrder()
        assertThat(files.map { it.blocks }).containsExactly(1, 1, 0).inOrder()
        assertThat(files.map { it.deleted }).containsExactly(false, false, true).inOrder()
    }

    @Test fun `a folder put where a conflicted file was is not deleted`() = runTest {
        val directory = conflicted()
        val file = File(directory, "player.gd")
        file.delete()
        file.mkdir()
        val kept = File(file, "kept.txt").apply { writeText("untracked\n") }
        val index = indexOf(directory)

        ConflictSide.entries.forEach { side ->
            val failure = repository.resolveWithSide(directory.path, "player.gd", side).exceptionOrNull()
            assertThat((failure as? GitOperationException)?.kind).isEqualTo(GitFailureKind.REJECTED)
        }

        assertThat(kept.readText()).isEqualTo("untracked\n")
        assertThat(indexOf(directory)).isEqualTo(index)
        assertThat(state(directory).resolved).isEmpty()
    }
}
