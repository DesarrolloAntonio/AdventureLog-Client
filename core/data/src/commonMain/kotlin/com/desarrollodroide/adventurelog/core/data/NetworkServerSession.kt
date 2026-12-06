package com.desarrollodroide.adventurelog.core.data

import co.touchlab.kermit.Logger
import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.ServerSession
import com.desarrollodroide.adventurelog.core.model.UserDetails
import com.desarrollodroide.adventurelog.core.network.datasource.AdventureLogNetwork
import com.desarrollodroide.adventurelog.core.network.ktor.HttpException
import com.desarrollodroide.adventurelog.core.network.model.response.toDomainModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

private val logger = Logger.withTag("NetworkServerSession")

/** [ServerSession] on the app's HTTP client: the one place a session's HTTP answers become domain ones. */
internal class NetworkServerSession(
    private val network: AdventureLogNetwork,
) : ServerSession {

    override fun resume(serverUrl: String, sessionToken: String?) =
        network.initializeFromSession(serverUrl = serverUrl, sessionToken = sessionToken)

    override suspend fun currentUser(serverUrl: String): Either<ApiResponse, UserDetails> =
        try {
            Either.Right(network.getUserDetails().toDomainModel(serverUrl = serverUrl))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            logger.w { "Session check answered ${e.code}" }
            Either.Left(
                when (e.code) {
                    401 -> ApiResponse.InvalidCredentials
                    403 -> ApiResponse.Forbidden
                    else -> ApiResponse.HttpError
                }
            )
        } catch (e: Exception) {
            // The domain only needs "could not ask"; the log keeps why, as it did before this port.
            logger.w { "Session check failed: ${e::class.simpleName}: ${e.message}" }
            Either.Left(ApiResponse.IOException)
        }

    override fun endOnServer() = network.endServerSession()

    override fun forget() = network.clearSession()

    override val rejections: Flow<Unit>
        get() = network.sessionRejections
}
