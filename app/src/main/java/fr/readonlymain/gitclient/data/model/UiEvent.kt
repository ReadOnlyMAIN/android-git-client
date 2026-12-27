package fr.readonlymain.gitclient.data.model

sealed class UiEvent {
    abstract val message: String

    data class Success(override val message: String) : UiEvent()
    /** [detail] is what the "Copy" action gives, when the message is a summary of it. */
    data class Error(override val message: String, val detail: String = message) : UiEvent()
    data class Info(override val message: String) : UiEvent()
}