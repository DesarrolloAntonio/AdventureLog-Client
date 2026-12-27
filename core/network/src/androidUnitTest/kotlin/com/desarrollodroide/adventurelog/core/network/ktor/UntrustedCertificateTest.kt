package com.desarrollodroide.adventurelog.core.network.ktor

import java.io.IOException
import java.net.UnknownHostException
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UntrustedCertificateTest {

    @Test
    fun `a certificate from an unknown CA is found under the handshake failure`() {
        val untrusted = CertificateException(CertPathValidatorException("Trust anchor for certification path not found."))
        assertTrue(SSLHandshakeException("handshake").initCause(untrusted).isUntrustedCertificate())
    }

    @Test
    fun `a certificate for another address counts too`() {
        assertTrue(SSLPeerUnverifiedException("Hostname nas.lan not verified").isUntrustedCertificate())
    }

    @Test
    fun `a server that is not there is not a certificate problem`() {
        assertFalse(UnknownHostException("nas.lan").isUntrustedCertificate())
        assertFalse(IOException("unexpected end of stream").isUntrustedCertificate())
        // No TLS version in common: nothing to install would fix it.
        assertFalse(SSLHandshakeException("protocol_version").isUntrustedCertificate())
    }
}
