package fr.readonlymain.gitclient.ui

import android.content.res.Configuration
import androidx.test.platform.app.InstrumentationRegistry
import fr.readonlymain.gitclient.R
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class PluralStringsTest {

    /** The plural rules follow the locale of the device: the texts are only written in English. */
    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.let { context ->
        val english = Configuration(context.resources.configuration).apply { setLocale(Locale.US) }
        context.createConfigurationContext(english).resources
    }

    private fun quantity(id: Int, done: Int, total: Int, vararg more: Any) =
        resources.getQuantityString(id, total, done, total, *more)

    @Test
    fun theNounFollowsTheTotal() {
        val expected = mapOf(
            R.plurals.blocks_in_commit to listOf(
                "0 of 0 blocks in the next commit",
                "1 of 1 block in the next commit",
                "1 of 3 blocks in the next commit"
            ),
            R.plurals.conflicts_resolved to listOf(
                "0 of 0 conflicts resolved",
                "1 of 1 conflict resolved",
                "1 of 3 conflicts resolved"
            ),
            R.plurals.conflicts_in_file to listOf(
                "0 of 0 conflicts resolved in this file",
                "1 of 1 conflict resolved in this file",
                "1 of 3 conflicts resolved in this file"
            )
        )

        expected.forEach { (id, texts) ->
            assertEquals(texts, listOf(quantity(id, 0, 0), quantity(id, 1, 1), quantity(id, 1, 3)))
        }
    }

    @Test
    fun theSelectionDuringAMergeFollowsTheNumberOfFiles() {
        val id = R.plurals.files_selected_merge

        assertEquals("0 of 0 files · 0 from the merge", quantity(id, 0, 0, 0))
        assertEquals("1 of 1 file · 1 from the merge", quantity(id, 1, 1, 1))
        assertEquals("2 of 3 files · 1 from the merge", quantity(id, 2, 3, 1))
    }
}
