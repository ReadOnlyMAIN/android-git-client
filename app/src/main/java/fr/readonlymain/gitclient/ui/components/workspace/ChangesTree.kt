package fr.readonlymain.gitclient.ui.components.workspace

import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.data.model.IndexedRows

/** One line of the changed files tree: folders group the files they directly contain. */
internal sealed interface ChangeRow {
    data class Folder(val path: String, val files: List<String>, val expanded: Boolean) : ChangeRow
    data class File(val path: String, val nested: Boolean) : ChangeRow {
        val name: String get() = path.substringAfterLast('/')
    }
}

/** Folders first, then the files at the root of the repository. */
internal class ChangesTree(files: Collection<String>) {
    private val byFolder = files.groupBy { it.substringBeforeLast('/', "") }
        .mapValues { (_, paths) -> paths.sorted() }
    private val folders = byFolder.keys.filter { it.isNotEmpty() }.sorted()

    fun rows(collapsed: Set<String>): List<ChangeRow> = IndexedRows<ChangeRow>().apply {
        for (folder in folders) {
            val content = byFolder.getValue(folder)
            val expanded = folder !in collapsed
            append(1) { ChangeRow.Folder(folder, content, expanded) }
            if (expanded) append(content.size) { ChangeRow.File(content[it], nested = true) }
        }
        byFolder[""]?.let { paths ->
            append(paths.size) { ChangeRow.File(paths[it], nested = false) }
        }
    }
}

/** No active filter lists everything; several kinds of change add up. */
internal fun filterChanges(
    files: Collection<String>,
    query: String,
    kinds: Set<FileChange>,
    changeOf: (String) -> FileChange,
    selectedOnly: Set<String>?
): List<String> {
    val term = query.trim()
    return files.filter { path ->
        (selectedOnly == null || path in selectedOnly) &&
            (kinds.isEmpty() || changeOf(path) in kinds) &&
            (term.isEmpty() || path.contains(term, ignoreCase = true))
    }
}
