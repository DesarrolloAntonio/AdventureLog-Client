package com.desarrollodroide.adventurelog.core.domain.repository

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.model.UserDetails
import kotlinx.coroutines.flow.Flow

/**
 * The session with the server, as far as the domain needs it: resume it, check it, end it.
 *
 * The HTTP client that holds the session lives in core:network, and only core:data knows it; the
 * use cases that start, check and end a session talk to this instead.
 */
interface ServerSession {

    /** Points every request at [serverUrl], carrying [sessionToken]. */
    fun resume(serverUrl: String, sessionToken: String?)

    /**
     * The signed-in user as the server has them now. The call doubles as the session check:
     * [ApiResponse.InvalidCredentials] (401) or [ApiResponse.Forbidden] (403) is the server turning
     * the session away; any other failure means it could not be asked.
     *
     * [serverUrl] is copied onto the profile, which the server does not send back.
     */
    suspend fun currentUser(serverUrl: String): Either<ApiResponse, UserDetails>

    /** Asks the server to end the session, in the background: it returns at once. */
    fun endOnServer()

    /** Forgets the server and the session on this side. */
    fun forget()

    /** Fires each time the server answers 401 to a request that carried the session. */
    val rejections: Flow<Unit>
}
