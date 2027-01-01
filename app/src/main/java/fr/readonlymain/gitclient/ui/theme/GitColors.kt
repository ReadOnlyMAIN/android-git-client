package fr.readonlymain.gitclient.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colors of one kind of change: [icon] for graphics, [text] for labels, the containers for diff lines. */
@Immutable
data class ChangeColors(
    val icon: Color,
    val text: Color,
    val container: Color,
    val onContainer: Color
)

/**
 * The colors the Material color scheme has no role for. They do not follow the wallpaper, so that
 * their meaning stays stable. Deleted and conflicted files use the error roles of the scheme.
 */
@Immutable
data class GitColors(
    val added: ChangeColors,
    val modified: ChangeColors,
    val deletedContainer: Color,
    val onDeletedContainer: Color,
    /** Graph lines of the branches other than the current one, which uses the primary color. */
    val branches: List<Color>
)

internal val LightGitColors = GitColors(
    added = ChangeColors(Color(0xFF14893F), Color(0xFF1B6C3A), Color(0xFFC4EECF), Color(0xFF00391A)),
    modified = ChangeColors(Color(0xFFB56A00), Color(0xFF8B5000), Color(0xFFFFDDB8), Color(0xFF2C1600)),
    deletedContainer = Color(0xFFFFDAD6),
    onDeletedContainer = Color(0xFF410002),
    branches = listOf(
        Color(0xFF006532), Color(0xFF814A00), Color(0xFF883B71), Color(0xFF016354), Color(0xFF605800),
        Color(0xFF005E80), Color(0xFF6A429F), Color(0xFF465F00), Color(0xFFA3282B)
    )
)

internal val DarkGitColors = GitColors(
    added = ChangeColors(Color(0xFF81C995), Color(0xFF81C995), Color(0xFF1E3B2A), Color(0xFFD5F5DD)),
    modified = ChangeColors(Color(0xFFFFB870), Color(0xFFFFB870), Color(0xFF4D2C00), Color(0xFFFFDDB8)),
    deletedContainer = Color(0xFF4A2A2A),
    onDeletedContainer = Color(0xFFFFDAD6),
    branches = listOf(
        Color(0xFF81C995), Color(0xFFFFB870), Color(0xFFF2A7D8), Color(0xFF6FE0C8), Color(0xFFE0CF5C),
        Color(0xFF7FD0FF), Color(0xFFD0A6FF), Color(0xFFC3E070), Color(0xFFFF8A80)
    )
)

val LocalGitColors = staticCompositionLocalOf { LightGitColors }
