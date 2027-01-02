package fr.readonlymain.gitclient.ui.components

import android.view.View
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import fr.readonlymain.gitclient.ui.theme.GitClientTheme
import fr.readonlymain.gitclient.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FullScreenDialogTest {

    @get:Rule
    val compose = createComposeRule()

    /** A dialog has its own window, whose system bar icons must contrast with the app theme too. */
    private fun assertBarIcons(theme: ThemeMode, dark: Boolean) {
        lateinit var view: View
        compose.setContent {
            GitClientTheme(theme) {
                FullScreenDialog("Title", {}) {
                    view = LocalView.current
                    Text("Content", it)
                }
            }
        }

        compose.runOnIdle {
            val window = (view.parent as DialogWindowProvider).window
            val bars = WindowCompat.getInsetsController(window, view)
            assertEquals(dark, bars.isAppearanceLightStatusBars)
            assertEquals(dark, bars.isAppearanceLightNavigationBars)
        }
    }

    @Test
    fun aLightDialogHasDarkSystemBarIcons() = assertBarIcons(ThemeMode.LIGHT, dark = true)

    @Test
    fun aDarkDialogHasLightSystemBarIcons() = assertBarIcons(ThemeMode.DARK, dark = false)
}
