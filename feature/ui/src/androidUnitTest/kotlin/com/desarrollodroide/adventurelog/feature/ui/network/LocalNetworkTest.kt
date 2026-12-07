package com.desarrollodroide.adventurelog.feature.ui.network

import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.UnknownHostException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Android 17 hides the local network from an app that targets it until the user allows it. These
 * are the addresses the app asks about before it tries to connect.
 */
class LocalNetworkTest {

    private fun ip(text: String): ByteArray = InetAddress.getByName(text).address

    private val noLookup: suspend (String) -> List<ByteArray> = { fail("looked up $it") }

    @Test
    fun `home and office ranges are local network`() {
        for (address in listOf("192.168.178.249", "10.0.0.5", "172.16.0.1", "172.31.255.255", "169.254.10.10")) {
            assertTrue(isLocalNetworkAddress(ip(address)), address)
        }
    }

    @Test
    fun `public addresses are not local network`() {
        for (address in listOf("8.8.8.8", "172.15.255.255", "172.32.0.1", "192.169.0.1", "11.0.0.1")) {
            assertFalse(isLocalNetworkAddress(ip(address)), address)
        }
    }

    @Test
    fun `the phone itself is not local network`() {
        assertFalse(isLocalNetworkAddress(ip("127.0.0.1")))
        assertFalse(isLocalNetworkAddress(ip("::1")))
    }

    @Test
    fun `a tailnet address is not asked about`() {
        assertFalse(isLocalNetworkAddress(ip("100.105.196.89")))
    }

    @Test
    fun `IPv6 link-local and unique-local are local network`() {
        assertTrue(isLocalNetworkAddress(ip("fe80::1")))
        assertTrue(isLocalNetworkAddress(ip("fd12:3456:789a::1")))
        assertFalse(isLocalNetworkAddress(ip("2001:4860:4860::8888")))
    }

    @Test
    fun `the host is read out of a server address`() {
        assertEquals("192.168.178.249", hostOf("http://192.168.178.249:8015"))
        assertEquals("nas.example.org", hostOf("https://nas.example.org:3447/"))
        assertEquals("fd12::1", hostOf("http://[fd12::1]:8016"))
        assertNull(hostOf("not a url"))
        assertNull(hostOf(""))
    }

    @Test
    fun `an address typed as numbers is recognised without a lookup`() = runBlocking {
        assertTrue(pointsAtLocalNetwork("http://192.168.178.249:8015", noLookup))
        assertTrue(pointsAtLocalNetwork("http://[fd12::1]:8016", noLookup))
        assertFalse(pointsAtLocalNetwork("https://8.8.8.8", noLookup))
    }

    @Test
    fun `a name that resolves inside the house counts`() = runBlocking {
        val asked = mutableListOf<String>()
        val local = pointsAtLocalNetwork("https://adventurelog.home.example") { host ->
            asked += host
            listOf(ip("192.168.1.68"))
        }

        assertTrue(local)
        assertEquals(listOf("adventurelog.home.example"), asked)
    }

    @Test
    fun `a name that resolves on the internet does not`() = runBlocking {
        assertFalse(pointsAtLocalNetwork("https://demo.example.org") { listOf(ip("93.184.216.34")) })
    }

    @Test
    fun `a name that cannot be looked up is not asked about`() = runBlocking {
        assertFalse(pointsAtLocalNetwork("https://typo.example.org") { throw UnknownHostException(it) })
    }

    @Test
    fun `nothing is asked while there is no address`() = runBlocking {
        assertFalse(pointsAtLocalNetwork(null, noLookup))
        assertFalse(pointsAtLocalNetwork("", noLookup))
        assertFalse(pointsAtLocalNetwork("not a url", noLookup))
    }
}
