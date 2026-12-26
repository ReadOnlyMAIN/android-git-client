package fr.readonlymain.gitclient.data.repository

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class LocalNetworkUrlTest {
    /** Literal addresses are parsed without any DNS query. */
    private fun local(address: String) = isLocalNetworkUrl("https://server.test/repo.git") {
        arrayOf(InetAddress.getByName(address))
    }

    @Test
    fun `private and link-local addresses are on the local network`() {
        listOf("10.0.0.2", "172.16.4.1", "192.168.1.10", "169.254.3.3", "100.100.0.1", "fd12::1", "fe80::1")
            .forEach { assertThat(local(it)).isTrue() }
    }

    @Test
    fun `public and loopback addresses are not`() {
        listOf("140.82.121.3", "100.63.0.1", "100.128.0.1", "127.0.0.1", "2606:4700::1")
            .forEach { assertThat(local(it)).isFalse() }
    }

    @Test
    fun `multicast DNS names need no resolution`() {
        assertThat(isLocalNetworkUrl("https://nas.local/repo.git") { throw AssertionError() }).isTrue()
    }

    @Test
    fun `unknown hosts and invalid URLs are left to the Git operation`() {
        assertThat(isLocalNetworkUrl("https://missing.test/r.git") { throw UnknownHostException() }).isFalse()
        assertThat(isLocalNetworkUrl("not a url")).isFalse()
    }
}
