package fr.readonlymain.gitclient.ui.components

import com.google.common.truth.Truth.assertThat
import fr.readonlymain.gitclient.data.model.FileChange
import fr.readonlymain.gitclient.data.model.RepositoryStatus
import fr.readonlymain.gitclient.ui.components.workspace.ChangeRow
import fr.readonlymain.gitclient.ui.components.workspace.ChangesTree
import fr.readonlymain.gitclient.ui.components.workspace.filterChanges
import org.junit.Test

class ChangesTreeTest {
    private val files = listOf("project.godot", "scenes/player/body.tscn", "characters/player.gd")

    @Test fun `folders come first and hide their files once collapsed`() {
        assertThat(ChangesTree(files).rows(collapsed = setOf("scenes/player"))).containsExactly(
            ChangeRow.Folder("characters", listOf("characters/player.gd"), expanded = true),
            ChangeRow.File("characters/player.gd", nested = true),
            ChangeRow.Folder("scenes/player", listOf("scenes/player/body.tscn"), expanded = false),
            ChangeRow.File("project.godot", nested = false)
        ).inOrder()
    }

    @Test fun `filters combine the search text, the kinds and the selection`() {
        val status = RepositoryStatus(
            unstaged = files.toSet(),
            unstagedChanges = mapOf("project.godot" to FileChange.ADDED, "characters/player.gd" to FileChange.DELETED)
        )
        fun filtered(query: String, kinds: Set<FileChange>, selected: Set<String>? = null) =
            filterChanges(files, query, kinds, status::changeOf, selected)

        assertThat(filtered("", emptySet())).containsExactlyElementsIn(files)
        assertThat(filtered("PLAYER", emptySet())).containsExactly(files[1], files[2])
        assertThat(filtered("", setOf(FileChange.ADDED, FileChange.DELETED))).containsExactly(files[0], files[2])
        assertThat(filtered("player", setOf(FileChange.MODIFIED), setOf(files[1]))).containsExactly(files[1])
    }
}
