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

/** kotlinx.serialization quotes the input it could not read; Ktor's timeouts, the whole URL. */
private fun String.withoutUserData(): String =
    substringBefore("\nJSON input:").replace(urlQuery, "?…")

private val urlQuery = Regex("""\?[^\s,\]]+""")
