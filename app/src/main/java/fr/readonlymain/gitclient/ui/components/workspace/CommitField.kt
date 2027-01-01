package fr.readonlymain.gitclient.ui.components.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import fr.readonlymain.gitclient.R
import fr.readonlymain.gitclient.data.model.commitMessage
import fr.readonlymain.gitclient.ui.theme.LocalGitColors
import androidx.compose.foundation.text.BasicTextField

/** Git tools cut longer summaries. */
private const val SUBJECT_LENGTH = 50

/**
 * One field for the subject and the description of a commit, with its button. Enter in the subject
 * opens the description.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun CommitField(
    subject: TextFieldState,
    description: TextFieldState,
    canCommit: Boolean,
    onCommit: (String, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    /** Set during a merge, which the button then commits and another one abandons. */
    onAbortMerge: (() -> Unit)? = null
) {
    var aborting by remember { mutableStateOf(false) }
    val subjectInteraction = remember { MutableInteractionSource() }
    val descriptionInteraction = remember { MutableInteractionSource() }
    val subjectFocused by subjectInteraction.collectIsFocusedAsState()
    val descriptionFocused by descriptionInteraction.collectIsFocusedAsState()
    val focused = subjectFocused || descriptionFocused
    var opened by rememberSaveable { mutableStateOf(false) }
    var focusDescription by remember { mutableStateOf(false) }
    val descriptionFocus = remember { FocusRequester() }
    val showDescription = opened || description.text.isNotEmpty()
    val colors = MaterialTheme.colorScheme

    // An empty description folds away once left.
    var descriptionWasFocused by remember { mutableStateOf(false) }
    LaunchedEffect(descriptionFocused) {
        if (descriptionFocused) {
            opened = true
            descriptionWasFocused = true
        } else if (descriptionWasFocused) {
            descriptionWasFocused = false
            if (description.text.isBlank()) {
                description.edit { delete(0, length) }
                opened = false
            }
        }
    }

    // Closing the keyboard leaves the focus where it was: release it, as the user is done typing.
    val focusManager = LocalFocusManager.current
    val keyboardVisible = WindowInsets.isImeVisible
    var keyboardWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(keyboardVisible) {
        if (keyboardWasVisible && !keyboardVisible && focused) focusManager.clearFocus()
        keyboardWasVisible = keyboardVisible
    }

    LaunchedEffect(focusDescription) {
        if (focusDescription) {
            descriptionFocus.requestFocus()
            focusDescription = false
        }
    }

    if (aborting && onAbortMerge != null) {
        AbortMergeDialog(onDismiss = { aborting = false }, onAbort = onAbortMerge)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) colors.primary else colors.outline)
    ) {
        Column {
            Input(
                state = subject,
                label = stringResource(R.string.commit_message),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                interaction = subjectInteraction,
                maxLines = 3,
                // A subject is one line: a line break moves on to the description instead.
                transformation = InputTransformation {
                    val newline = asCharSequence().indexOf('\n')
                    if (newline >= 0) {
                        delete(newline, newline + 1)
                        opened = true
                        focusDescription = true
                    }
                },
                keyboard = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next
                ),
                onNext = {
                    opened = true
                    focusDescription = true
                }
            )
            if (showDescription) {
                SubjectEnd()
                Input(
                    state = description,
                    label = stringResource(R.string.commit_description),
                    style = MaterialTheme.typography.bodyMedium,
                    interaction = descriptionInteraction,
                    maxLines = 4,
                    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.focusRequester(descriptionFocus)
                )
            }
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val length = subject.text.length
                Text(
                    stringResource(R.string.subject_length, length, SUBJECT_LENGTH),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (length > SUBJECT_LENGTH) LocalGitColors.current.modified.text
                    else colors.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                if (onAbortMerge != null) {
                    TextButton(onClick = { aborting = true }) {
                        Text(stringResource(R.string.abort_merge), color = colors.error)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Button(
                    onClick = {
                        onCommit(commitMessage(subject.text.toString(), description.text.toString())) {
                            subject.edit { delete(0, length) }
                            description.edit { delete(0, length) }
                            opened = false
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    enabled = canCommit && subject.text.isNotBlank()
                ) {
                    Icon(
                        painterResource(R.drawable.ic_filled_add_circle),
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize)
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(if (onAbortMerge == null) R.string.commit else R.string.commit_merge))
                }
                }
            }
        }
    }
}

@Composable
private fun Input(
    state: TextFieldState,
    label: String,
    style: TextStyle,
    interaction: MutableInteractionSource,
    maxLines: Int,
    keyboard: KeyboardOptions,
    modifier: Modifier = Modifier,
    transformation: InputTransformation? = null,
    onNext: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        state = state,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = label },
        inputTransformation = transformation,
        textStyle = style.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        interactionSource = interaction,
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = maxLines),
        keyboardOptions = keyboard,
        onKeyboardAction = { default -> if (onNext != null) onNext() else default() },
        decorator = { field ->
            Box(Modifier.padding(16.dp)) {
                if (state.text.isEmpty()) Text(label, style = style, color = colors.onSurfaceVariant)
                field()
            }
        }
    )
}

@Composable
private fun SubjectEnd() {
    val line = MaterialTheme.colorScheme.outline
    Canvas(Modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            line, Offset.Zero, Offset(size.width, 0f), size.height,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
        )
    }
    Box(Modifier.fillMaxWidth().padding(end = 12.dp), contentAlignment = Alignment.TopEnd) {
        Text(
            stringResource(R.string.subject_end),
            style = MaterialTheme.typography.labelSmall,
            color = line
        )
    }
}
