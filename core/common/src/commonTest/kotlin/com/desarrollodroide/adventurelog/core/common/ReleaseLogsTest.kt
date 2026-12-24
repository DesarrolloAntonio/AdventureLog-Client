package com.desarrollodroide.adventurelog.core.common

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import co.touchlab.kermit.StaticConfig
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a release build may leave in the phone's log: that something failed, never the user's data. */
class ReleaseLogsTest {

    private val lines = mutableListOf<String>()
    private val logger = Logger(
        StaticConfig(logWriterList = listOf(ReleaseLogWriter(object : LogWriter() {
            override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
                lines += message + (throwable?.let { " " + it.message } ?: "")
            }
        }))),
        "test",
    )

    @Test
    fun `only warnings and errors are written`() {
        logger.d { "Searching locations for query: Albarracín" }
        logger.i { "Login successful for user: john" }
        logger.w { "Session check answered 500" }
        logger.e { "HTTP Error: 500" }

        assertEquals(listOf("Session check answered 500", "HTTP Error: 500"), lines)
    }

    @Test
    fun `what was asked in a URL is cut`() {
        logger.e { "IO Error: Request timeout has expired [url=https://qa.test/api/search/?query=Albarracín&lat=40.4, request_timeout=30000 ms]" }

        assertEquals(listOf("IO Error: Request timeout has expired [url=https://…/api/search/?…, request_timeout=30000 ms]"), lines)
    }

    @Test
    fun `the answer a parse error quotes is cut`() {
        logger.e { "Could not read it: Unexpected JSON token at offset 12\nJSON input: {\"sessionToken\":\"abc\"}" }

        assertEquals(listOf("Could not read it: Unexpected JSON token at offset 12"), lines)
    }

    @Test
    fun `an exception is named without its message`() {
        logger.e(IllegalStateException("Albarracín")) { "Unexpected error" }

        assertEquals(listOf("Unexpected error (IllegalStateException)"), lines)
    }

    @Test
    fun `the server's address is cut`() {
        logger.w { "Session check failed: UnknownHostException: Unable to resolve host \"log.qa.test\": No address associated with hostname" }
        logger.w { "Session check failed: ConnectException: Failed to connect to log.qa.test/100.64.0.7:3447" }
        logger.e { "failed to connect to /192.168.1.5 (port 3447) from /192.168.1.9 (port 40112) after 10000ms" }

        assertEquals(
            listOf(
                "Session check failed: UnknownHostException: Unable to resolve host \"…\": No address associated with hostname",
                "Session check failed: ConnectException: Failed to connect to …",
                "failed to connect to … (port 3447) from /… (port 40112) after 10000ms",
            ),
            lines,
        )
    }

    @Test
    fun `a server named without dots is cut too`() {
        logger.w { "Unable to resolve host \"nas\"" }
        logger.w { "Failed to connect to nas/[fd7a::7]:3447" }
        logger.w { "Request timeout has expired [url=http://nas:3447/api/stats/]" }

        assertEquals(
            listOf(
                "Unable to resolve host \"…\"",
                "Failed to connect to …",
                "Request timeout has expired [url=http://…/api/stats/]",
            ),
            lines,
        )
    }

    @Test
    fun `a class the error names is kept`() {
        logger.e { "Field 'id' is required for type with serial name 'com.desarrollodroide.adventurelog.core.network.model.Trip'" }

        assertEquals(
            listOf("Field 'id' is required for type with serial name 'com.desarrollodroide.adventurelog.core.network.model.Trip'"),
            lines,
        )
    }
}
