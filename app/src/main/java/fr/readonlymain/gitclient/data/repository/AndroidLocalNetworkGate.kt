package fr.readonlymain.gitclient.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Since Android 17, reaching a server of the local network needs a runtime permission. */
@Singleton
class AndroidLocalNetworkGate @Inject constructor(
    @ApplicationContext private val context: Context
) : LocalNetworkGate {
    private val requests = Mutex()
    private val pending = MutableStateFlow<CompletableDeferred<Boolean>?>(null)

    /** A permission request waiting for the visible screen to show it. */
    val request = pending.asStateFlow()

    override suspend fun awaitAccess(url: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN || isGranted()) return
        if (!withContext(Dispatchers.IO) { isLocalNetworkUrl(url) }) return
        requests.withLock {
            if (isGranted()) return
            val answer = CompletableDeferred<Boolean>()
            pending.value = answer
            try {
                if (!answer.await()) {
                    throw IOException("Allow local network access for this app to reach this server")
                }
            } finally {
                pending.value = null
            }
        }
    }

    override suspend fun isAllowed(url: String): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN || isGranted() ||
            !withContext(Dispatchers.IO) { isLocalNetworkUrl(url) }

    private fun isGranted() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
        context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
}
