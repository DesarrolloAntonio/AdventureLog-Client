package com.desarrollodroide.adventurelog.core.domain.usecase

import co.touchlab.kermit.Logger
import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.ServerSession
import com.desarrollodroide.adventurelog.core.domain.repository.UserRepository
import com.desarrollodroide.adventurelog.core.model.UserDetails

private val logger = Logger.withTag("InitializeSessionUseCase")

/**
 * Use case to initialize user session if it exists
 * This handles both checking for existing session and resuming it with the server
 */
class InitializeSessionUseCase(
    private val userRepository: UserRepository,
    private val serverSession: ServerSession
) {

    /**
     * Checks for existing user session and resumes it with the server if found
     * @return UserDetails if session exists and is valid, null otherwise
     */
    suspend operator fun invoke(): UserDetails? {
        return try {
            val existingSession = userRepository.getUserSessionOnce()

            if (existingSession != null) {
                val serverUrl = existingSession.serverUrl ?: ""
                serverSession.resume(serverUrl = serverUrl, sessionToken = existingSession.sessionToken)

                // This call doubles as the token check and as the only source of the user's
                // real name: allauth's headless login response carries just id/username/email,
                // so without merging this in the greeting falls back to the username forever.
                when (val answer = serverSession.currentUser(serverUrl)) {
                    is Either.Right -> {
                        val fresh = answer.value.copy(sessionToken = existingSession.sessionToken)

                        // Publish without persisting: everything observing the session (the greeting,
                        // the drawer) needs the refreshed profile, but writing it back would store a
                        // session the user may have chosen not to keep.
                        userRepository.setActiveSession(fresh)
                        fresh
                    }
                    is Either.Left -> {
                        // Only the server gets to end a session. Being unable to reach it is not the
                        // same answer as being turned away by it: this call fails for a phone with no
                        // signal, and clearing the session there logged people out for going through
                        // a tunnel - on an app whose whole subject is being away from home.
                        val rejected = answer.value == ApiResponse.InvalidCredentials ||
                            answer.value == ApiResponse.Forbidden

                        if (rejected) {
                            logger.e { "❌ Session rejected by the server (${answer.value}), clearing it" }
                            userRepository.clearUserSession()
                            null
                        } else {
                            // Keep the stored session and carry on with what was saved. Whatever the
                            // screens need beyond this will fail on its own and show its own error,
                            // which is recoverable; a logout is not.
                            logger.w { "⚠️ Could not reach the server to check the session: ${answer.value}" }
                            existingSession
                        }
                    }
                }
            } else {
                null
            }
        } catch (e: Exception) {
            logger.e { "⚠️ Session initialization failed: ${e.message}" }
            null
        }
    }
}
