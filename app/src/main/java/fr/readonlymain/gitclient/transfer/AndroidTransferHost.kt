package fr.readonlymain.gitclient.transfer

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class AndroidTransferHost @Inject constructor(
    @ApplicationContext private val context: Context
) : TransferHost {

    override fun onTransferStarted() = TransferJobService.ensureRunning(context)

    override fun onTransferFinished(transfer: Transfer, failure: Throwable?) {
        val process = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(process)
        if (process.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return
        TransferNotifications.createChannels(context)
        TransferNotifications.result(context, transfer, failure)
    }
}

/** Handles the cancel action of the progress notification. */
@AndroidEntryPoint
class TransferCancelReceiver : BroadcastReceiver() {
    @Inject lateinit var manager: TransferManager

    override fun onReceive(context: Context, intent: Intent) = manager.cancelAll()
}
