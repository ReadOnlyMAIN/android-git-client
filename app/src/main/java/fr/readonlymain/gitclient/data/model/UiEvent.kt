package fr.readonlymain.gitclient.data.model

sealed class UiEvent {
    abstract val message: String

    data class Success(override val message: String) : UiEvent()
    data class Error(override val message: String) : UiEvent()
    data class Info(override val message: String) : UiEvent()
}