package fr.readonlymain.gitclient.ui.components.workspace

import fr.readonlymain.gitclient.data.model.CommitInfo
import fr.readonlymain.gitclient.data.model.CommitStatus
import fr.readonlymain.gitclient.data.model.MainBranches
import java.util.PriorityQueue

/** Part of a line over half a row, from one lane to another. */
data class GraphSegment(val from: Int, val to: Int, val branch: String?, val dotted: Boolean,
                        /** On the line of the checked-out branch, which is drawn stronger. */
                        val current: Boolean = false)

/** A commit of the graph: its node, then the lines of the upper and lower halves of its row. */
data class GraphRow(
    val commit: CommitInfo,
    val lane: Int,
    val branch: String?,
    val top: List<GraphSegment>,
    val bottom: List<GraphSegment>
) {
    /** The rightmost lane drawn in this row, which the text must clear. */
    val lastLane = maxOf(
        lane, top.maxOfOrNull { maxOf(it.from, it.to) } ?: 0, bottom.maxOfOrNull { maxOf(it.from, it.to) } ?: 0
    )
}

private data class Lane(val expects: String, val branch: String?, val dotted: Boolean, val current: Boolean)

/** `origin/main` and `main` are one branch of the graph. */
fun localBranchName(name: String, remotes: Set<String>): String =
    if (name.substringBefore('/') in remotes) name.substringAfter('/') else name

/**
 * Assigns each commit a lane, children above their parents. The first parent of a commit stays in
 * its lane and the other parents branch out of it. Lines that end on the same commit meet there.
 */
fun graphRows(commits: List<CommitInfo>, current: String, remotes: Set<String>): List<GraphRow> {
    val ordered = childrenFirst(commits)
    val byHash = commits.associateBy { it.commitHash }
    fun names(commit: CommitInfo) = commit.branches.map { localBranchName(it, remotes) }

    fun firstParents(tip: CommitInfo?): Set<String> {
        val line = HashSet<String>()
        var next = tip
        while (next != null && line.add(next.commitHash)) next = next.parents.firstOrNull()?.let(byHash::get)
        return line
    }

    // The main branch keeps its line, whichever branch was drawn above it. Names, and so colors, must
    // not depend on the checked-out branch, which only makes its own line stronger.
    val main = commits.firstNotNullOfOrNull { commit -> names(commit).find { it in MainBranches } }
    val mainline = firstParents(commits.firstOrNull { main in names(it) })
    val currentLine = firstParents(commits.firstOrNull { current in it.branches })

    val lanes = ArrayList<Lane?>()
    fun free(): Int = lanes.indexOf(null).takeIf { it >= 0 } ?: lanes.size.also { lanes.add(null) }

    return ordered.map { commit ->
        val hash = commit.commitHash
        val incoming = lanes.indices.filter { lanes[it]?.expects == hash }
        val node = incoming.firstOrNull() ?: free()
        val tips = names(commit)
        val branch = when {
            hash in mainline -> main
            else -> lanes.getOrNull(node)?.branch ?: tips.firstOrNull()
        }
        val top = lanes.mapIndexedNotNull { index, lane ->
            lane?.let { GraphSegment(index, if (index in incoming) node else index, it.branch, it.dotted, it.current) }
        }
        incoming.forEach { lanes[it] = null }

        val dotted = commit.status == CommitStatus.REMOTE_ONLY
        val bottom = lanes.mapIndexedNotNullTo(ArrayList()) { index, lane ->
            lane?.let { GraphSegment(index, index, it.branch, it.dotted, it.current) }
        }
        while (lanes.size <= node) lanes.add(null)
        commit.parents.forEachIndexed { position, parent ->
            if (position == 0) {
                val strong = hash in currentLine
                lanes[node] = Lane(parent, branch, dotted, strong)
                bottom.add(GraphSegment(node, node, branch, dotted, strong))
            } else {
                var target = lanes.indexOfFirst { it?.expects == parent }
                if (target < 0) {
                    val merged = mergedBranchName(commit.commitMessage)?.let { localBranchName(it, remotes) }
                    // The node's own lane stays taken, even once its first parent line ends.
                    target = lanes.indices.firstOrNull { lanes[it] == null && it != node } ?: lanes.size
                    if (target == lanes.size) lanes.add(null)
                    lanes[target] = Lane(parent, merged, dotted, merged == current)
                }
                bottom.add(GraphSegment(node, target, lanes[target]?.branch, dotted, lanes[target]?.current == true))
            }
        }
        while (lanes.isNotEmpty() && lanes.last() == null) lanes.removeAt(lanes.lastIndex)
        GraphRow(commit, node, branch, top, bottom)
    }
}

/** Keeps the given order, except where skewed clocks put a parent above one of its children. */
private fun childrenFirst(commits: List<CommitInfo>): List<CommitInfo> {
    val index = commits.withIndex().associate { it.value.commitHash to it.index }
    val children = IntArray(commits.size)
    commits.forEach { commit -> commit.parents.forEach { parent -> index[parent]?.let { children[it]++ } } }
    val ready = PriorityQueue<Int>()
    commits.indices.filter { children[it] == 0 }.forEach(ready::add)
    return buildList {
        while (ready.isNotEmpty()) {
            val commit = commits[ready.remove()]
            add(commit)
            commit.parents.forEach { parent ->
                index[parent]?.let { if (--children[it] == 0) ready.add(it) }
            }
        }
    }
}
