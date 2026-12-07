package com.desarrollodroide.adventurelog.feature.ui.network

import kotlinx.coroutines.CancellationException
import java.net.InetAddress
import java.net.URI

/*
 * Which server addresses are on the local network, the one Android 17 keeps an app out of until
 * the user allows it. Nothing here touches android.*: it runs in a host test.
 *
 * This only decides when to ask early. It never decides whether to connect - a private address can
 * be reachable without the permission (a VPN, a routed subnet), and Android does not publish the
 * list it goes by.
 */

/**
 * True for the private and link-local ranges (10/8, 172.16/12, 192.168/16, 169.254/16, fe80::/10,
 * fc00::/7). Not for 100.64/10: that is where a tailnet lives, and the app reaches one without
 * the permission (measured on Android 17).
 */
fun isLocalNetworkAddress(address: ByteArray): Boolean {
    fun byte(index: Int) = address[index].toInt() and 0xFF
    return when (address.size) {
        4 -> byte(0) == 10 ||
            (byte(0) == 172 && byte(1) in 16..31) ||
            (byte(0) == 192 && byte(1) == 168) ||
            (byte(0) == 169 && byte(1) == 254)
        16 -> (byte(0) == 0xFE && (byte(1) and 0xC0) == 0x80) || (byte(0) and 0xFE) == 0xFC
        else -> false
    }
}

/** The host a server address names, without the brackets an IPv6 one is written in. */
fun hostOf(serverUrl: String): String? {
    val uri = runCatching { URI(serverUrl.trim()) }.getOrNull() ?: return null
    // URI gives no host for a name it finds irregular (an underscore is enough); the authority
    // still has it, between the user and the port.
    val host = uri.host ?: uri.authority?.substringAfterLast('@')?.substringBefore(':')
    return host?.removeSurrounding("[", "]")?.takeIf { it.isNotBlank() }
}

private val IPV4 = Regex("""(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})""")

/** The address [host] spells out in numbers, or null when it is a name to look up. */
private fun literalAddress(host: String): ByteArray? {
    IPV4.matchEntire(host)?.let { match ->
        val parts = match.groupValues.drop(1).map { it.toInt() }
        return if (parts.all { it <= 255 }) ByteArray(4) { parts[it].toByte() } else null
    }
    // Only an IPv6 address has a colon, and getByName parses one without asking anybody.
    if (':' in host) return runCatching { InetAddress.getByName(host.substringBefore('%')).address }.getOrNull()
    return null
}

/**
 * Whether [serverUrl] leads to the local network. A name is looked up with [resolve]; one that
 * cannot be looked up counts as not local, and the connection that follows says the rest.
 */
suspend fun pointsAtLocalNetwork(serverUrl: String?, resolve: suspend (String) -> List<ByteArray>): Boolean {
    val host = serverUrl?.let(::hostOf) ?: return false
    literalAddress(host)?.let { return isLocalNetworkAddress(it) }
    val addresses = try {
        resolve(host)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return false
    }
    return addresses.any(::isLocalNetworkAddress)
}
