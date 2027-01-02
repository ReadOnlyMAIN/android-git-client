package fr.readonlymain.gitclient.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import fr.readonlymain.gitclient.ui.components.workspace.WorkingBar
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.ui.components.DialogSystemBars
import fr.readonlymain.gitclient.data.model.DiffSource
import fr.readonlymain.gitclient.ui.components.workspace.ChangesPanel
import fr.readonlymain.gitclient.ui.components.workspace.CommitField
import fr.readonlymain.gitclient.ui.components.workspace.DiscardButton
import fr.readonlymain.gitclient.ui.viewmodel.WorkspaceUiState

/**
 * Below [ScrollBelow], typically with the keyboard open, the files keep a fixed size and scroll above
 * the message, which stays in view. Below [ScrollAllBelow] the message scrolls along with them.
 */
private val ScrollBelow = 560.dp
private val ScrollAllBelow = 320.dp
private val ScrolledPanelHeight = 360.dp

/**
 * The single commit screen of phones: the changes and the message. In the discard mode, Back leaves
 * the mode first.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CommitScreen(
    state: WorkspaceUiState,
    subject: TextFieldState,
    description: TextFieldState,
    onDismiss: () -> Unit,
    onCommit: (String, () -> Unit) -> Unit,
    onFilesChecked: (Collection<String>, Boolean) -> Unit,
    onShowDiff: (String, DiffSource) -> Unit,
    onStartDiscard: (String?) -> Unit,
    onCancelDiscard: () -> Unit,
    onRequestDiscard: () -> Unit,
    onAbortMerge: () -> Unit = {}
) {
    val picking = state.discardSelection
    val motion = MaterialTheme.motionScheme
    val back = if (picking != null) onCancelDiscard else onDismiss

    BasicAlertDialog(
        onDismissRequest = back,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        DialogSystemBars()
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (picking != null) stringResource(R.string.selected_count, picking.size)
                            else stringResource(if (state.merge == null) R.string.commit else R.string.commit_merge)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = back) {
                            if (picking != null) {
                                Icon(painterResource(R.drawable.ic_filled_close), stringResource(R.string.cancel))
                            } else {
                                Icon(painterResource(R.drawable.ic_filled_arrow_back), stringResource(R.string.back))
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            BoxWithConstraints(
                Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
            ) {
                val cramped = maxHeight < ScrollBelow
                val scrollsAll = maxHeight < ScrollAllBelow
                val allScroll = rememberScrollState()
                val filesScroll = rememberScrollState()
                Column(
                    if (scrollsAll) Modifier.verticalScroll(allScroll) else Modifier.fillMaxSize(),
                    verticalArrangement = spacedBy(8.dp)
                ) {
                    // This screen covers the toolbar that names the running action elsewhere.
                    state.working?.let { WorkingBar(it.resolve(LocalResources.current), Modifier) }
                    // A single call site: the panel keeps its filter and focus when the keyboard opens.
                    Box(
                        when {
                            scrollsAll -> Modifier
                            cramped -> Modifier.weight(1f).verticalScroll(filesScroll)
                            else -> Modifier.weight(1f)
                        }
                    ) {
                        ChangesPanel(
                            state = state,
                            onFilesChecked = onFilesChecked,
                            onShowDiff = onShowDiff,
                            onStartDiscard = onStartDiscard,
                            onCancelDiscard = onCancelDiscard,
                            onRequestDiscard = onRequestDiscard,
                            standalone = false,
                            modifier = if (cramped) Modifier.height(ScrolledPanelHeight) else Modifier.fillMaxSize()
                        )
                    }
                    val bottom = Modifier.padding(bottom = 8.dp)
                    AnimatedContent(
                        picking != null,
                        transitionSpec = {
                            fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) using
                                SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() }
                        },
                        contentAlignment = Alignment.BottomCenter,
                        label = "commit or discard"
                    ) { discarding ->
                        if (discarding) {
                            DiscardButton(picking?.size ?: 0, onRequestDiscard, bottom)
                        } else {
                            CommitField(
                                subject, description, state.canCommit && state.working == null, onCommit, bottom,
                                onAbortMerge.takeIf { state.merge != null }
                            )
                        }
                    }
                }
            }
        }
    }
}
