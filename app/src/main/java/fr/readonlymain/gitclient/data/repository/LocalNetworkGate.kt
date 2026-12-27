package fr.readonlymain.gitclient.data.repository

import fr.readonlymain.gitclient.data.model.parseSshRemote
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException

/** Called before contacting a remote, which may require the user's consent first. */
fun interface LocalNetworkGate {
    /** Returns once [url] may be contacted, or throws if the user refused. */
    suspend fun awaitAccess(url: String)

    /** Whether [url] can be reached without asking the user anything. */
    suspend fun isAllowed(url: String): Boolean = true

    companion object {
        val Open = LocalNetworkGate {}
    }
}

/**
 * Whether [url] points to a host of the local network. Resolves the host name,
 * so it must not be called on the main thread.
 */
internal fun isLocalNetworkUrl(
    url: String,
    resolve: (String) -> Array<InetAddress> = InetAddress::getAllByName
): Boolean {
    val host = parseSshRemote(url)?.host
        ?: runCatching { URI(url).host }.getOrNull()?.trim('[', ']') ?: return false
    // Multicast DNS names cannot even be resolved without the permission.
    if (host.endsWith(".local", ignoreCase = true)) return true
    val addresses = try {
        resolve(host)
    } catch (_: UnknownHostException) {
        return false
    }
    return addresses.any { it.isOnLocalNetwork() }
}

private fun InetAddress.isOnLocalNetwork(): Boolean {
    if (isSiteLocalAddress || isLinkLocalAddress) return true
    val first = address[0].toInt() and 0xFF
    return when (this) {
        // 100.64.0.0/10, shared address space used by carrier NAT and some VPNs.
        is Inet4Address -> first == 100 && (address[1].toInt() and 0xC0) == 0x40
        // fc00::/7, IPv6 unique local addresses.
        is Inet6Address -> (first and 0xFE) == 0xFC
        else -> false
    }
}
