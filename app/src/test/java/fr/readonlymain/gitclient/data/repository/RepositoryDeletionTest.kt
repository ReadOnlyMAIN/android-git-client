package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class RepositoryDeletionTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()

    @Test fun `deletes the repository without following symbolic links`() = runTest {
        val directory = GitTestFixture(temporary.root).repository()
        val outside = temporary.newFolder("outside")
        val kept = File(outside, "kept.txt").apply { writeText("keep") }
        Files.createSymbolicLink(File(directory, "link").toPath(), outside.toPath())

        repository.deleteRepositoryFiles(directory.path).getOrThrow()

        assertThat(directory.exists()).isFalse()
        assertThat(kept.readText()).isEqualTo("keep")
    }

    @Test fun `refuses a folder that is not a repository`() = runTest {
        val folder = temporary.newFolder("plain")
        val file = File(folder, "file.txt").apply { writeText("keep") }

        assertThat(repository.deleteRepositoryFiles(folder.path).isFailure).isTrue()
        assertThat(file.exists()).isTrue()
    }

    @Test fun `a folder already gone is not an error`() = runTest {
        repository.deleteRepositoryFiles(File(temporary.root, "missing").path).getOrThrow()
    }

    @Test fun `storage volumes are never deletable`() {
        listOf("/", "/storage", "/storage/emulated", "/storage/emulated/0", "/storage/1234-ABCD").forEach {
            assertThat(isStorageRoot(File(it).toPath())).isTrue()
        }
        assertThat(isStorageRoot(File("/storage/emulated/0/project").toPath())).isFalse()
        assertThat(isStorageRoot(File("/storage/1234-ABCD/project").toPath())).isFalse()
    }
}
