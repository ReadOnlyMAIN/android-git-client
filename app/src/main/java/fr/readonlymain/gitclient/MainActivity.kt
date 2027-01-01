package fr.readonlymain.gitclient

import fr.readonlymain.gitclient.ui.components.LocalWideWindow
import fr.readonlymain.gitclient.ui.components.workspace.LocalCompactGraph
import fr.readonlymain.gitclient.ui.components.workspace.LocalDefaultMergeMethod
import fr.readonlymain.gitclient.data.ssh.SavedSshAccess
import fr.readonlymain.gitclient.ui.components.HostKeyDialog
import fr.readonlymain.gitclient.sync.AutoFetch
import fr.readonlymain.gitclient.ui.screen.LocalFetchedRepositories
import fr.readonlymain.gitclient.ui.components.AppSnackbar
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.window.core.layout.WindowSizeClass
import dagger.hilt.android.AndroidEntryPoint
import fr.readonlymain.gitclient.data.repository.AndroidLocalNetworkGate
import fr.readonlymain.gitclient.transfer.TransferManager
import fr.readonlymain.gitclient.ui.components.PermissionRequests
import fr.readonlymain.gitclient.ui.components.workspace.LocalDownloadAvatars
import javax.inject.Inject
import fr.readonlymain.gitclient.data.model.AppDestinations
import fr.readonlymain.gitclient.ui.components.NavigationSuiteScaffoldCustom
import fr.readonlymain.gitclient.ui.navigation.AppNavHost
import fr.readonlymain.gitclient.ui.navigation.switchTo
import fr.readonlymain.gitclient.ui.theme.GitClientTheme
import fr.readonlymain.gitclient.ui.theme.ThemeMode
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.readonlymain.gitclient.ui.viewmodel.SettingsViewModel

/** Height of the floating toolbar and its margin. */
private val ToolbarClearance = 80.dp

/**
 * The main entry point of the GitClient application.
 *
 * This activity is responsible for:
 * - Initializing the application's root UI using Jetpack Compose.
 * - Setting up dependency injection via Hilt's [AndroidEntryPoint].
 * - Managing the global [ThemeMode] and applying the [GitClientTheme].
 * - Configuring the [NavigationSuiteScaffold] to provide a responsive navigation UI (e.g., Navigation Rail or Bottom Bar).
 * - Hosting the [AppNavHost] to handle screen transitions between [AppDestinations].
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var transfers: TransferManager
    @Inject lateinit var localNetwork: AndroidLocalNetworkGate
    @Inject lateinit var autoFetch: AutoFetch
    @Inject lateinit var ssh: SavedSshAccess

    override fun onStart() {
        super.onStart()
        autoFetch.onAppOpened()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {

            val navController = rememberNavController()

            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val settings by settingsViewModel.uiState.collectAsStateWithLifecycle()
            val themeMode = settings.theme

            val snackbarHostState = remember { SnackbarHostState() }
            PermissionRequests(transfers, localNetwork)

            val isCompact =
                !currentWindowAdaptiveInfoV2().windowSizeClass.isAtLeastBreakpoint(
                    WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
                    WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND
                )

            CompositionLocalProvider(
                LocalDownloadAvatars provides (settings.showAvatars == true),
                LocalFetchedRepositories provides autoFetch.fetchedRepositories,
                LocalCompactGraph provides settings.compactGraph,
                LocalWideWindow provides !isCompact,
                    LocalDefaultMergeMethod provides settings.mergeMethod
            ) {
                GitClientTheme(themeMode = themeMode) {

                    val backStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = backStackEntry?.destination?.route

                    HostKeyDialog(ssh)

                    NavigationSuiteScaffoldCustom(
                        currentRoute = currentRoute,
                        onChangeRoute = navController::switchTo
                    ) {
                        // The compact workspace toolbar floats where snackbars appear by default.
                        val snackbarOffset =
                            if (isCompact && currentRoute == AppDestinations.WORKSPACE.label) ToolbarClearance
                            else 0.dp
                        Scaffold(
                            containerColor = Color.Transparent,
                            snackbarHost = {
                                SnackbarHost(
                                    hostState = snackbarHostState,
                                    modifier = Modifier.padding(bottom = snackbarOffset)
                                ) { data -> AppSnackbar(data) }
                            }
                        ) { padding ->
                            val screenPadding =
                                if (isCompact) PaddingValues(top = padding.calculateTopPadding()) else padding
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    //.systemBarsPadding()
                                    .padding(screenPadding)
                            ) {
                                AppNavHost(
                                    navController = navController,
                                    themeMode = themeMode,
                                    onThemeChange = { newTheme ->
                                        settingsViewModel.setTheme(newTheme)
                                    },
                                    snackbarHostState = snackbarHostState,
                                    isCompact = isCompact,
                                    settingsViewModel = settingsViewModel
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
