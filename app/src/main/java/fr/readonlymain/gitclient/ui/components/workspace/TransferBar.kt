package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import fr.readonlymain.gitclient.ui.viewmodel.TransferResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import fr.readonlymain.gitclient.data.model.UiText
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.transfer.Transfer
import fr.readonlymain.gitclient.transfer.TransferKind

/** The running fetch, pull or push, in the place of the buttons that start them. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferBar(transfer: Transfer, actions: TransferActions, modifier: Modifier = Modifier) {
    val (title, cancel) = when (transfer.key.kind) {
        TransferKind.PULL -> R.string.pulling to actions.onPull
        TransferKind.PUSH -> R.string.pushing to actions.onPush
        else -> R.string.fetching to actions.onSynchronize
    }
    val measured = transfer.progress >= 0f
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 3.dp
    ) {
        Row(
            Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = spacedBy(4.dp)) {
                Row(horizontalArrangement = spacedBy(8.dp)) {
                    Text(
                        listOfNotNull(
                            stringResource(title),
                            stringResource(R.string.percent, (transfer.progress * 100).toInt()).takeIf { measured }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        transfer.task,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (measured) LinearWavyProgressIndicator({ transfer.progress }, Modifier.fillMaxWidth())
                else LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            }
            IconButton(onClick = cancel) {
                Icon(painterResource(R.drawable.ic_filled_close), stringResource(R.string.cancel))
            }
        }
    }
}

private sealed interface Exchange {
    data object Idle : Exchange
    data class Running(val transfer: Transfer) : Exchange
    data class Working(val label: String) : Exchange
    data class Done(val result: TransferResult) : Exchange
}

/**
 * The buttons that start a transfer widen into its progress, then show its result before they come
 * back. Checkouts, merges and deletions show
 * their progress in the same place.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferArea(
    transfer: Transfer?,
    result: TransferResult?,
    actions: TransferActions,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopStart,
    barModifier: Modifier = Modifier,
    working: UiText? = null,
    buttons: @Composable () -> Unit
) {
    val motion = MaterialTheme.motionScheme
    val label = working?.resolve(LocalResources.current)
    val target = when {
        transfer != null -> Exchange.Running(transfer)
        label != null -> Exchange.Working(label)
        result != null -> Exchange.Done(result)
        else -> Exchange.Idle
    }
    AnimatedContent(
        targetState = target,
        modifier = modifier,
        contentAlignment = alignment,
        // Progress updates the bar in place.
        contentKey = { it::class },
        transitionSpec = {
            fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) using
                SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() }
        },
        label = "transfer"
    ) { exchange ->
        when (exchange) {
            Exchange.Idle -> buttons()
            is Exchange.Running -> TransferBar(exchange.transfer, actions, barModifier)
            is Exchange.Working -> WorkingBar(exchange.label, barModifier)
            is Exchange.Done -> ResultBar(exchange.result, barModifier)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WorkingBar(label: String, modifier: Modifier) {
    Surface(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 3.dp
    ) {
        Column(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ResultBar(result: TransferResult, modifier: Modifier) {
    val remote = result.remote
    val text = when (result.kind) {
        TransferKind.PUSH ->
            if (remote != null) stringResource(R.string.pushed_to, remote) else stringResource(R.string.pushed)
        TransferKind.PULL ->
            if (remote != null) stringResource(R.string.pulled_from, remote) else stringResource(R.string.pulled)
        else -> stringResource(R.string.synchronized_done)
    }
    Surface(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 3.dp
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp),
            horizontalArrangement = spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(R.drawable.ic_outlined_check), null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}
