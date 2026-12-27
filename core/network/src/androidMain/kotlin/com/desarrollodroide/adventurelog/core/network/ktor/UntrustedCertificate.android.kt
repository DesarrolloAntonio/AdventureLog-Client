package com.desarrollodroide.adventurelog.core.network.ktor

import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import javax.net.ssl.SSLPeerUnverifiedException

// SSLHandshakeException alone says nothing: a server that speaks no common TLS version throws it
// too. The certificate is named in the cause; a wrong address in it is SSLPeerUnverifiedException.
actual fun Throwable.isUntrustedCertificate(): Boolean = causes().any {
    it is CertificateException || it is CertPathValidatorException || it is SSLPeerUnverifiedException
}
