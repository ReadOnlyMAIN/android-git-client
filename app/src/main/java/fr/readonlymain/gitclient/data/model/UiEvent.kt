package fr.readonlymain.gitclient.data.model

sealed class UiEvent {
    abstract val message: UiText

    data class Success(override val message: UiText) : UiEvent()
    /** [detail] is what the "Copy" action gives, when the message is a summary of it. */
    data class Error(override val message: UiText, val detail: String = "") : UiEvent()
    data class Info(override val message: UiText) : UiEvent()
}
