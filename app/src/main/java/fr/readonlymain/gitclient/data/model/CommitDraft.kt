package fr.readonlymain.gitclient.data.model

import kotlinx.serialization.Serializable

/** Keep both fields verbatim, including an unfinished description with no subject yet. */
@Serializable
data class CommitDraft(val subject: String = "", val description: String = "")
