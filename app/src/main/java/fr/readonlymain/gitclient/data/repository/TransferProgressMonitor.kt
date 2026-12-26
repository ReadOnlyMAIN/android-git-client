package fr.readonlymain.gitclient.data.repository

import kotlinx.coroutines.isActive
import org.eclipse.jgit.lib.ProgressMonitor
import kotlin.coroutines.CoroutineContext

/** Forwards JGit progress, and stops the operation when [context] is cancelled. */
internal class TransferProgressMonitor(
    private val context: CoroutineContext,
    private val onProgress: (String, Float) -> Unit
) : ProgressMonitor {
    private var task = ""
    private var total = 0
    private var done = 0
    private var lastPercent = -1

    override fun start(totalTasks: Int) {}

    override fun beginTask(title: String, totalWork: Int) {
        task = title
        total = totalWork
        done = 0
        lastPercent = -1
        report()
    }

    override fun update(completed: Int) {
        done += completed
        if (total > 0) report()
    }

    override fun endTask() {}
    override fun isCancelled() = !context.isActive
    override fun showDuration(enabled: Boolean) {}

    private fun report() {
        // JGit reports once per object: only publish visible changes.
        val percent = if (total > 0) (done * 100L / total).toInt() else -1
        if (percent == lastPercent && percent != -1) return
        lastPercent = percent
        onProgress(task, if (percent < 0) -1f else percent / 100f)
    }
}
