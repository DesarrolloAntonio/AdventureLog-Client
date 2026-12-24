package com.desarrollodroide.adventurelog.core.common

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import co.touchlab.kermit.platformLogWriter

/**
 * For release builds, called once at launch. Kermit writes everything by default and nothing strips
 * it, so the phone's log held the names of places, what was searched for and the username: anyone
 * the user sends a bug report to could read them.
 */
fun keepUserDataOutOfLogs() = Logger.setLogWriters(ReleaseLogWriter(platformLogWriter()))

/** Warnings and errors only, without the parts of them that quote the user's data. */
internal class ReleaseLogWriter(private val out: LogWriter) : LogWriter() {

    override fun isLoggable(tag: String, severity: Severity): Boolean = severity >= Severity.Warn

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        // An exception is named and no more: its message is as likely to quote data as ours.
        val cause = throwable?.let { " (${it::class.simpleName})" }.orEmpty()
        out.log(severity, message.withoutUserData() + cause, tag, null)
    }
}

/**
 * kotlinx.serialization quotes the input it could not read; Ktor's timeouts, the whole URL; a failed
 * connection, the address of the user's own server.
 */
private fun String.withoutUserData(): String =
    substringBefore("\nJSON input:")
        .replace(urlQuery, "?…")
        .replace(namedHost, "…")
        .replace(dottedName) { if (it.value.isClassName()) it.value else "…" }

private val urlQuery = Regex("""\?[^\s,\]]+""")

/** Where the errors name a host, which on a home network may be a word like any other. */
private val namedHost = Regex("""(?<=[Cc]onnect to )\S+|(?<=://)[^\s"/,\]]+|(?<=[Rr]esolve host ")[^"]+""")

/** A host or an IP address anywhere else in the message. */
private val dottedName = Regex("""[\w-]+(?:\.[\w-]+)+(?::\d+)?""")

private fun String.isClassName() = codePackages.any(::startsWith)

private val codePackages = listOf("com.desarrollodroide.", "kotlin.", "kotlinx.", "java.", "javax.", "io.ktor.")
