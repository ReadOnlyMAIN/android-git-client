package fr.readonlymain.gitclient.ui.components.workspace

import fr.readonlymain.gitclient.data.model.CommitInfo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A commit of the history, with the commits a merge brought in. */
data class HistoryEntry(val commit: CommitInfo, val merged: List<CommitInfo> = emptyList()) {
    val isMerge get() = commit.parents.size > 1
}

data class HistoryDay(val date: LocalDate, val entries: List<HistoryEntry>)

/**
 * Lays out a page of the log as a branch reads: the first-parent line of each tip, grouped by day,
 * with the other side of every merge folded into it. Commits keep the order of [commits].
 */
fun historyDays(commits: List<CommitInfo>, zone: ZoneId): List<HistoryDay> {
    val byHash = commits.associateBy { it.commitHash }
    val parents = commits.flatMapTo(HashSet()) { it.parents }

    val line = HashSet<String>()
    commits.filter { it.commitHash !in parents }.forEach { tip ->
        var commit: CommitInfo? = tip
        while (commit != null && line.add(commit.commitHash)) {
            commit = commit.parents.firstOrNull()?.let(byHash::get)
        }
    }

    val folded = HashSet<String>()
    val merged = HashMap<String, Set<String>>()
    commits.filter { it.commitHash in line && it.parents.size > 1 }.forEach { merge ->
        val side = HashSet<String>()
        val pending = ArrayDeque(merge.parents.drop(1))
        while (pending.isNotEmpty()) {
            val commit = byHash[pending.removeFirst()] ?: continue
            if (commit.commitHash in line || !folded.add(commit.commitHash)) continue
            side.add(commit.commitHash)
            pending.addAll(commit.parents)
        }
        merged[merge.commitHash] = side
    }

    return commits.filter { it.commitHash !in folded }
        .map { commit ->
            val side = merged[commit.commitHash].orEmpty()
            HistoryEntry(commit, if (side.isEmpty()) emptyList() else commits.filter { it.commitHash in side })
        }
        .groupBy { Instant.ofEpochSecond(it.commit.commitTime).atZone(zone).toLocalDate() }
        .map { (date, entries) -> HistoryDay(date, entries) }
}

private val MergedBranch = Regex("""^Merge (?:remote-tracking )?branch '([^']+)'|^Merge pull request #\d+ from (\S+)""")

/** The branch a merge message names, when Git or the server wrote it. */
fun mergedBranchName(message: String): String? =
    MergedBranch.find(message)?.let { match -> match.groupValues.drop(1).firstOrNull { it.isNotEmpty() } }

private val ConventionalPrefix = Regex("""^[a-z]+(\([^)]*\))?!?:""")

/** Length of the `type(scope):` prefix of a Conventional Commits subject, or 0. */
fun conventionalPrefixLength(message: String): Int = ConventionalPrefix.find(message)?.value?.length ?: 0
