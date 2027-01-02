package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.ResetMode
import fr.readonlymain.gitclient.data.model.ResetPreview
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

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

    /** Commits [paths], then removes them and ignores [ignored]. Returns the first of the two commits. */
    private fun droppedAndIgnored(vararg paths: String, ignored: String): Pair<File, String> {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository()
        val target = Git.open(directory).use { git ->
            paths.forEach { write(directory, it, "committed\n") }
            fixture.commit(git, "tracked")
            val target = git.repository.resolve("HEAD").name
            paths.forEach { git.rm().addFilepattern(it).call() }
            write(directory, ".gitignore", "$ignored\n")
            fixture.commit(git, "ignore")
            target
        }
        return directory to target
    }

    private fun write(directory: File, path: String, content: String) {
        File(directory, path).apply { parentFile?.mkdirs() }.writeText(content)
    }

    private fun head(directory: File) = Git.open(directory).use { it.repository.resolve("HEAD").name }

    private fun index(directory: File) = File(directory, ".git/index").readBytes().toList()

    /** A refused hard reset leaves the branch and the index as they were. */
    private suspend fun assertHardRefused(directory: File, preview: ResetPreview) {
        val head = head(directory)
        val index = index(directory)
        assertThat(repository.reset(directory.path, preview, ResetMode.HARD).isFailure).isTrue()
        assertThat(head(directory)).isEqualTo(head)
        assertThat(index(directory)).isEqualTo(index)
    }

    @Test fun `hard reset refuses to overwrite an ignored file`() = runTest {
        val (directory, target) = droppedAndIgnored("local.txt", ignored = "local.txt")
        write(directory, "local.txt", "precious\n")

        val preview = repository.getResetPreview(directory.path, target)

        assertThat(preview.overwrittenFiles).containsExactly("local.txt")
        assertHardRefused(directory, preview)
        assertThat(File(directory, "local.txt").readText()).isEqualTo("precious\n")
    }

    @Test fun `hard reset refuses to replace an ignored directory by a file`() = runTest {
        val (directory, target) = droppedAndIgnored("cache", ignored = "cache")
        write(directory, "cache/deep/local.txt", "precious\n")

        val preview = repository.getResetPreview(directory.path, target)

        assertThat(preview.overwrittenFiles).containsExactly("cache")
        assertHardRefused(directory, preview)
        assertThat(File(directory, "cache/deep/local.txt").readText()).isEqualTo("precious\n")
    }

    @Test fun `hard reset refuses to replace an ignored file by a parent directory`() = runTest {
        val (directory, target) = droppedAndIgnored("dir/sub/tracked.txt", ignored = "dir")
        write(directory, "dir", "precious\n")

        val preview = repository.getResetPreview(directory.path, target)

        assertThat(preview.overwrittenFiles).containsExactly("dir")
        assertHardRefused(directory, preview)
        assertThat(File(directory, "dir").readText()).isEqualTo("precious\n")
    }

    @Test fun `hard reset does not go through a link leaving the repository`() = runTest {
        val (directory, target) = droppedAndIgnored("dir/tracked.txt", ignored = "dir")
        val outside = temporary.newFolder("outside")
        write(outside, "tracked.txt", "precious\n")
        File(directory, "dir").delete()
        Files.createSymbolicLink(File(directory, "dir").toPath(), outside.toPath())

        val preview = repository.getResetPreview(directory.path, target)

        assertThat(preview.overwrittenFiles).containsExactly("dir")
        assertHardRefused(directory, preview)
        assertThat(File(outside, "tracked.txt").readText()).isEqualTo("precious\n")
        assertThat(Files.isSymbolicLink(File(directory, "dir").toPath())).isTrue()
    }

    @Test fun `hard reset refuses to lose ignored files under a tracked path`() = runTest {
        val (directory, first) = history()
        write(directory, ".git/info/exclude", "*.local\n")
        File(directory, "added.txt").delete()
        write(directory, "added.txt/secret.local", "precious\n")

        val preview = repository.getResetPreview(directory.path, first)

        assertThat(preview.overwrittenFiles).containsExactly("added.txt")
        assertHardRefused(directory, preview)
        assertThat(File(directory, "added.txt/secret.local").readText()).isEqualTo("precious\n")
    }

    @Test fun `ignored files out of the way do not block a hard reset`() = runTest {
        val (directory, target) = droppedAndIgnored("dir/tracked.txt", ignored = "*.local")
        write(directory, "dir/other.local", "kept\n")
        write(directory, "build.local/cache", "kept\n")

        val preview = repository.getResetPreview(directory.path, target)

        assertThat(preview.overwrittenFiles).isEmpty()
        repository.reset(directory.path, preview, ResetMode.HARD).getOrThrow()
        assertThat(File(directory, "dir/tracked.txt").readText()).isEqualTo("committed\n")
        assertThat(File(directory, "dir/other.local").readText()).isEqualTo("kept\n")
        assertThat(File(directory, "build.local/cache").readText()).isEqualTo("kept\n")
    }

    @Test fun `hard reset follows tracked paths changing between file and directory`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository()
        val target = Git.open(directory).use { git ->
            write(directory, "one", "file\n")
            write(directory, "two/nested.txt", "nested\n")
            fixture.commit(git, "before")
            val target = git.repository.resolve("HEAD").name
            git.rm().addFilepattern("one").addFilepattern("two/nested.txt").call()
            write(directory, "one/nested.txt", "nested\n")
            write(directory, "two", "file\n")
            fixture.commit(git, "after")
            target
        }

        val preview = repository.getResetPreview(directory.path, target)

        assertThat(preview.overwrittenFiles).isEmpty()
        repository.reset(directory.path, preview, ResetMode.HARD).getOrThrow()
        assertThat(File(directory, "one").readText()).isEqualTo("file\n")
        assertThat(File(directory, "two/nested.txt").readText()).isEqualTo("nested\n")
    }

    @Test fun `hard reset refuses a preview when another file is now modified`() = runTest {
        val (directory, first) = history()
        File(directory, "file.txt").writeText("changed A\n")
        val preview = repository.getResetPreview(directory.path, first)
        File(directory, "file.txt").writeText("second\n")
        File(directory, "added.txt").writeText("changed B\n")

        assertHardRefused(directory, preview)
        assertThat(File(directory, "added.txt").readText()).isEqualTo("changed B\n")
    }

    @Test fun `hard reset refuses a preview when a modified file changed again with the same size`() = runTest {
        val (directory, first) = history()
        val file = File(directory, "file.txt")
        file.writeText("draft 1\n")
        val preview = repository.getResetPreview(directory.path, first)
        val time = file.lastModified()
        file.writeText("draft 2\n")
        file.setLastModified(time)

        assertHardRefused(directory, preview)
        assertThat(file.readText()).isEqualTo("draft 2\n")
    }

    @Test fun `hard reset refuses a preview when the staged content changed`() = runTest {
        val (directory, first) = history()
        val file = File(directory, "file.txt")
        fun stage(staged: String) = Git.open(directory).use { git ->
            file.writeText(staged)
            git.add().addFilepattern("file.txt").call()
            file.writeText("working\n")
        }
        stage("staged 1\n")
        val preview = repository.getResetPreview(directory.path, first)
        stage("staged 2\n")

        assertHardRefused(directory, preview)
        assertThat(file.readText()).isEqualTo("working\n")
    }

    @Test fun `soft and mixed resets accept a later edit of an already modified file`() = runTest {
        for (mode in listOf(ResetMode.SOFT, ResetMode.MIXED)) {
            val (directory, first) = history()
            File(directory, "file.txt").writeText("draft\n")
            val preview = repository.getResetPreview(directory.path, first)
            File(directory, "file.txt").writeText("later\n")

            repository.reset(directory.path, preview, mode).getOrThrow()

            assertThat(head(directory)).isEqualTo(first)
            assertThat(File(directory, "file.txt").readText()).isEqualTo("later\n")
            directory.deleteRecursively()
        }
    }

    @Test fun `only the hard reset is refused when a directory in the way cannot be read`() = runTest {
        val (directory, target) = droppedAndIgnored("cache", ignored = "cache")
        val cache = File(directory, "cache").apply { mkdirs() }
        write(directory, "cache/local.txt", "precious\n")
        assumeTrue(cache.setReadable(false) && !cache.canRead())
        try {
            val preview = repository.getResetPreview(directory.path, target)

            assertHardRefused(directory, preview)
            repository.reset(directory.path, preview, ResetMode.MIXED).getOrThrow()
        } finally {
            cache.setReadable(true)
        }
        assertThat(File(directory, "cache/local.txt").readText()).isEqualTo("precious\n")
    }

    @Test fun `hard reset refuses to delete an untracked file standing above a removed path`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository()
        val target = head(directory)
        Git.open(directory).use { git ->
            write(directory, "a/b/c.txt", "committed\n")
            fixture.commit(git, "nested")
        }
        File(directory, "a").deleteRecursively()
        write(directory, "a", "precious\n")

        val preview = repository.getResetPreview(directory.path, target)

        assertThat(preview.overwrittenFiles).containsExactly("a")
        assertHardRefused(directory, preview)
        assertThat(File(directory, "a").readText()).isEqualTo("precious\n")
    }

    @Test fun `hard reset replaces a tracked link without writing through it`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository()
        val outside = temporary.newFolder("outside")
        write(outside, "tracked.txt", "precious\n")
        val target = Git.open(directory).use { git ->
            write(directory, "dir/tracked.txt", "committed\n")
            fixture.commit(git, "directory")
            val target = git.repository.resolve("HEAD").name
            git.rm().addFilepattern("dir/tracked.txt").call()
            File(directory, "dir").delete()
            Files.createSymbolicLink(File(directory, "dir").toPath(), outside.toPath())
            fixture.commit(git, "link")
            target
        }

        repository.reset(directory.path, repository.getResetPreview(directory.path, target), ResetMode.HARD)
            .getOrThrow()

        assertThat(File(directory, "dir/tracked.txt").readText()).isEqualTo("committed\n")
        assertThat(File(outside, "tracked.txt").readText()).isEqualTo("precious\n")
    }

    @Test fun `hard reset refuses a preview when a file assumed unchanged was edited`() = runTest {
        val (directory, first) = history()
        Git.open(directory).use { git ->
            val cache = git.repository.lockDirCache()
            cache.getEntry("file.txt").isAssumeValid = true
            cache.write()
            cache.commit()
        }
        val preview = repository.getResetPreview(directory.path, first)
        File(directory, "file.txt").writeText("edited since\n")

        assertHardRefused(directory, preview)
        assertThat(File(directory, "file.txt").readText()).isEqualTo("edited since\n")
    }

    @Test fun `hard reset leaves the files of a removed submodule in place`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val directory = fixture.repository()
        val first = head(directory)
        val library = fixture.repository("library")
        Git.open(directory).use { git ->
            git.submoduleAdd().setPath("sub").setURI(library.toURI().toString()).call().close()
            fixture.commit(git, "submodule")
        }

        val preview = repository.getResetPreview(directory.path, first)

        assertThat(preview.overwrittenFiles).isEmpty()
        repository.reset(directory.path, preview, ResetMode.HARD).getOrThrow()
        assertThat(File(directory, "sub/file.txt").readText()).isEqualTo("initial\n")
    }
}
