package fr.readonlymain.gitclient.ui.components.workspace

import fr.readonlymain.gitclient.data.model.FileChange

/** One line of the changed files tree: folders group the files they directly contain. */
internal sealed interface ChangeRow {
    data class Folder(val path: String, val files: List<String>, val expanded: Boolean) : ChangeRow
    data class File(val path: String, val nested: Boolean) : ChangeRow {
        val name: String get() = path.substringAfterLast('/')
    }
}

/** Folders first, then the files at the root of the repository. */
internal fun changeRows(files: Collection<String>, collapsed: Collection<String>): List<ChangeRow> {
    val byFolder = files.sorted().groupBy { it.substringBeforeLast('/', "") }
    return buildList {
        byFolder.keys.filter { it.isNotEmpty() }.sorted().forEach { folder ->
            val content = byFolder.getValue(folder)
            val expanded = folder !in collapsed
            add(ChangeRow.Folder(folder, content, expanded))
            if (expanded) content.forEach { add(ChangeRow.File(it, nested = true)) }
        }
        byFolder[""]?.forEach { add(ChangeRow.File(it, nested = false)) }
    }
}

/** No active filter lists everything; several kinds of change add up. */
internal fun filterChanges(
    files: Collection<String>,
    query: String,
    kinds: Set<FileChange>,
    changeOf: (String) -> FileChange,
    selectedOnly: Set<String>?
): List<String> = files.filter { path ->
    path.contains(query.trim(), ignoreCase = true) &&
        (kinds.isEmpty() || changeOf(path) in kinds) &&
        (selectedOnly == null || path in selectedOnly)
}
