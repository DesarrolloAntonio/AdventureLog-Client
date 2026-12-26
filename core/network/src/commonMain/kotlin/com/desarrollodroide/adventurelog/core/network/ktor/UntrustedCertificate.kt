package com.desarrollodroide.adventurelog.core.network.ktor

/**
 * True when a request failed because the phone does not trust the server's certificate: signed by a
 * CA it does not know, out of date, or issued for another address. It arrives as an IOException like
 * any other, and "Can't reach the server" sent people to check an address that was right.
 */
expect fun Throwable.isUntrustedCertificate(): Boolean

/** This failure and everything that caused it; stops at a cause already seen. */
internal fun Throwable.causes(): Sequence<Throwable> {
    val seen = mutableSetOf<Throwable>()
    return generateSequence(this) { it.cause }.takeWhile { seen.add(it) }
}
