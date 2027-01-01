package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.layout.Arrangement.spacedBy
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
import androidx.compose.ui.res.painterResource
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
