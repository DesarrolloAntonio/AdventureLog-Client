package com.desarrollodroide.adventurelog.core.testing

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.ServerSession
import com.desarrollodroide.adventurelog.core.model.UserDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * A [ServerSession] that answers what a test sets and records what it was asked. By default the
 * server cannot be reached, which keeps a stored session as it is.
 */
open class FakeServerSession(
    var currentUserAnswer: (serverUrl: String) -> Either<ApiResponse, UserDetails> =
        { Either.Left(ApiResponse.IOException) },
) : ServerSession {

    var resumed = false
    var resumedServerUrl: String? = null
    var resumedSessionToken: String? = null
    var forgotten = false

    /** Whether the server was asked to end the session while this side still held it. */
    var endedOnServerBeforeForgetting = false

    /** Emit here to play the server turning the session away from some screen's request. */
    val rejectionEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun resume(serverUrl: String, sessionToken: String?) {
        resumed = true
        resumedServerUrl = serverUrl
        resumedSessionToken = sessionToken
    }

    override suspend fun currentUser(serverUrl: String): Either<ApiResponse, UserDetails> =
        currentUserAnswer(serverUrl)

    override fun endOnServer() {
        endedOnServerBeforeForgetting = !forgotten
    }

    override fun forget() {
        forgotten = true
    }

    override val rejections: Flow<Unit>
        get() = rejectionEvents
}
