package fr.readonlymain.gitclient.data.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BranchColorSlotsTest {
    @Test fun `the main branch gets the primary color and the others their own`() {
        val colors = assignBranchColors(emptyMap(), listOf("feature", "main", "develop"))

        assertThat(colors).containsExactly("main", 0, "develop", 1, "feature", 2)
    }

    @Test fun `creating and deleting branches leaves the other colors alone`() {
        val first = assignBranchColors(emptyMap(), listOf("main", "feature"))
        val second = assignBranchColors(first, listOf("main", "alpha"))

        assertThat(second).containsExactly("main", 0, "feature", 1, "alpha", 1)
        assertThat(assignBranchColors(second, listOf("main", "alpha", "feature"))).isEqualTo(second)
    }

    @Test fun `colors are shared evenly once they are all taken`() {
        val colors = assignBranchColors(emptyMap(), (1..2 * BRANCH_COLOR_COUNT).map { "branch$it" })

        assertThat(colors.values.groupingBy { it }.eachCount().values.toSet()).containsExactly(2)
    }
}
