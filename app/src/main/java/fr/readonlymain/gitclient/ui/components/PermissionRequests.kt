package fr.readonlymain.gitclient.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.readonlymain.gitclient.data.repository.AndroidLocalNetworkGate
import fr.readonlymain.gitclient.transfer.TransferManager

/**
 * Asks for the permissions transfers need. One at a time: Android refuses a request
 * made while another one is on screen.
 *
 * - Local network access, which a transfer is waiting for (Android 17).
 * - Notifications, once; transfers run without them, only unseen.
 */
@SuppressLint("InlinedApi") // Local network requests are only made from Android 17.
@Composable
fun PermissionRequests(transfers: TransferManager, localNetwork: AndroidLocalNetworkGate) {
    val context = LocalContext.current
    val running by transfers.transfers.collectAsStateWithLifecycle()
    val localNetworkRequest by localNetwork.request.collectAsStateWithLifecycle()
    var notificationsAsked by rememberSaveable { mutableStateOf(false) }
    var requesting by rememberSaveable { mutableStateOf(false) }

    val localNetworkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        requesting = false
        localNetwork.request.value?.complete(granted)
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        requesting = false
    }

    LaunchedEffect(running.isNotEmpty(), localNetworkRequest, requesting) {
        if (requesting) return@LaunchedEffect
        if (localNetworkRequest?.isCompleted == false) {
            requesting = true
            localNetworkLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else if (running.isNotEmpty() && !notificationsAsked &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationsAsked = true
            requesting = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
