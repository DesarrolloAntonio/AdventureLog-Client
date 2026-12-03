package com.desarrollodroide.adventurelog.core.data

import com.desarrollodroide.adventurelog.core.common.ApiResponse
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.repository.ServerSession
import com.desarrollodroide.adventurelog.core.model.UserDetails
import com.desarrollodroide.adventurelog.core.network.datasource.AdventureLogNetwork
import com.desarrollodroide.adventurelog.core.network.ktor.HttpException
import com.desarrollodroide.adventurelog.core.network.model.response.toDomainModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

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
            Either.Left(
                when (e.code) {
                    401 -> ApiResponse.InvalidCredentials
                    403 -> ApiResponse.Forbidden
                    else -> ApiResponse.HttpError
                }
            )
        } catch (e: Exception) {
            Either.Left(ApiResponse.IOException)
        }

    override fun endOnServer() = network.endServerSession()

    override fun forget() = network.clearSession()

    override val rejections: Flow<Unit>
        get() = network.sessionRejections
}
