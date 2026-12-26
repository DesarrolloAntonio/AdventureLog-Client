package com.desarrollodroide.adventurelog.feature.ui.di

import com.desarrollodroide.adventurelog.feature.ui.util.PlatformFiles
import com.desarrollodroide.adventurelog.core.common.di.AdventureLogDispatchers
import com.desarrollodroide.adventurelog.core.domain.repository.LocalAccountCopies
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.plugin
import io.ktor.client.request.HttpRequestPipeline
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.qualifier.named
import org.koin.dsl.module
import com.desarrollodroide.adventurelog.core.domain.repository.UserRepository
import com.desarrollodroide.adventurelog.feature.ui.util.isSameOrigin
import com.desarrollodroide.adventurelog.feature.ui.util.AuthenticatedFileDownloader
import com.desarrollodroide.adventurelog.feature.ui.util.createPlatformFiles
import com.desarrollodroide.adventurelog.feature.ui.util.createImageBytesProvider

// The Koin half of what was ImageLoaderModule.kt: shared, so iOS gets the same bindings. The
// CompositionLocals and ProvideImageDependencies stay with the Compose UI in androidMain.

class SessionTokenManager {
    private val _sessionToken = MutableStateFlow<String?>(null)
    val sessionToken: StateFlow<String?> = _sessionToken
    
    fun updateSessionToken(token: String?) {
        _sessionToken.value = token
    }
}

internal class OwnServerSession(val serverUrl: String?, val token: String?)

/** [session] is read as each request is sent: the very first image is already authenticated. */
internal fun HttpClientConfig<*>.attachSessionToOwnServer(session: () -> OwnServerSession) {
    install("AttachSessionTokenToOwnServer") {
        requestPipeline.intercept(HttpRequestPipeline.State) {
            // Media is served behind an auth check: anything belonging to a non-public
            // location answers 403 without a session and the image renders blank. Pushing the
            // token in from a composable raced the first request.
            val current = session()

            // The same loader also fetches Wikipedia thumbnails and user-pasted URLs, so
            // the token only goes to the server the user is signed in to.
            if (!current.token.isNullOrEmpty() && isSameOrigin(context.url.buildString(), current.serverUrl)) {
                context.header(SESSION_TOKEN_HEADER, current.token)
                // Server 0.13.1 reads the session only from its cookie. GETs need no CSRF.
                context.header(HttpHeaders.Cookie, "sessionid=${current.token}")
            }
        }
        // Ktor follows a redirect with every header it was sent, and each hop comes through here:
        // one that leaves the user's server goes on without the session.
        plugin(HttpSend).intercept { request ->
            if (SESSION_TOKEN_HEADER in request.headers.names() &&
                !isSameOrigin(request.url.buildString(), session().serverUrl)
            ) {
                request.headers.remove(SESSION_TOKEN_HEADER)
                request.headers.remove(HttpHeaders.Cookie)
            }
            execute(request)
        }
    }
}

private const val SESSION_TOKEN_HEADER = "X-Session-Token"

/**
 * Koin module for ImageLoader management
 */
val imageLoaderModule = module {
    single { SessionTokenManager() }
    
    single(named("imageClient")) {
        val userRepository = get<UserRepository>()
        val sessionTokenManager = get<SessionTokenManager>()

        HttpClient {
            // No limits of its own: only for a request that asks for one (the backup).
            install(HttpTimeout)
            attachSessionToOwnServer {
                val session = userRepository.activeSession
                OwnServerSession(session?.serverUrl, session?.sessionToken ?: sessionTokenManager.sessionToken.value)
            }
        }
    }

    single { createImageBytesProvider() }

    single { createPlatformFiles() }

    // Sign-out deletes what the files above wrote (LogoutUseCase).
    single<LocalAccountCopies> { get<PlatformFiles>() }

    single {
        AuthenticatedFileDownloader(
            client = get(named("imageClient")),
            ioDispatcher = get(named(AdventureLogDispatchers.IO)),
        )
    }
}
