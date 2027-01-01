package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.FileChange
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DefaultGitRepositoryIntegrationTest {
    @get:Rule val temporary = TemporaryFolder()
    private val repository = DefaultGitRepository()

    @Test fun `paged history resumes across a merge and invalidates after refs move`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val root = fixture.repository()
        val expected = Git.open(root).use { git ->
            git.checkout().setCreateBranch(true).setName("topic").call()
            File(root, "topic.txt").writeText("topic")
            fixture.commit(git, "topic")
            git.checkout().setName("trunk").call()
            File(root, "other.txt").writeText("other")
            fixture.commit(git, "other")
            git.merge().include(git.repository.findRef("topic")).call()
            git.log().call().map { it.name }
        }
        val first = repository.getCommits(root.path, "trunk", 1)
        val second = repository.getCommits(root.path, "trunk", 2)
        assertThat(second.first()).isSameInstanceAs(first.first())
        assertThat(repository.getCommits(root.path, "trunk", 10).map { it.commitHash }).isEqualTo(expected)
        assertThat(repository.getGraph(root.path, 2, emptySet())).isEqualTo(second)
        assertThat(repository.getGraph(root.path, 10, emptySet()).map { it.commitHash }).isEqualTo(expected)
        assertThat(repository.readWorkspace(root.path, 0).commits).isEmpty()
        Git.open(root).use { git ->
            File(root, "other.txt").writeText("updated")
            fixture.commit(git, "updated")
        }
        assertThat(repository.getGraph(root.path, 2, emptySet()).first().commitMessage).isEqualTo("updated")
    }

    @Test fun `cancelled clone callback removes its owned partial directory`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val (remote) = fixture.remoteWithSeed()
        val destination = temporary.newFolder("cancelled-clone")
        val failure = runCatching {
            repository.cloneRepo(remote.toURI().toString(), emptyList(), destination.path) { _, _ ->
                throw kotlinx.coroutines.CancellationException("cancel")
            }
        }.exceptionOrNull()
        assertThat(failure).isInstanceOf(kotlinx.coroutines.CancellationException::class.java)
        assertThat(destination.listFiles()).isEmpty()
    }

    @Test fun `next transfer removes the packs abandoned by a killed process`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val (remote) = fixture.remoteWithSeed()
        val clone = fixture.clone(remote, "killed")
        val objects = File(clone, ".git/objects")
        val abandoned = listOf("incoming_123.pack", "incoming_123.idx").map { File(objects, it) }
        abandoned.forEach { it.writeText("partial") }
        val unrelated = File(objects, "pack/incoming.keep").apply { writeText("kept") }

        repository.fetch(clone.path, emptyList()).getOrThrow()

        assertThat(abandoned.filter { it.exists() }).isEmpty()
        assertThat(unrelated.exists()).isTrue()
    }

    @Test fun `status names what happened to each file on both sides of the index`() = runTest {
        val directory = GitTestFixture(temporary.root).repository()
        File(directory, "kept.txt").writeText("kept")
        Git.open(directory).use { git -> git.add().addFilepattern("kept.txt").call() }
        File(directory, "kept.txt").writeText("edited after staging")
        File(directory, "file.txt").delete()
        File(directory, "new.txt").writeText("new")

        val status = repository.getRepoStatus(directory.path)

        assertThat(status.stagedChanges).containsExactly("kept.txt", FileChange.ADDED)
        assertThat(status.unstagedChanges).containsExactly(
            "kept.txt", FileChange.MODIFIED, "file.txt", FileChange.DELETED, "new.txt", FileChange.ADDED
        )
    }

    @Test fun `history distinguishes an empty repository from an unavailable repository`() = runTest {
        val empty = temporary.newFolder("empty")
        Git.init().setDirectory(empty).call().close()
        assertThat(repository.getCommits(empty.path)).isEmpty()
        assertThat(runCatching { repository.getCommits(temporary.root.resolve("missing").path) }.isFailure).isTrue()
    }

    @Test fun `clone creates a subfolder and preserves existing destinations`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val (remote) = fixture.remoteWithSeed()
        val destination = temporary.newFolder("clones")
        val result = repository.cloneRepo(remote.toURI().toString(), emptyList(), destination.path) { _, _ -> }.getOrThrow()
        assertThat(File(result.folderPath, ".git").isDirectory).isTrue()
        assertThat(repository.getCurrentBranch(result.folderPath).getOrThrow()).isEqualTo("trunk")
        assertThat(repository.cloneRepo(remote.toURI().toString(), emptyList(), destination.path) { _, _ -> }.isFailure).isTrue()
        assertThat(File(result.folderPath, "file.txt").readLines()).containsExactly("initial")
    }

    @Test fun `import reports canonical local path`() = runTest {
        val directory = GitTestFixture(temporary.root).repository()
        val result = repository.importExistingRepo(File(directory, ".").path).getOrThrow()
        assertThat(result.folderPath).isEqualTo(directory.canonicalPath)
        assertThat(repository.importExistingRepo(temporary.newFolder("not-git").path).isFailure).isTrue()
    }

    @Test fun `HEAD is read from disk including detached HEAD`() = runTest {
        val directory = GitTestFixture(temporary.root).repository()
        assertThat(repository.getCurrentBranch(directory.path).getOrThrow()).isEqualTo("trunk")
        val hash = Git.open(directory).use { git ->
            val head = git.repository.resolve("HEAD").name
            git.checkout().setName(head).call()
            head
        }
        assertThat(repository.getCurrentBranch(directory.path).getOrThrow()).isEqualTo(hash)
    }

    @Test fun `fetch pull and push work against local bare remote`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val (remote) = fixture.remoteWithSeed()
        val first = fixture.clone(remote, "first")
        val second = fixture.clone(remote, "second")
        Git.open(second).use { git ->
            // This scenario expects a fast-forward regardless of the developer's Git config.
            git.repository.config.apply {
                setBoolean("merge", null, "ff", true)
                save()
            }
        }
        Git.open(first).use { git ->
            File(first, "new.txt").writeText("new")
            fixture.commit(git, "new file")
        }
        repository.push(first.path, emptyList()).getOrThrow()
        repository.fetch(second.path, emptyList()).getOrThrow()
        assertThat(repository.getTrackingStatus(second.path, "trunk").getOrThrow().second).isEqualTo(1)
        repository.pull(second.path, emptyList()).getOrThrow()
        assertThat(File(second, "new.txt").readText()).isEqualTo("new")
        assertThat(repository.getTrackingStatus(second.path, "trunk").getOrThrow()).isEqualTo(0 to 0)
    }

    @Test fun `workspace reuses history while updating worktree status and reloads after a commit`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val worktree = fixture.repository()
        val initial = repository.readWorkspace(worktree.path)

        File(worktree, "change.txt").writeText("change")
        val edited = repository.readWorkspace(worktree.path)
        assertThat(edited.status.unstaged).containsExactly("change.txt")
        assertThat(edited.commits).isSameInstanceAs(initial.commits)

        Git.open(worktree).use { fixture.commit(it, "new commit") }
        val committed = repository.readWorkspace(worktree.path)
        assertThat(committed.commits).isNotSameInstanceAs(initial.commits)
        assertThat(committed.commits.first().commitMessage).isEqualTo("new commit")
    }

    @Test fun `history updates commit status when another remote branch starts containing it`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val worktree = fixture.repository()
        val initial = repository.readWorkspace(worktree.path)
        assertThat(initial.commits.single().status.name).isEqualTo("LOCAL_ONLY")

        Git.open(worktree).use { git ->
            val trackingRef = git.repository.updateRef("refs/remotes/origin/other")
            trackingRef.setNewObjectId(git.repository.resolve("HEAD"))
            trackingRef.update()
        }

        val updated = repository.readWorkspace(worktree.path)
        assertThat(updated.commits.single().commitHash).isEqualTo(initial.commits.single().commitHash)
        assertThat(updated.commits.single().status.name).isEqualTo("SYNCED")
        assertThat(updated.commits).isNotSameInstanceAs(initial.commits)
    }

    @Test fun `history reloads when detached HEAD moves without changing branch refs`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val worktree = fixture.repository()
        val (first, second) = Git.open(worktree).use { git ->
            val initial = git.repository.resolve("HEAD").name
            File(worktree, "change.txt").writeText("change")
            fixture.commit(git, "second commit")
            val latest = git.repository.resolve("HEAD").name
            git.checkout().setName(initial).call()
            initial to latest
        }
        val original = repository.getCommits(worktree.path, null)
        assertThat(original.single().commitHash).isEqualTo(first)

        Git.open(worktree).use { git -> git.checkout().setName(second).call() }

        assertThat(repository.getCommits(worktree.path, null).map { it.commitHash })
            .containsExactly(second, first).inOrder()
    }

    @Test fun `history identifies local and remote commits`() = runTest {
        val fixture = GitTestFixture(temporary.root)
        val (remote) = fixture.remoteWithSeed()
        val clone = fixture.clone(remote, "clone")
        Git.open(clone).use { git ->
            File(clone, "local.txt").writeText("local")
            fixture.commit(git, "local")
        }
        val history = repository.getCommits(clone.path, "trunk")
        assertThat(history).hasSize(2)
        assertThat(history.first().status.name).isEqualTo("LOCAL_ONLY")
        assertThat(history.last().status.name).isEqualTo("SYNCED")
    }
}
