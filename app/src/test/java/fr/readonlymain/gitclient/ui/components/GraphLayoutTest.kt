package fr.readonlymain.gitclient.ui.components

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.data.model.CommitStatus
import fr.readonlymain.gitclient.ui.components.workspace.GraphRow
import fr.readonlymain.gitclient.ui.components.workspace.GraphSegment
import fr.readonlymain.gitclient.ui.components.workspace.graphRows
import org.junit.Test

class GraphLayoutTest {
    private fun commit(
        hash: String,
        vararg parents: String,
        branches: List<String> = emptyList(),
        message: String = hash,
        status: CommitStatus = CommitStatus.SYNCED
    ) = CommitInfo(hash, "Author", "", message, "", status, parents = parents.toList(), branches = branches)

    private fun rows(vararg commits: CommitInfo) = graphRows(commits.toList(), "main", setOf("origin"))

    /** The lower lines of a row must be the upper lines of the next one, or the graph breaks. */
    private fun assertContinuous(rows: List<GraphRow>) {
        rows.zipWithNext().forEach { (above, below) ->
            assertThat(below.top.map { it.from }.toSet()).isEqualTo(above.bottom.map { it.to }.toSet())
        }
    }

    @Test fun `branches take their own lanes and meet at their fork`() {
        val rows = rows(
            commit("f2", "base", branches = listOf("feature")),
            commit("m2", "base", branches = listOf("main", "origin/main")),
            commit("base")
        )

        assertThat(rows.map { it.lane }).containsExactly(0, 1, 0).inOrder()
        assertThat(rows.map { it.branch }).containsExactly("feature", "main", "main").inOrder()
        assertThat(rows.last().top.map { it.from to it.to }).containsExactly(0 to 0, 1 to 0)
        assertThat(rows.last().bottom).isEmpty()
        assertContinuous(rows)
    }

    @Test fun `a checkout changes which line is strong, not which branch each line belongs to`() {
        val commits = listOf(
            commit("b1", "m2", branches = listOf("big")),
            commit("m2", "m1", "s1", branches = listOf("main"), message = "Merge branch 'dash' into main"),
            commit("s1", "m1", branches = listOf("dash")),
            commit("m1")
        )
        val onMain = graphRows(commits, "main", emptySet())
        val onDash = graphRows(commits, "dash", emptySet())

        assertThat(onDash.map { it.branch }).isEqualTo(onMain.map { it.branch })
        assertThat(onMain.map { it.branch }).containsExactly("big", "main", "dash", "main").inOrder()
        assertThat(onDash[2].bottom.filter { it.current }.map { it.branch }).containsExactly("dash")
        assertThat(onMain[2].bottom.filter { it.current }.map { it.branch }).containsExactly("main")
    }

    @Test fun `a merge opens a lane for the merged branch, named by its message`() {
        val rows = rows(
            commit("merge", "m1", "s1", branches = listOf("main"), message = "Merge branch 'audio' into main"),
            commit("s1", "base"),
            commit("m1", "base"),
            commit("base")
        )

        assertThat(rows[0].bottom).containsExactly(
            GraphSegment(0, 0, "main", false, current = true), GraphSegment(0, 1, "audio", false)
        )
        assertThat(rows[1].branch).isEqualTo("audio")
        assertThat(rows[1].lane).isEqualTo(1)
        assertContinuous(rows)
    }

    @Test fun `a line is dotted below commits that are not pulled`() {
        val rows = rows(
            commit("remote", "base", branches = listOf("origin/main"), status = CommitStatus.REMOTE_ONLY),
            commit("local", "base", branches = listOf("main")),
            commit("base")
        )

        assertThat(rows[0].bottom.single().dotted).isTrue()
        assertThat(rows[0].branch).isEqualTo("main")
        assertThat(rows.last().top.map { it.dotted }).containsExactly(true, false)
        assertContinuous(rows)
    }

    @Test fun `a parent listed above its child is put back below`() {
        val rows = rows(commit("old"), commit("new", "old", branches = listOf("main")))

        assertThat(rows.map { it.commit.commitHash }).containsExactly("new", "old").inOrder()
    }
}
