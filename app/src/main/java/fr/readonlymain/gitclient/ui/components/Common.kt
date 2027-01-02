package fr.readonlymain.gitclient.ui.components

import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import fr.readonlymain.gitclient.R

/** The shape of one item of a group: round outside, barely between two items. */
fun segmentShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 20.dp else 4.dp
    val bottom = if (index == count - 1) 20.dp else 4.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
fun ScreenTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier.padding(horizontal = 4.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.semantics { heading() }
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 4.dp).semantics { heading() }
    )
}

/** A page with nothing to list: what it is about, and what can be done. */
@Composable
fun EmptyPage(
    icon: Int,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(20.dp).size(32.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Row(horizontalArrangement = spacedBy(8.dp)) { actions() }
    }
}

/** Whether the window is large enough for dialogs rather than bottom sheets. */
val LocalWideWindow = staticCompositionLocalOf { false }

/** How an [AppSheet] is shown. A list dialog keeps its adding button beside "Done". */
enum class SheetStyle { SHEET, DIALOG, LIST_DIALOG }

val LocalSheetStyle = staticCompositionLocalOf { SheetStyle.SHEET }

/** A form or a list: a bottom sheet on phones, a centred dialog on larger screens. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    secure: Boolean = false,
    isList: Boolean = false,
    footer: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val policy = if (secure) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit
    val body = @Composable { modifier: Modifier ->
        Column(
            modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = spacedBy(12.dp)
        ) { content() }
    }
    if (LocalWideWindow.current) {
        val style = if (isList) SheetStyle.LIST_DIALOG else SheetStyle.DIALOG
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(securePolicy = policy)) {
            CompositionLocalProvider(LocalSheetStyle provides style) {
                Surface(
                    Modifier.widthIn(min = 280.dp, max = 560.dp).fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(Modifier.padding(24.dp), verticalArrangement = spacedBy(16.dp)) {
                        Column {
                            Text(
                                title,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.semantics { heading() }
                            )
                            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                        }
                        body(Modifier.weight(1f, fill = false))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isList) {
                                footer()
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
                            } else {
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                                footer()
                            }
                        }
                    }
                }
            }
        }
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        ),
        sheetGesturesEnabled = false,
        dragHandle = null,
        properties = ModalBottomSheetProperties(securePolicy = policy)
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(16.dp),
            verticalArrangement = spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.semantics { heading() }
                    )
                    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
                }
                FilledTonalIconButton(onClick = onDismiss) {
                    Icon(painterResource(R.drawable.ic_filled_close), stringResource(R.string.close))
                }
            }
            body(Modifier.weight(1f, fill = false))
            footer()
        }
    }
}

/** The main action of a sheet: across its width, or among the buttons of the dialog. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SheetButton(text: String, onClick: () -> Unit, enabled: Boolean = true, icon: Int? = null) {
    val label = @Composable {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.padding(end = ButtonDefaults.IconSpacing).size(20.dp))
        }
        Text(text)
    }
    when (LocalSheetStyle.current) {
        SheetStyle.SHEET -> Button(
            onClick = onClick,
            enabled = enabled,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight)
        ) { label() }

        SheetStyle.DIALOG -> TextButton(onClick = onClick, enabled = enabled) { Text(text) }
        SheetStyle.LIST_DIALOG -> FilledTonalButton(
            onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapes()
        ) { label() }
    }
}

/** A message that must not be missed, in the error container. */
@Composable
fun WarningBox(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        Text(text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
    }
}
