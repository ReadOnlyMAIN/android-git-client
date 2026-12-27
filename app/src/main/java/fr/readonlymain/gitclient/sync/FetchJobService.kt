package fr.readonlymain.gitclient.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import fr.readonlymain.gitclient.data.model.FetchInterval
import fr.readonlymain.gitclient.data.model.SyncSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** The periodic background fetch. The system batches it with other work to spare the battery. */
@AndroidEntryPoint
class FetchJobService : JobService() {
    @Inject lateinit var autoFetch: AutoFetch

    private var scope: CoroutineScope? = null

    override fun onStartJob(params: JobParameters): Boolean {
        scope = MainScope().also { jobScope ->
            jobScope.launch {
                try {
                    autoFetch.fetchAll()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Background fetch failed: ${e.javaClass.simpleName}")
                }
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope?.cancel()
        // The next period retries.
        return false
    }

    override fun onDestroy() {
        scope?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FetchJobService"
        internal const val JOB_ID = 2

        /** Replaces the job only when its settings changed, so that the period is not restarted. */
        fun schedule(context: Context, settings: SyncSettings) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (settings.interval == FetchInterval.OFF) {
                scheduler.cancel(JOB_ID)
                return
            }
            val period = TimeUnit.HOURS.toMillis(settings.interval.hours)
            val network = if (settings.unmeteredOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, FetchJobService::class.java))
                .setPeriodic(period)
                .setRequiredNetworkType(network)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .build()
            val pending = scheduler.getPendingJob(JOB_ID)
            if (pending?.intervalMillis == period && pending.requiredNetwork == job.requiredNetwork) return
            if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) Log.w(TAG, "Cannot schedule the fetch job")
        }
    }
}
