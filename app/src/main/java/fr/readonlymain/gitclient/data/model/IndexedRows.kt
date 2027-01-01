package fr.readonlymain.gitclient.data.model

/** Index runs of similar rows without allocating the individual rows until the list requests them. */
internal class IndexedRows<T> : AbstractList<T>() {
    private class Run<T>(val start: Int, val row: (Int) -> T)

    private val runs = mutableListOf<Run<T>>()
    override var size = 0
        private set

    fun append(count: Int, row: (Int) -> T) {
        if (count == 0) return
        require(count > 0)
        runs.add(Run(size, row))
        size += count
    }

    override fun get(index: Int): T {
        if (index !in indices) throw IndexOutOfBoundsException("Row $index of $size")
        val match = runs.binarySearchBy(index) { it.start }
        val run = runs[if (match >= 0) match else -match - 2]
        return run.row(index - run.start)
    }
}
