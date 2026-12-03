package com.desarrollodroide.adventurelog.core.network.ktor

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import co.touchlab.kermit.StaticConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JsonParseErrorLogTest {

    private class Recorder : LogWriter() {
        val lines = mutableListOf<String>()
        override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
            lines += message + (throwable?.message ?: "")
        }
    }

    private val body = """{"results":[{"name":"Albarracín","latitude":"40.4077","longitude":"-1.4442"}]}"""

    @Test
    fun `says where and why and how long but never what the response held`() {
        val recorder = Recorder()
        val logger = Logger(StaticConfig(logWriterList = listOf(recorder)), "test")
        val error = IllegalArgumentException(
            "Unexpected JSON token at offset 12: Expected end of the array at path: \$.results\n" +
                "JSON input: {\"results\":[{\"name\":\"Albarracín\",\"latitude\":\"40.4077\"",
        )

        logger.jsonParseError("Locations JSON parse error", body, error)

        assertEquals(1, recorder.lines.size)
        val line = recorder.lines.single()
        assertTrue(line.startsWith("Locations JSON parse error (${body.length} characters)"), line)
        assertTrue(line.contains("Unexpected JSON token at offset 12"), line)
        assertFalse(line.contains("Albarracín"), "a place name reached the log: $line")
        assertFalse(line.contains("40.4077"), "a coordinate reached the log: $line")
    }
}
