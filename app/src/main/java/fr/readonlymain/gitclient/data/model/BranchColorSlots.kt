package fr.readonlymain.gitclient.data.model

/** The primary color, followed by the other colors of the graph. */
const val BRANCH_COLOR_COUNT = 10

/** The names a repository usually gives its main branch. */
val MainBranches = setOf("main", "master")

/**
 * Gives each new branch of [names] the color the fewest of them use, and never changes a color
 * already in [saved]: a branch looks the same whatever is checked out, created or deleted.
 * The main branch is served first, so that it gets the primary color.
 */
fun assignBranchColors(saved: Map<String, Int>, names: Collection<String>): Map<String, Int> {
    val slots = LinkedHashMap(saved)
    val uses = IntArray(BRANCH_COLOR_COUNT)
    names.toSet().forEach { name -> slots[name]?.let { uses[it.mod(BRANCH_COLOR_COUNT)]++ } }
    names.filter { it !in slots }.distinct()
        .sortedWith(compareBy({ it !in MainBranches }, { it }))
        .forEach { name ->
            val slot = uses.indices.minBy { uses[it] }
            slots[name] = slot
            uses[slot]++
        }
    return slots
}
