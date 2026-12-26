package fr.readonlymain.gitclient.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import fr.readonlymain.gitclient.MainActivity
import fr.readonlymain.gitclient.R

internal object TransferNotifications {
    const val PROGRESS_ID = 1
    private const val PROGRESS_CHANNEL = "transfer_progress"
    private const val RESULT_CHANNEL = "transfer_result"

    fun createChannels(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(
                    PROGRESS_CHANNEL,
                    context.getString(R.string.channel_transfer_progress),
                    NotificationManager.IMPORTANCE_LOW
                ),
                NotificationChannel(
                    RESULT_CHANNEL,
                    context.getString(R.string.channel_transfer_result),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        )
    }

    fun progress(context: Context, transfers: List<Transfer>): Notification {
        val single = transfers.singleOrNull()
        val title = when {
            single != null -> context.getString(single.key.kind.runningTitle, single.label)
            transfers.isEmpty() -> context.getString(R.string.transfer_starting)
            else -> context.resources.getQuantityString(R.plurals.transfers_running, transfers.size, transfers.size)
        }
        val progress = single?.progress ?: -1f
        val cancel = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, TransferCancelReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(context, PROGRESS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(single?.task?.ifBlank { null })
            .setProgress(100, (progress * 100).toInt().coerceIn(0, 100), progress < 0f)
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, context.getString(R.string.transfer_cancel), cancel)
            .build()
    }

    /** Only used when the app is not on screen; otherwise the snackbar already reports it. */
    fun result(context: Context, transfer: Transfer, failure: Throwable?) {
        val kind = transfer.key.kind
        val title = context.getString(if (failure == null) kind.doneTitle else kind.failedTitle, transfer.label)
        val notification = NotificationCompat.Builder(context, RESULT_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(failure?.localizedMessage)
            .setStyle(failure?.localizedMessage?.let { NotificationCompat.BigTextStyle().bigText(it) })
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)
            .notify(transfer.key.hashCode(), notification)
    }

    private fun openApp(context: Context) = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE
    )

    private val TransferKind.runningTitle
        get() = when (this) {
            TransferKind.CLONE -> R.string.transfer_cloning
            TransferKind.FETCH -> R.string.transfer_fetching
            TransferKind.PULL -> R.string.transfer_pulling
            TransferKind.PUSH -> R.string.transfer_pushing
        }

    private val TransferKind.doneTitle
        get() = when (this) {
            TransferKind.CLONE -> R.string.transfer_cloned
            TransferKind.FETCH -> R.string.transfer_fetched
            TransferKind.PULL -> R.string.transfer_pulled
            TransferKind.PUSH -> R.string.transfer_pushed
        }

    private val TransferKind.failedTitle
        get() = when (this) {
            TransferKind.CLONE -> R.string.transfer_clone_failed
            TransferKind.FETCH -> R.string.transfer_fetch_failed
            TransferKind.PULL -> R.string.transfer_pull_failed
            TransferKind.PUSH -> R.string.transfer_push_failed
        }
}
