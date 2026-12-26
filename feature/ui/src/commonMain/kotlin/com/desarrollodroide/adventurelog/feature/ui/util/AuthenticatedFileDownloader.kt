package com.desarrollodroide.adventurelog.feature.ui.util

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/**
 * Fetches a file from the user's own server.
 *
 * Attachments sit behind the same auth check as location photos, so this goes through the client
 * that attaches the session token for the signed-in origin - the same one the image loader uses.
 * Anything opened with a plain request would come back 403.
 */
class AuthenticatedFileDownloader(
    private val client: HttpClient,
    private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun download(url: String): ByteArray? = try {
        val response = client.get(url)
        if (response.status.isSuccess()) response.bodyAsBytes() else null
    } catch (e: Exception) {
        null
    }

    /**
     * Writes [url] to the file at [path] as it arrives, for one too big to hold in memory: a backup
     * with a few hundred MB of photos closed the app. Nothing is left at [path] unless all of it came.
     */
    suspend fun download(url: String, path: String): Boolean = withContext(ioDispatcher) {
        val file = Path(path)
        var complete = false
        try {
            complete = client.prepareGet(url) {
                // The server zips every photo before it sends the first byte, and says nothing meanwhile.
                timeout { socketTimeoutMillis = ZIPPING_MS }
            }.execute { response ->
                if (!response.status.isSuccess()) return@execute false
                val body = response.bodyAsChannel()
                val chunk = ByteArray(CHUNK_BYTES)
                SystemFileSystem.sink(file).buffered().use { sink ->
                    while (true) {
                        val read = body.readAvailable(chunk)
                        if (read < 0) break
                        sink.write(chunk, 0, read)
                    }
                }
                // Ktor says "no more" for a connection that was lost too: only the cause tells them apart.
                body.closedCause?.let { throw it }
                true
            }
        } catch (e: Exception) {
            // Whoever asked has gone: that is not a failed download. Anything else is.
            currentCoroutineContext().ensureActive()
        } finally {
            if (!complete) SystemFileSystem.delete(file, mustExist = false)
        }
        complete
    }

    private companion object {
        const val CHUNK_BYTES = 64 * 1024
        const val ZIPPING_MS = 10 * 60_000L
    }
}
