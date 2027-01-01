package fr.readonlymain.gitclient.ui.viewmodel

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import fr.readonlymain.gitclient.data.model.CommitDraft
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A single editing session shared by the compact and wide layouts. */
internal class CommitDraftEditor(
    val path: String,
    initial: CommitDraft,
    private val save: suspend (CommitDraft) -> Unit
) {
    val subject = TextFieldState(initial.subject)
    val description = TextFieldState(initial.description)
    private var proposal by mutableStateOf<String?>(null)
    private var saved = initial
    private val writes = Mutex()

    fun propose(message: String?) {
        if (proposal != null && proposal != message && subject.text.toString() == proposal) subject.clearText()
        proposal = null
        if (!message.isNullOrBlank() && subject.text.isEmpty()) {
            proposal = message
            subject.edit { append(message) }
        }
    }

    fun content() = CommitDraft(subject.text.toString(), description.text.toString())

    private fun draft(): CommitDraft {
        val fields = content()
        return if (fields.subject == proposal) fields.copy(subject = "") else fields
    }

    @OptIn(FlowPreview::class)
    suspend fun observe(persist: suspend () -> Unit) {
        try {
            snapshotFlow { draft() }.debounce(350).collect { persist() }
        } finally {
            // Finish saving before the next repository's editor is opened.
            withContext(NonCancellable) { persist() }
        }
    }

    suspend fun flush() = writes.withLock {
        val latest = draft()
        if (latest != saved) {
            save(latest)
            saved = latest
        }
    }

    suspend fun committed(submitted: CommitDraft) {
        if (content() != submitted) return
        subject.clearText()
        description.clearText()
        flush()
    }
}
