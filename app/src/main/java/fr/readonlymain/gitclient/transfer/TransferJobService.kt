package fr.readonlymain.gitclient.transfer

import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * User-initiated data transfer job. It does no Git work itself: while it runs, the system
 * keeps the process alive (and awake) for the transfers owned by [TransferManager].
 */
@AndroidEntryPoint
class TransferJobService : JobService() {

    @Inject lateinit var manager: TransferManager

    private var scope: CoroutineScope? = null

    override fun onStartJob(params: JobParameters): Boolean {
        TransferNotifications.createChannels(this)
        publish(params, manager.transfers.value)
        if (manager.transfers.value.isEmpty()) return false

        active = true
        scope = MainScope().also { jobScope ->
            jobScope.launch {
                manager.transfers
                    .takeWhile { it.isNotEmpty() }
                    .collect {
                        getSystemService(NotificationManager::class.java)
                            .notify(TransferNotifications.PROGRESS_ID, TransferNotifications.progress(this@TransferJobService, it))
                        // Redrawing the notification for every object received would waste battery.
                        delay(NOTIFICATION_INTERVAL_MS)
                    }
                active = false
                jobFinished(params, false)
            }
        }
        return true
    }

    private fun publish(params: JobParameters, transfers: List<Transfer>) {
        setNotification(
            params,
            TransferNotifications.PROGRESS_ID,
            TransferNotifications.progress(this, transfers),
            JOB_END_NOTIFICATION_POLICY_REMOVE
        )
    }

    override fun onStopJob(params: JobParameters): Boolean {
        Log.w(TAG, "Transfer job stopped, reason ${params.stopReason}")
        active = false
        scope?.cancel()
        if (params.stopReason == JobParameters.STOP_REASON_USER) manager.cancelAll()
        // An interrupted Git operation cannot be resumed by rescheduling the job.
        return false
    }

    override fun onDestroy() {
        active = false
        scope?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TransferJobService"
        private const val JOB_ID = 1
        private const val NOTIFICATION_INTERVAL_MS = 500L

        /** Only read and written on the main thread. */
        private var active = false

        /** Scheduling a job that is already running would stop it first. */
        fun ensureRunning(context: Context) {
            if (active) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, TransferJobService::class.java))
                .setUserInitiated(true)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setEstimatedNetworkBytes(
                    JobInfo.NETWORK_BYTES_UNKNOWN.toLong(),
                    JobInfo.NETWORK_BYTES_UNKNOWN.toLong()
                )
                .build()
            try {
                val result = context.getSystemService(JobScheduler::class.java).schedule(job)
                if (result != JobScheduler.RESULT_SUCCESS) Log.w(TAG, "Cannot schedule the transfer job")
            } catch (e: RuntimeException) {
                // The transfer still runs, only without the protection of the job.
                Log.w(TAG, "Cannot schedule the transfer job", e)
            }
        }
    }
}
