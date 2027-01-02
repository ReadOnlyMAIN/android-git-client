package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.data.model.CommitStatus
import kotlinx.coroutines.test.runTest
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.CommitBuilder
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.PersonIdent
import org.eclipse.jgit.lib.TreeFormatter
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import java.time.ZoneOffset

class HistoryPagingTest {
    @get:Rule val temporary = TemporaryFolder()
    private val paged = DefaultGitRepository()

    @Test fun `pages match a single read across merges, equal dates and mixed statuses`() = runTest {
        for (secondsPerCommit in listOf(60L, 0L)) {
            val root = history("mixed-$secondsPerCommit", secondsPerCommit)
            val other = history("other-$secondsPerCommit", secondsPerCommit)
            assertPagesMatch(root, other)

            val all = fresh(root, emptySet())
            assertThat(all.map { it.status }.toSet())
                .containsExactly(CommitStatus.SYNCED, CommitStatus.LOCAL_ONLY, CommitStatus.REMOTE_ONLY)

            // Publishing the local commits must drop every cached status and badge.
            Git.open(root).use { git ->
                val repo = git.repository
                repo.updateRef("refs/remotes/origin/trunk").apply { setNewObjectId(repo.resolve("trunk")) }.forceUpdate()
            }
            assertPagesMatch(root, other)
        }
    }

    private suspend fun assertPagesMatch(root: File, other: File) {
        // null reads the checked-out branch; a set reads the graph without these branches.
        for (hidden in listOf(null, emptySet(), setOf("old"), setOf("topic", "remote-work"))) {
            val expected = fresh(root, hidden)
            for (step in listOf(1, 3, 7)) {
                var limit = step
                while (limit < expected.size + step) {
                    assertThat(read(paged, root, limit, hidden))
                        .containsExactlyElementsIn(expected.take(limit)).inOrder()
                    // Another repository replaces the cache every few pages.
                    if (limit % 5 == 0) read(paged, other, 2, hidden)
                    limit += step
                }
            }
        }
    }

    private suspend fun fresh(root: File, hidden: Set<String>?) = read(DefaultGitRepository(), root, 1_000, hidden)

    private suspend fun read(
        repository: DefaultGitRepository, root: File, limit: Int, hidden: Set<String>?
    ): List<CommitInfo> =
        if (hidden == null) repository.getCommits(root.path, "trunk", limit)
        else repository.getGraph(root.path, limit, hidden)

    /**
     * A synced base with merges, local commits on trunk, a remote-only branch, and an old unpublished
     * branch which only shows up on a deep page, below synced commits.
     */
    private fun history(name: String, secondsPerCommit: Long): File {
        val root = temporary.newFolder(name)
        Git.init().setDirectory(root).setInitialBranch("trunk").call().use { git ->
            val repo = git.repository
            repo.newObjectInserter().use { inserter ->
                val tree = inserter.insert(TreeFormatter())
                var clock = Instant.parse("2026-01-01T00:00:00Z")
                var count = 0
                fun commit(vararg parents: ObjectId): ObjectId {
                    clock = clock.plusSeconds(secondsPerCommit)
                    val person = PersonIdent("Test", "test@example.invalid", clock, ZoneOffset.UTC)
                    return inserter.insert(CommitBuilder().apply {
                        setTreeId(tree)
                        setParentIds(*parents)
                        author = person
                        committer = person
                        message = "$name ${count++}"
                    })
                }
                fun ref(ref: String, id: ObjectId) {
                    inserter.flush()
                    repo.updateRef(ref).apply { setNewObjectId(id) }.forceUpdate()
                }
                var tip = commit()
                repeat(4) { tip = commit(tip) }
                ref("refs/heads/old", commit(commit(tip)))
                repeat(6) {
                    val side = commit(commit(tip))
                    val main = commit(tip)
                    tip = commit(main, side)
                }
                ref("refs/remotes/origin/trunk", tip)
                ref("refs/remotes/origin/remote-work", commit(commit(tip)))
                ref("refs/heads/topic", commit(tip))
                repeat(3) { tip = commit(tip) }
                ref("refs/heads/trunk", tip)
            }
        }
        return root
    }
}
