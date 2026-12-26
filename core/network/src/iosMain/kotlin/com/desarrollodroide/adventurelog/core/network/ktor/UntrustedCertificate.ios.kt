package com.desarrollodroide.adventurelog.core.network.ktor

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorServerCertificateHasBadDate
import platform.Foundation.NSURLErrorServerCertificateHasUnknownRoot
import platform.Foundation.NSURLErrorServerCertificateNotYetValid
import platform.Foundation.NSURLErrorServerCertificateUntrusted

actual fun Throwable.isUntrustedCertificate(): Boolean = causes().any {
    it is DarwinHttpRequestException && it.origin.domain == NSURLErrorDomain && it.origin.code in CertificateErrors
}

private val CertificateErrors = setOf(
    NSURLErrorServerCertificateUntrusted,
    NSURLErrorServerCertificateHasUnknownRoot,
    NSURLErrorServerCertificateHasBadDate,
    NSURLErrorServerCertificateNotYetValid,
)
