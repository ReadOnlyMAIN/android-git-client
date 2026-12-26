package fr.readonlymain.gitclient.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

internal const val TARGET_PACKAGE = "fr.readonlymain.gitclient"
private const val UI_TIMEOUT_MS = 5_000L

/**
 * Records the code worth compiling ahead of time. Import a repository with a few hundred
 * commits and select it beforehand, so that the history list is part of the profile.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    /** Kept apart: only the startup path belongs to the dex layout profile. */
    @Test
    fun startup() = rule.collect(packageName = TARGET_PACKAGE, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
    }

    @Test
    fun mainScreens() = rule.collect(packageName = TARGET_PACKAGE) {
        pressHome()
        startActivityAndWait()
        scrollHistory()
        for (tab in listOf("Repositories", "Settings", "Workspace")) {
            device.wait(Until.findObject(By.text(tab)), UI_TIMEOUT_MS)?.click()
            device.waitForIdle()
        }
    }
}

internal fun MacrobenchmarkScope.scrollHistory() {
    val list = device.wait(Until.findObject(By.scrollable(true)), UI_TIMEOUT_MS) ?: return
    // Keeps the gesture away from the system navigation areas.
    list.setGestureMargin(device.displayWidth / 5)
    list.fling(Direction.DOWN)
    device.waitForIdle()
    list.fling(Direction.UP)
    device.waitForIdle()
}
