package com.desarrollodroide.adventurelog.feature.ui.di

import com.desarrollodroide.adventurelog.feature.ui.util.AuthenticatedFileDownloader
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A backup goes to a file as it arrives, and only a whole one stays there. */
class BackupDownloadTest {

    private val file = Path(SystemTemporaryDirectory, "backup-${Random.nextLong()}.zip")

    @AfterTest
    fun clean() = SystemFileSystem.delete(file, mustExist = false)

    private fun download(answer: MockRequestHandler): Boolean = runBlocking {
        AuthenticatedFileDownloader(HttpClient(MockEngine(answer)) { install(HttpTimeout) }, Dispatchers.Default)
            .download("https://qa.test/api/backup/export/", file.toString())
    }

    @Test
    fun `the file holds what the server sent`() {
        val zip = Random.nextBytes(300_000)

        assertTrue(download { respond(zip) })

        assertContentEquals(zip, SystemFileSystem.source(file).buffered().use { it.readByteArray() })
    }

    @Test
    fun `a refusal leaves no file`() {
        assertFalse(download { respond("no", HttpStatusCode.Forbidden) })
        assertFalse(SystemFileSystem.exists(file))
    }

    @Test
    fun `a connection lost half way leaves no file to share`() {
        assertFalse(download {
            // Lost before the first read: Ktor then answers "no more", as for a file that ended.
            val half = ByteChannel()
            half.writeFully(Random.nextBytes(100_000))
            half.flush()
            half.cancel(IOException("connection lost"))
            respond(half)
        })
        assertFalse(SystemFileSystem.exists(file))
    }
}
