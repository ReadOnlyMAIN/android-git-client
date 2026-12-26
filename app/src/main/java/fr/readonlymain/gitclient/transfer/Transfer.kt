package fr.readonlymain.gitclient.transfer

enum class TransferKind { CLONE, FETCH, PULL, PUSH }

/** [repositoryPath] is the repository, or for a clone the directory that receives it. */
data class TransferKey(val kind: TransferKind, val repositoryPath: String)

/** [progress] goes from 0 to 1, or is negative while it cannot be measured. */
data class Transfer(
    val key: TransferKey,
    val label: String,
    val task: String = "",
    val progress: Float = -1f
)

/** Platform side of the transfers: keeps the process alive and reports outcomes. */
interface TransferHost {
    fun onTransferStarted()
    fun onTransferFinished(transfer: Transfer, failure: Throwable?)

    object None : TransferHost {
        override fun onTransferStarted() = Unit
        override fun onTransferFinished(transfer: Transfer, failure: Throwable?) = Unit
    }
}
