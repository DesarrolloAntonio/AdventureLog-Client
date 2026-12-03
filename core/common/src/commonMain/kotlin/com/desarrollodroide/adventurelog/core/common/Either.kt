package com.desarrollodroide.adventurelog.core.common

/**
 * A sealed class representing a value that can be either a success or a failure.
 * [Either.Left] represents a failure case.
 * [Either.Right] represents a success case.
 * @param A The type of the failure.
 * @param B The type of the success.
 */
sealed class Either<out A, out B> {
    data class Left<out A>(val value: A) : Either<A, Nothing>()
    data class Right<out B>(val value: B) : Either<Nothing, B>()
}

/**
 * A sealed interface representing different types of API responses.
 * - [ApiResponse.HttpError] indicates an HTTP error.
 * - [ApiResponse.IOException] indicates an input/output exception.
 * - [ApiResponse.InvalidCredentials] the session is no longer good (401).
 * - [ApiResponse.Forbidden] the session is fine; the server refused this one thing (403).
 */
sealed interface ApiResponse {
    data object HttpError : ApiResponse
    data object IOException : ApiResponse
    data object InvalidCredentials : ApiResponse

    /**
     * A 403: signed in, and not allowed to touch that particular record - someone else's place
     * inside a collection they shared with you, for instance. Kept apart from
     * [InvalidCredentials] because telling that person to log in again is both untrue and useless.
     */
    data object Forbidden : ApiResponse
}

