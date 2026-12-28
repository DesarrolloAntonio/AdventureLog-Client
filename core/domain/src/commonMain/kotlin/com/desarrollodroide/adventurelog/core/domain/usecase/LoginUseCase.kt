package com.desarrollodroide.adventurelog.core.domain.usecase

import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.LoginError
import com.desarrollodroide.adventurelog.core.domain.repository.LoginRepository
import com.desarrollodroide.adventurelog.core.model.LoginResult
import com.desarrollodroide.adventurelog.core.model.UserDetails

class LoginUseCase(
    private val loginRepository: LoginRepository
) {
    companion object {
        const val CANNOT_REACH_SERVER = "Can't reach the server. Check the address and your connection."
        const val UNTRUSTED_CERTIFICATE =
            "This phone doesn't trust the server's certificate. If the certificate is your own, " +
                "install its CA certificate in the phone's settings and try again."
        const val NO_SESSION =
            "Signed in, but the server sent no session. This usually means the " +
                "address points at the AdventureLog web app rather than its API - " +
                "check that you are using the backend server's address and port."

        /**
         * A login can answer 200, name the user, and still carry no session: the AdventureLog web
         * app forwards the request to the API but strips set-cookie from what it forwards back.
         * Taken at face value that reads as success, so the app used to open Home and save the
         * credentials, and only there - once every request came back 401 - admit that nobody was
         * signed in. Without a session there is no session, whatever the status code says.
         */
        internal fun withSession(user: UserDetails): Either<String, UserDetails> =
            if (user.sessionToken.isNullOrBlank()) Either.Left(NO_SESSION) else Either.Right(user)
    }

    suspend operator fun invoke(url: String, username: String, password: String): Either<String, LoginResult> =
        when (val result = loginRepository.sendLogin(url, username, password)) {
            is Either.Left -> {
                when (result.value) {
                    // Not "Network unavailable": the phone's network is usually fine and it is the
                    // server that did not answer - a wrong address, a VPN that is off, a home
                    // server seen from outside. That is the thing to check (measured).
                    LoginError.CannotReachServer -> Either.Left(CANNOT_REACH_SERVER)
                    LoginError.UntrustedCertificate -> Either.Left(UNTRUSTED_CERTIFICATE)
                    LoginError.Failed -> Either.Left("Error getting user credentials, try again later")
                    LoginError.InvalidCredentials -> Either.Left("Invalid username or password")
                }
            }

            is Either.Right -> when (val step = result.value) {
                is LoginResult.SignedIn -> when (val checked = withSession(step.user)) {
                    is Either.Left -> checked
                    is Either.Right -> Either.Right(step)
                }
                LoginResult.CodeRequired -> Either.Right(step)
            }
        }
}
