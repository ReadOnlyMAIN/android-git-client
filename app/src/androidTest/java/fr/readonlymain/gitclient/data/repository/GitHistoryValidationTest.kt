package fr.readonlymain.gitclient.data.repository

import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.junit.Test
import java.io.File
import java.util.UUID

class GitHistoryValidationTest {
    @Test fun generated_history_is_complete_and_repeat_reads_remain_consistent(): Unit = runBlocking {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "history-${UUID.randomUUID()}")
        try {
            Git.init().setDirectory(root).setInitialBranch("main").call().use { git ->
                repeat(200) { index ->
                    File(root, "file.txt").writeText("revision $index")
                    git.add().addFilepattern(".").call()
                    git.commit().setMessage("revision $index").setAuthor("Test", "test@example.invalid")
                        .setCommitter("Test", "test@example.invalid").call()
                }
            }
            val repository = DefaultGitRepository()
            val start = SystemClock.elapsedRealtime()
            val page = repository.getCommits(root.path, "main", 25)
            val pageMs = SystemClock.elapsedRealtime() - start
            assertThat(page).hasSize(25)
            val detailsStart = SystemClock.elapsedRealtime()
            var filesMs = -1L
            val details = repository.getCommitDetails(root.path, page.first().commitHash) { preview ->
                filesMs = SystemClock.elapsedRealtime() - detailsStart
                assertThat(preview.files).containsKey("file.txt")
            }
            val detailsMs = SystemClock.elapsedRealtime() - detailsStart
            assertThat(details.lineStats).containsKey("file.txt")
            Log.i("AGitValidation", "First 25: ${pageMs}ms files=${filesMs}ms details=${detailsMs}ms")
            val fullStart = SystemClock.elapsedRealtime()
            val first = repository.getCommits(root.path, "main")
            val remainingMs = SystemClock.elapsedRealtime() - fullStart
            val warmStart = SystemClock.elapsedRealtime()
            val second = repository.getCommits(root.path, "main")
            val warmMs = SystemClock.elapsedRealtime() - warmStart
            Log.i("AGitValidation", "200-commit history: remaining=${remainingMs}ms repeat=${warmMs}ms")
            assertThat(first).hasSize(200)
            assertThat(first.first().commitMessage).isEqualTo("revision 199")
            assertThat(second).isSameInstanceAs(first)
            // Timings are reported, not a flaky hardware-dependent pass/fail threshold.
        } finally {
            root.deleteRecursively()
        }
    }
}
