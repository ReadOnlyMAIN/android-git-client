package fr.readonlymain.gitclient.ui.components

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.ui.components.workspace.conventionalPrefixLength
import fr.readonlymain.gitclient.ui.components.workspace.historyDays
import fr.readonlymain.gitclient.ui.components.workspace.mergedBranchName
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class HistorySectionsTest {
    private val day = 86_400L

    private fun commit(hash: String, time: Long, vararg parents: String) =
        CommitInfo(hash, "Author", "", hash, "", commitTime = time, parents = parents.toList())

    private fun layout(vararg commits: CommitInfo) = historyDays(commits.toList(), ZoneOffset.UTC)
        .flatMap { it.entries }.map { entry -> entry.commit.commitHash to entry.merged.map { it.commitHash } }

    @Test fun `a merge folds the commits of the merged branch`() {
        assertThat(
            layout(
                commit("merge", 5 * day, "main2", "side2"),
                commit("side2", 4 * day, "side1"),
                commit("main2", 3 * day, "main1"),
                commit("side1", 2 * day, "main1"),
                commit("main1", day)
            )
        ).containsExactly(
            "merge" to listOf("side2", "side1"), "main2" to emptyList<String>(), "main1" to emptyList<String>()
        ).inOrder()
    }

    @Test fun `diverged local and remote tips both stay visible`() {
        assertThat(
            layout(commit("remote", 3 * day, "base"), commit("local", 2 * day, "base"), commit("base", day))
                .map { it.first }
        ).containsExactly("remote", "local", "base").inOrder()
    }

    @Test fun `commits are grouped by local day`() {
        val days = historyDays(
            listOf(commit("b", day + 10, "a"), commit("a", day - 10)), ZoneOffset.UTC
        )
        assertThat(days.map { it.date }).containsExactly(LocalDate.ofEpochDay(1), LocalDate.ofEpochDay(0)).inOrder()
    }

    @Test fun `messages name merged branches and conventional prefixes`() {
        assertThat(mergedBranchName("Merge branch 'audio-mix' into develop")).isEqualTo("audio-mix")
        assertThat(mergedBranchName("Merge pull request #4 from someone/fix")).isEqualTo("someone/fix")
        assertThat(mergedBranchName("Update readme")).isNull()
        assertThat(conventionalPrefixLength("fix(input)!: pads")).isEqualTo("fix(input)!:".length)
        assertThat(conventionalPrefixLength("Merge: nothing")).isEqualTo(0)
    }
}
