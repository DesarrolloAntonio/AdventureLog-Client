package com.desarrollodroide.adventurelog.core.network.ktor

import co.touchlab.kermit.Logger
import com.desarrollodroide.adventurelog.core.network.api.VisitApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorVisitApi
import com.desarrollodroide.adventurelog.core.network.model.response.ContentImageDTO
import com.desarrollodroide.adventurelog.core.network.model.response.VisitDTO
import com.desarrollodroide.adventurelog.core.model.TrailFormData
import com.desarrollodroide.adventurelog.core.network.api.TrailApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorTrailApi
import com.desarrollodroide.adventurelog.core.network.model.response.TrailDTO
import com.desarrollodroide.adventurelog.core.network.model.response.DashboardDTO
import com.desarrollodroide.adventurelog.core.network.model.response.LocationDTO
import com.desarrollodroide.adventurelog.core.network.model.response.CollectionInviteDTO
import com.desarrollodroide.adventurelog.core.network.model.response.CollectionDTO
import com.desarrollodroide.adventurelog.core.network.model.response.UltraSlimCollectionDTO
import com.desarrollodroide.adventurelog.core.network.model.response.EmailAddressDTO
import com.desarrollodroide.adventurelog.core.network.model.response.MediaUsageDTO
import com.desarrollodroide.adventurelog.core.network.model.response.UserDetailsDTO
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.desarrollodroide.adventurelog.core.model.Category
import com.desarrollodroide.adventurelog.core.model.Transportation
import com.desarrollodroide.adventurelog.core.model.VisitFormData
import com.desarrollodroide.adventurelog.core.network.datasource.AdventureLogNetwork
import com.desarrollodroide.adventurelog.core.network.api.AdventureApi
import com.desarrollodroide.adventurelog.core.network.api.CollectionApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorAdventureApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorCollectionApi
import com.desarrollodroide.adventurelog.core.network.model.response.CategoryDTO
import com.desarrollodroide.adventurelog.core.network.api.CategoryApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorCategoryApi
import com.desarrollodroide.adventurelog.core.network.model.response.UserStatsDTO
import com.desarrollodroide.adventurelog.core.network.api.UserApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorUserApi
import com.desarrollodroide.adventurelog.core.network.model.response.GeocodeSearchResultDTO
import com.desarrollodroide.adventurelog.core.network.model.response.ReverseGeocodeResultDTO
import com.desarrollodroide.adventurelog.core.network.model.response.CountryDTO
import com.desarrollodroide.adventurelog.core.network.model.response.RegionDTO
import com.desarrollodroide.adventurelog.core.network.model.response.VisitedCityDTO
import com.desarrollodroide.adventurelog.core.network.model.response.VisitedRegionDTO
import com.desarrollodroide.adventurelog.core.network.api.ContentApi
import com.desarrollodroide.adventurelog.core.network.api.CountriesApi
import com.desarrollodroide.adventurelog.core.network.api.GeocodingApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorContentApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorCountriesApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorGeocodingApi
import com.desarrollodroide.adventurelog.core.network.api.AuthApi
import com.desarrollodroide.adventurelog.core.network.api.TransportationApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorAuthApi
import com.desarrollodroide.adventurelog.core.network.model.response.LoginOutcomeDTO
import com.desarrollodroide.adventurelog.core.network.model.response.AuthConfigDTO
import com.desarrollodroide.adventurelog.core.network.model.response.ServerInfoDTO
import com.desarrollodroide.adventurelog.core.network.model.response.SignInProvidersDTO
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorTransportationApi
import com.desarrollodroide.adventurelog.core.network.model.response.CalendarEventsDTO
import com.desarrollodroide.adventurelog.core.network.model.response.SearchResultsDTO
import com.desarrollodroide.adventurelog.core.network.api.NoteApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorNoteApi
import com.desarrollodroide.adventurelog.core.model.Note
import com.desarrollodroide.adventurelog.core.network.api.ChecklistApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorChecklistApi
import com.desarrollodroide.adventurelog.core.model.Checklist
import com.desarrollodroide.adventurelog.core.network.api.ItineraryApi
import com.desarrollodroide.adventurelog.core.network.api.RecommendationApi
import com.desarrollodroide.adventurelog.core.network.api.LodgingApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorItineraryApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorRecommendationApi
import com.desarrollodroide.adventurelog.core.network.ktor.api.KtorLodgingApi
import com.desarrollodroide.adventurelog.core.model.ItineraryEntry
import com.desarrollodroide.adventurelog.core.model.Recommendation
import com.desarrollodroide.adventurelog.core.model.RecommendationCategory
import com.desarrollodroide.adventurelog.core.model.ItineraryItemKind
import com.desarrollodroide.adventurelog.core.model.Lodging

class KtorAdventureLogNetwork(
    private val adventurelogClient: HttpClient,
    private val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) : AdventureLogNetwork {

    private val logger = Logger.withTag("KtorAdventurelogNetwork")

    private val json = defaultJson

    private var sessionToken: String? = null

    /**
     * The half-done session of a sign-in waiting for its second factor. Not [sessionToken]: it
     * signs nobody in, and no other request may carry it.
     */
    private var pendingLoginToken: String? = null
    private var baseUrl: String? = null

    private val rejections = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val sessionRejections: Flow<Unit> = rejections.asSharedFlow()

    private val csrfToken = newCsrfToken()

    /** Null until the first request to a server finds out; reset whenever the server changes. */
    private var serverProfile: ServerProfile? = null
    private val probeLock = Mutex()

    /** The profile of the server at [origin], probing it the first time (see [probeServer]). */
    private suspend fun profileOf(origin: String): ServerProfile =
        serverProfile ?: probeLock.withLock {
            serverProfile ?: probeServer { path ->
                // Marked, so the interceptor sends it as it is: no session, no probe of its own.
                adventurelogClient.get("$origin$path") {
                    attributes.put(ProbeRequest, Unit)
                    header("X-Is-Mobile", "true")
                    header(HttpHeaders.Accept, "application/json")
                }.call
            }.also {
                logger.d {
                    "Server at $origin: API ${it.api}, " +
                        if (it.behindWebProxy) "behind the web frontend's proxy" else "Django directly"
                }
                serverProfile = it
            }
        }

    /** Which API the signed-in server speaks, for the calls whose bodies differ between them. */
    private suspend fun serverApi(): ServerApi =
        profileOf(Url(baseUrl ?: error("No server to ask")).origin()).api

    override suspend fun placeListCarriesCountries(): Boolean =
        try {
            serverApi() == ServerApi.Legacy
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w { "Could not tell the server's API apart: ${e.message}" }
            false
        }

    init {
        // One place sees every answer, so no screen has to recognise an ended session on its own.
        // Most of them could not: /api/locations/ answers an anonymous caller 200 with an empty
        // list, and Places told a signed-out user "No places yet" over 22 of them (measured).
        adventurelogClient.plugin(HttpSend).intercept { request ->
            // The session comes from the request's own header, not from sessionToken: sign-out
            // sends its DELETE in the background after clearSession() has already emptied it.
            if (request.attributes.contains(ProbeRequest)) {
                return@intercept execute(request)
            }
            // Ktor follows a redirect with every header it was sent, and each hop comes through
            // here: one that leaves the server the session belongs to goes on without it.
            val sessionHost = request.attributes.getOrNull(SessionHost)
            if (sessionHost != null && sessionHost != request.url.host) {
                request.dropSession()
                return@intercept execute(request)
            }
            val requestSession = request.headers[SESSION_TOKEN_HEADER]
            val toOwnServer = baseUrl?.let { Url(it).origin() == request.url.build().origin() } == true
            if (requestSession != null || toOwnServer) {
                request.attributes.put(SessionHost, request.url.host)
                val profile = profileOf(request.url.build().origin())
                when {
                    profile.api == ServerApi.V014 -> {
                        request.rewriteFor014()
                        request.attachTokenSession(profile.behindWebProxy)
                    }
                    profile.behindWebProxy -> request.attachProxiedSession(requestSession)
                    else -> request.attachDjangoSession(requestSession, csrfToken)
                }
            }
            val call = execute(request)
            val signingOut = request.method == HttpMethod.Delete && call.request.url.encodedPath.endsWith(SESSION_SUFFIX)
            val signingIn = request.attributes.contains(AuthStageRequest)
            if (call.response.status == HttpStatusCode.Unauthorized && request.headers.contains(SESSION_TOKEN_HEADER) && !signingOut && !signingIn) {
                logger.w { "Server rejected the session (401 on ${call.request.url.encodedPath})" }
                rejections.tryEmit(Unit)
            }
            call
        }
    }
    
    private val authDataSource: AuthApi by lazy {
        KtorAuthApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) },
            onSessionTokenReceived = { token ->
                sessionToken = token
            },
            onPendingLogin = { token ->
                pendingLoginToken = token
            },
            json = json
        )
    }
    
    private val adventureDataSource: AdventureApi by lazy {
        KtorAdventureApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) },
            json = json
        )
    }
    
    private val collectionDataSource: CollectionApi by lazy {
        KtorCollectionApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) },
            json = json
        )
    }
    
    private val categoryDataSource: CategoryApi by lazy {
        KtorCategoryApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) },
            json = json
        )
    }
    
    private val trailDataSource: TrailApi by lazy {
        KtorTrailApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) },
            json = json
        )
    }

    private val visitDataSource: VisitApi by lazy {
        KtorVisitApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) },
            json = json
        )
    }

    private val userDataSource: UserApi by lazy {
        KtorUserApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) },
            json = json
        )
    }
    
    private val countriesDataSource: CountriesApi by lazy {
        KtorCountriesApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) }
        )
    }
    
    private val geocodingDataSource: GeocodingApi by lazy {
        KtorGeocodingApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) }
        )
    }
    
    private val contentDataSource: ContentApi by lazy {
        KtorContentApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) }
        )
    }
    
    private val lodgingDataSource: LodgingApi by lazy {
        KtorLodgingApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) }
        )
    }

    private val itineraryDataSource: ItineraryApi by lazy {
        KtorItineraryApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) },
            serverApi = ::serverApi,
        )
    }

    private val recommendationDataSource: RecommendationApi by lazy {
        KtorRecommendationApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) }
        )
    }

    private val checklistDataSource: ChecklistApi by lazy {
        KtorChecklistApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) }
        )
    }

    private val noteDataSource: NoteApi by lazy {
        KtorNoteApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) }
        )
    }

    private val transportationDataSource: TransportationApi by lazy {
        KtorTransportationApi(
            httpClient = adventurelogClient,
            sessionProvider = { SessionInfo(baseUrl ?: "", sessionToken) }
        )
    }

    companion object Companion {
        // Constants moved to respective DataSource implementations
    }

    override fun initializeFromSession(
        serverUrl: String,
        sessionToken: String?
    ) {
        this.baseUrl = serverUrl.trimEnd('/')
        serverProfile = null
        this.sessionToken = sessionToken
        logger.d {
            "Network initialized from existing session - BaseURL: ${this.baseUrl}, " +
                "SessionToken: ${if (sessionToken.isNullOrEmpty()) "absent" else "present"}"
        }
    }

    override fun endServerSession() {
        val server = baseUrl ?: return
        val token = sessionToken ?: return
        backgroundScope.launch {
            try {
                authDataSource.logout(server, token)
            } catch (e: Exception) {
                logger.w { "Could not end the session on the server: ${e.message}" }
            }
        }
    }

    override fun clearSession() {
        sessionToken = null
        pendingLoginToken = null
        baseUrl = null
        serverProfile = null
        logger.d { "Network session cleared - all tokens and base URL reset" }
    }

    override suspend fun sendLogin(
        url: String,
        username: String,
        password: String
    ): LoginOutcomeDTO {
        baseUrl = url.trimEnd('/')
        serverProfile = null
        pendingLoginToken = null
        // The authDataSource reads baseUrl through its sessionProvider; a new session token or a
        // pending sign-in comes back through its callbacks.
        val outcome = authDataSource.login(username, password)
        if (outcome is LoginOutcomeDTO.SignedIn) {
            logger.d { "Login completed successfully for user: ${outcome.user.username}" }
        }
        return outcome
    }

    override suspend fun sendSecondFactorCode(code: String): UserDetailsDTO {
        // Same server as the password step: baseUrl and its profile stay as they are.
        val pending = pendingLoginToken
            ?: throw HttpException(HttpStatusCode.Gone.value, "No sign-in is waiting for a code")
        val userDetails = authDataSource.authenticateSecondFactor(pending, code)
        pendingLoginToken = null
        return userDetails
    }

    override fun cancelPendingLogin() {
        pendingLoginToken = null
    }

    override suspend fun getSignInProviders(url: String): SignInProvidersDTO {
        val server = url.trimEnd('/')
        val none = SignInProvidersDTO.none(server)
        val info = anonymousJson<ServerInfoDTO>("$server$SERVER_INFO_PATH") ?: return none
        if (MOBILE_AUTH_CAPABILITY !in info.capabilities) return none
        val config = anonymousJson<AuthConfigDTO>("$server$AUTH_CONFIG_PATH") ?: return none
        return SignInProvidersDTO(
            browserBaseUrl = browserBaseUrl(info.publicUrl, typed = server),
            providers = config.socialProviders
                .filter { it.id.isNotBlank() }
                .map { SignInProvidersDTO.Provider(it.id, it.name.ifBlank { it.provider.ifBlank { it.id } }) },
        )
    }

    /**
     * A GET to another server than the signed-in one, perhaps, and before anyone is signed in:
     * marked as a probe so the interceptor neither attaches the session nor probes the server.
     * Null for anything but a JSON answer it can read (the web frontend's HTML, a 404 on 0.13).
     */
    private suspend inline fun <reified T> anonymousJson(url: String): T? {
        val response = adventurelogClient.get(url) {
            attributes.put(ProbeRequest, Unit)
            header("X-Is-Mobile", "true")
            header(HttpHeaders.Accept, "application/json")
        }
        if (!response.status.isSuccess()) return null
        return runCatching { json.decodeFromString<T>(response.bodyAsText()) }.getOrNull()
    }

    override suspend fun redeemProviderSignIn(
        url: String,
        code: String,
        codeVerifier: String,
        redirectUri: String,
    ): UserDetailsDTO {
        baseUrl = url.trimEnd('/')
        serverProfile = null
        pendingLoginToken = null
        sessionToken = null
        // The session comes back through onSessionTokenReceived, like a password login's.
        authDataSource.redeemMobileCode(code, codeVerifier, redirectUri)
        return try {
            // The exchange names nobody: who signed in is the account the session belongs to.
            userDataSource.getUserDetails().copy(sessionToken = sessionToken)
        } catch (e: Exception) {
            // A session nobody will use: end it rather than leave it listed on the server.
            endServerSession()
            sessionToken = null
            throw e
        }
    }

    override suspend fun getUserDetails(): UserDetailsDTO {
        ensureInitialized()
        return userDataSource.getUserDetails()
    }

    override suspend fun getAdventures(
        page: Int,
        pageSize: Int
    ): List<LocationDTO> {
        ensureInitialized()
        return adventureDataSource.getLocations(page, pageSize)
    }

    override suspend fun getAdventuresFiltered(
        page: Int,
        pageSize: Int,
        categoryIds: List<String>?,
        sortBy: String?,
        sortOrder: String?,
        isVisited: Boolean?,
        searchQuery: String?,
        includeCollections: Boolean
    ): List<LocationDTO> {
        ensureInitialized()
        return adventureDataSource.getLocationsFiltered(
            page = page,
            pageSize = pageSize,
            categoryIds = categoryIds,
            sortBy = sortBy,
            sortOrder = sortOrder,
            isVisited = isVisited,
            searchQuery = searchQuery,
            includeCollections = includeCollections
        )
    }

    override suspend fun getAdventureDetail(
        objectId: String
    ): LocationDTO {
        ensureInitialized()
        return adventureDataSource.getAdventureDetail(objectId)
    }

    override suspend fun getCollections(
        page: Int,
        pageSize: Int
    ): List<UltraSlimCollectionDTO> {
        ensureInitialized()
        return collectionDataSource.getCollections(page, pageSize)
    }
    
    override suspend fun getAllCollections(): List<UltraSlimCollectionDTO> {
        ensureInitialized()
        return collectionDataSource.getAllCollections()
    }

    override suspend fun getCollectionDetail(
        collectionId: String
    ): CollectionDTO {
        ensureInitialized()
        return collectionDataSource.getCollectionDetail(collectionId)
    }

    override suspend fun createAdventure(
        name: String,
        description: String,
        category: Category,
        rating: Double,
        link: String,
        location: String,
        latitude: String?,
        longitude: String?,
        isPublic: Boolean,
        visits: List<VisitFormData>,
        price: Double?,
        priceCurrency: String?,
        activityTypes: List<String>,
        collectionIds: List<String>
    ): LocationDTO {
        ensureInitialized()
        return adventureDataSource.createLocation(
            name = name,
            description = description,
            category = category,
            rating = rating,
            link = link,
            location = location,
            latitude = latitude,
            longitude = longitude,
            isPublic = isPublic,
            visits = visits,
            price = price,
            priceCurrency = priceCurrency,
            activityTypes = activityTypes,
            collectionIds = collectionIds
        )
    }
    
    private fun ensureInitialized() {
        if (baseUrl == null) {
            logger.e { "Base URL is not initialized, login must be called first" }
            throw IllegalStateException("Base URL is not initialized, login must be called first")
        }
    }

    override suspend fun createCollection(
        name: String,
        description: String,
        isPublic: Boolean,
        startDate: String?,
        endDate: String?,
        link: String?
    ): CollectionDTO {
        ensureInitialized()
        return collectionDataSource.createCollection(
            name = name,
            description = description,
            isPublic = isPublic,
            startDate = startDate,
            endDate = endDate,
            link = link
        )
    }

    override suspend fun getCategories(): List<CategoryDTO> {
        ensureInitialized()
        return categoryDataSource.getCategories()
    }
    
    override suspend fun getCategoryById(categoryId: String): CategoryDTO {
        ensureInitialized()
        return categoryDataSource.getCategoryById(categoryId)
    }
    
    override suspend fun createCategory(
        name: String,
        displayName: String,
        icon: String?
    ): CategoryDTO {
        ensureInitialized()
        return categoryDataSource.createCategory(
            name = name,
            displayName = displayName,
            icon = icon
        )
    }
    
    override suspend fun updateCategory(
        categoryId: String,
        name: String,
        displayName: String,
        icon: String?
    ): CategoryDTO {
        ensureInitialized()
        return categoryDataSource.updateCategory(
            categoryId = categoryId,
            name = name,
            displayName = displayName,
            icon = icon
        )
    }
    
    override suspend fun deleteCategory(categoryId: String) {
        ensureInitialized()
        return categoryDataSource.deleteCategory(categoryId)
    }

    override suspend fun generateDescription(
        name: String
    ): String {
        ensureInitialized()
        return contentDataSource.generateDescription(name)
    }
    
    override suspend fun searchLocations(
        query: String
    ): List<GeocodeSearchResultDTO> {
        ensureInitialized()
        return geocodingDataSource.searchLocations(query)
    }
    
    override suspend fun reverseGeocode(
        latitude: Double,
        longitude: Double
    ): ReverseGeocodeResultDTO {
        ensureInitialized()
        return geocodingDataSource.reverseGeocode(latitude, longitude)
    }
    
    override suspend fun getUserStats(
        username: String
    ): UserStatsDTO {
        ensureInitialized()
        return userDataSource.getUserStats(username)
    }

    override suspend fun updateUserProfile(
        username: String?,
        firstName: String?,
        lastName: String?,
        publicProfile: Boolean?,
        measurementSystem: String?,
        defaultCurrency: String?,
        mapStyle: String?
    ): UserDetailsDTO = userDataSource.updateUserProfile(
        username = username,
        firstName = firstName,
        lastName = lastName,
        publicProfile = publicProfile,
        measurementSystem = measurementSystem,
        defaultCurrency = defaultCurrency,
        mapStyle = mapStyle
    )

    override suspend fun changePassword(currentPassword: String, newPassword: String): Boolean =
        userDataSource.changePassword(currentPassword, newPassword)

    override suspend fun getMediaUsage(): MediaUsageDTO = userDataSource.getMediaUsage()

    override suspend fun getEmailAddresses(): List<EmailAddressDTO> =
        userDataSource.getEmailAddresses()

    override suspend fun addEmailAddress(email: String) = userDataSource.addEmailAddress(email)

    override suspend fun requestEmailVerification(email: String) =
        userDataSource.requestEmailVerification(email)

    override suspend fun setPrimaryEmailAddress(email: String) =
        userDataSource.setPrimaryEmailAddress(email)

    override suspend fun removeEmailAddress(email: String) =
        userDataSource.removeEmailAddress(email)

    override suspend fun getPublicUsers(): List<UserDetailsDTO> {
        ensureInitialized()
        return userDataSource.getPublicUsers()
    }

    override suspend fun getDashboard(): DashboardDTO {
        ensureInitialized()
        return userDataSource.getDashboard()
    }

    override suspend fun shareCollection(collectionId: String, userUuid: String) {
        ensureInitialized()
        collectionDataSource.shareCollection(collectionId, userUuid)
    }

    override suspend fun unshareCollection(collectionId: String, userUuid: String) {
        ensureInitialized()
        collectionDataSource.unshareCollection(collectionId, userUuid)
    }

    override suspend fun revokeInvite(collectionId: String, userUuid: String) {
        ensureInitialized()
        collectionDataSource.revokeInvite(collectionId, userUuid)
    }

    override suspend fun getCalendarEvents(start: String?, end: String?): CalendarEventsDTO {
        ensureInitialized()
        return userDataSource.getCalendarEvents(start, end)
    }

    override suspend fun globalSearch(query: String, limit: Int): SearchResultsDTO {
        ensureInitialized()
        return adventureDataSource.globalSearch(query, limit)
    }

    override suspend fun createVisit(locationId: String, visit: VisitFormData): VisitDTO {
        ensureInitialized()
        return visitDataSource.createVisit(locationId, visit)
    }

    override suspend fun updateVisit(
        visitId: String,
        locationId: String,
        visit: VisitFormData
    ): VisitDTO {
        ensureInitialized()
        return visitDataSource.updateVisit(visitId, locationId, visit)
    }

    override suspend fun deleteVisit(visitId: String) {
        ensureInitialized()
        visitDataSource.deleteVisit(visitId)
    }

    override suspend fun createTrail(locationId: String, trail: TrailFormData): TrailDTO {
        ensureInitialized()
        return trailDataSource.createTrail(locationId, trail)
    }

    override suspend fun updateTrail(
        trailId: String,
        locationId: String,
        trail: TrailFormData
    ): TrailDTO {
        ensureInitialized()
        return trailDataSource.updateTrail(trailId, locationId, trail)
    }

    override suspend fun deleteTrail(trailId: String) {
        ensureInitialized()
        trailDataSource.deleteTrail(trailId)
    }

    override suspend fun duplicateLocation(locationId: String): LocationDTO {
        ensureInitialized()
        return adventureDataSource.duplicateLocation(locationId)
    }

    override suspend fun getShareImage(locationId: String, aspect: String): ByteArray {
        ensureInitialized()
        return adventureDataSource.getShareImage(locationId, aspect)
    }

    override suspend fun duplicateCollection(collectionId: String): CollectionDTO {
        ensureInitialized()
        return collectionDataSource.duplicateCollection(collectionId)
    }

    override suspend fun setCollectionArchived(
        collectionId: String,
        archived: Boolean
    ): CollectionDTO {
        ensureInitialized()
        return collectionDataSource.setArchived(collectionId, archived)
    }

    override suspend fun getCollectionShareImage(
        collectionId: String,
        aspect: String
    ): ByteArray {
        ensureInitialized()
        return collectionDataSource.getShareImage(collectionId, aspect)
    }

    override suspend fun exportCollectionPdf(collectionId: String): ByteArray {
        ensureInitialized()
        return collectionDataSource.exportPdf(collectionId)
    }

    override suspend fun exportCollectionZip(collectionId: String): ByteArray {
        ensureInitialized()
        return collectionDataSource.exportZip(collectionId)
    }

    override suspend fun getArchivedCollections(): List<UltraSlimCollectionDTO> {
        ensureInitialized()
        return collectionDataSource.getArchivedCollections()
    }

    override suspend fun getSharedCollections(): List<UltraSlimCollectionDTO> {
        ensureInitialized()
        return collectionDataSource.getSharedCollections()
    }

    override suspend fun getCollectionInvites(): List<CollectionInviteDTO> {
        ensureInitialized()
        return collectionDataSource.getInvites()
    }

    override suspend fun acceptCollectionInvite(collectionId: String) {
        ensureInitialized()
        collectionDataSource.acceptInvite(collectionId)
    }

    override suspend fun declineCollectionInvite(collectionId: String) {
        ensureInitialized()
        collectionDataSource.declineInvite(collectionId)
    }
    
    override suspend fun deleteAdventure(adventureId: String) {
        ensureInitialized()
        return adventureDataSource.deleteLocation(adventureId)
    }

    override suspend fun updateLocationCollections(locationId: String, collections: List<String>): LocationDTO {
        ensureInitialized()
        return adventureDataSource.updateLocationCollections(locationId, collections)
    }
    
    override suspend fun updateAdventure(
        adventureId: String,
        name: String,
        description: String,
        category: Category?,
        rating: Double,
        link: String,
        location: String,
        latitude: String?,
        longitude: String?,
        isPublic: Boolean,
        tags: List<String>,
        collections: List<String>?,
        visits: List<VisitFormData>,
        price: Double?,
        priceCurrency: String?
    ): LocationDTO {
        ensureInitialized()
        return adventureDataSource.updateAdventure(
            adventureId = adventureId,
            name = name,
            description = description,
            category = category,
            rating = rating,
            link = link,
            location = location,
            latitude = latitude,
            longitude = longitude,
            isPublic = isPublic,
            tags = tags,
            collections = collections,
            visits = visits,
            price = price,
            priceCurrency = priceCurrency,
        )
    }
    
    override suspend fun deleteCollection(collectionId: String) {
        ensureInitialized()
        return collectionDataSource.deleteCollection(collectionId)
    }

    override suspend fun updateCollection(
        collectionId: String,
        name: String,
        description: String,
        isPublic: Boolean,
        startDate: String?,
        endDate: String?,
        link: String?
    ): CollectionDTO {
        ensureInitialized()
        return collectionDataSource.updateCollection(
            collectionId = collectionId,
            name = name,
            description = description,
            isPublic = isPublic,
            startDate = startDate,
            endDate = endDate,
            link = link
        )
    }
    
    override suspend fun getCountries(): List<CountryDTO> {
        ensureInitialized()
        return countriesDataSource.getCountries()
    }
    
    override suspend fun getRegions(countryCode: String): List<RegionDTO> {
        ensureInitialized()
        return countriesDataSource.getRegions(countryCode)
    }
    
    override suspend fun getVisitedRegions(): List<VisitedRegionDTO> {
        ensureInitialized()
        return countriesDataSource.getVisitedRegions()
    }

    override suspend fun createLodging(
        name: String,
        type: String,
        description: String,
        checkIn: String?,
        checkOut: String?,
        timezone: String?,
        reservationNumber: String,
        price: String?,
        priceCurrency: String?,
        link: String,
        location: String,
        isPublic: Boolean,
        collectionId: String
    ): Lodging {
        ensureInitialized()
        return lodgingDataSource.createLodging(
            name, type, description, checkIn, checkOut, timezone,
            reservationNumber, price, priceCurrency, link, location, isPublic, collectionId
        )
    }

    override suspend fun updateLodging(
        lodgingId: String,
        name: String,
        type: String,
        description: String,
        checkIn: String?,
        checkOut: String?,
        timezone: String?,
        reservationNumber: String,
        price: String?,
        priceCurrency: String?,
        link: String,
        location: String,
        isPublic: Boolean
    ): Lodging {
        ensureInitialized()
        return lodgingDataSource.updateLodging(
            lodgingId, name, type, description, checkIn, checkOut, timezone,
            reservationNumber, price, priceCurrency, link, location, isPublic
        )
    }

    override suspend fun deleteLodging(lodgingId: String) {
        ensureInitialized()
        lodgingDataSource.deleteLodging(lodgingId)
    }

    override suspend fun autoGenerateItinerary(collectionId: String): List<ItineraryEntry> {
        ensureInitialized()
        return itineraryDataSource.autoGenerateItinerary(collectionId)
    }

    override suspend fun addItineraryEntry(
        collectionId: String,
        kind: ItineraryItemKind,
        itemId: String,
        date: String?,
        order: Int
    ): ItineraryEntry {
        ensureInitialized()
        return itineraryDataSource.addItineraryEntry(collectionId, kind, itemId, date, order)
    }

    override suspend fun deleteItineraryEntry(collectionId: String, entryId: String) {
        ensureInitialized()
        itineraryDataSource.deleteItineraryEntry(collectionId, entryId)
    }

    override suspend fun getRecommendations(
        latitude: Double?,
        longitude: Double?,
        place: String?,
        category: RecommendationCategory,
        radiusMetres: Int
    ): List<Recommendation> {
        ensureInitialized()
        return recommendationDataSource.getRecommendations(
            latitude, longitude, place, category, radiusMetres
        )
    }

    override suspend fun createChecklist(
        name: String,
        items: List<Pair<String, Boolean>>,
        date: String?,
        isPublic: Boolean,
        collectionId: String
    ): Checklist {
        ensureInitialized()
        return checklistDataSource.createChecklist(name, items, date, isPublic, collectionId)
    }

    override suspend fun updateChecklist(
        checklistId: String,
        name: String,
        items: List<Pair<String, Boolean>>,
        date: String?,
        isPublic: Boolean
    ): Checklist {
        ensureInitialized()
        return checklistDataSource.updateChecklist(checklistId, name, items, date, isPublic)
    }

    override suspend fun deleteChecklist(checklistId: String) {
        ensureInitialized()
        checklistDataSource.deleteChecklist(checklistId)
    }

    override suspend fun createNote(
        name: String,
        content: String,
        date: String?,
        isPublic: Boolean,
        collectionId: String
    ): Note {
        ensureInitialized()
        return noteDataSource.createNote(name, content, date, isPublic, collectionId)
    }

    override suspend fun updateNote(
        noteId: String,
        name: String,
        content: String,
        date: String?,
        isPublic: Boolean
    ): Note {
        ensureInitialized()
        return noteDataSource.updateNote(noteId, name, content, date, isPublic)
    }

    override suspend fun deleteNote(noteId: String) {
        ensureInitialized()
        noteDataSource.deleteNote(noteId)
    }

    override suspend fun refreshVisitedRegions(): Pair<Int, Int> {
        ensureInitialized()
        return countriesDataSource.refreshVisitedRegions()
    }

    override suspend fun markRegionVisited(regionId: String): VisitedRegionDTO {
        ensureInitialized()
        return countriesDataSource.markRegionVisited(regionId)
    }

    override suspend fun unmarkRegionVisited(regionId: String) {
        ensureInitialized()
        countriesDataSource.unmarkRegionVisited(regionId)
    }
    
    override suspend fun getVisitedCities(): List<VisitedCityDTO> {
        ensureInitialized()
        return countriesDataSource.getVisitedCities()
    }
    
    override suspend fun createTransportation(
        name: String,
        type: String,
        description: String,
        rating: Double,
        link: String,
        fromLocation: String,
        toLocation: String,
        departureDate: String,
        arrivalDate: String,
        departureTimezone: String,
        arrivalTimezone: String,
        flightNumber: String,
        distance: String,
        originLatitude: String?,
        originLongitude: String?,
        destinationLatitude: String?,
        destinationLongitude: String?,
        isPublic: Boolean,
        images: List<String>,
        attachments: List<String>,
        collectionId: String?
    ): Transportation {
        ensureInitialized()
        return transportationDataSource.createTransportation(
            name = name,
            type = type,
            description = description,
            rating = rating,
            link = link,
            fromLocation = fromLocation,
            toLocation = toLocation,
            departureDate = departureDate,
            arrivalDate = arrivalDate,
            departureTimezone = departureTimezone,
            arrivalTimezone = arrivalTimezone,
            flightNumber = flightNumber,
            distance = distance,
            originLatitude = originLatitude,
            originLongitude = originLongitude,
            destinationLatitude = destinationLatitude,
            destinationLongitude = destinationLongitude,
            isPublic = isPublic,
            images = images,
            attachments = attachments,
            collectionId = collectionId
        )
    }
    
    override suspend fun updateTransportation(
        transportationId: String,
        name: String,
        type: String,
        description: String,
        rating: Double,
        link: String,
        fromLocation: String,
        toLocation: String,
        departureDate: String,
        arrivalDate: String,
        departureTimezone: String,
        arrivalTimezone: String,
        flightNumber: String,
        distance: String,
        originLatitude: String?,
        originLongitude: String?,
        destinationLatitude: String?,
        destinationLongitude: String?,
        isPublic: Boolean,
        images: List<String>,
        attachments: List<String>,
        collectionId: String?
    ): Transportation {
        ensureInitialized()
        return transportationDataSource.updateTransportation(
            transportationId = transportationId,
            name = name,
            type = type,
            description = description,
            rating = rating,
            link = link,
            fromLocation = fromLocation,
            toLocation = toLocation,
            departureDate = departureDate,
            arrivalDate = arrivalDate,
            departureTimezone = departureTimezone,
            arrivalTimezone = arrivalTimezone,
            flightNumber = flightNumber,
            distance = distance,
            originLatitude = originLatitude,
            originLongitude = originLongitude,
            destinationLatitude = destinationLatitude,
            destinationLongitude = destinationLongitude,
            isPublic = isPublic,
            images = images,
            attachments = attachments,
            collectionId = collectionId
        )
    }
    
    override suspend fun getTransportation(transportationId: String): Transportation {
        ensureInitialized()
        return transportationDataSource.getTransportation(transportationId)
    }
    
    override suspend fun deleteTransportation(transportationId: String) {
        ensureInitialized()
        return transportationDataSource.deleteTransportation(transportationId)
    }
    
    override suspend fun uploadImage(
        contentType: String,
        objectId: String,
        imageBytes: ByteArray,
        fileName: String
    ): ContentImageDTO? {
        ensureInitialized()
        return contentDataSource.uploadImage(
            contentType = contentType,
            objectId = objectId,
            imageBytes = imageBytes,
            fileName = fileName
        )
    }

    override suspend fun deleteImage(imageId: String) {
        ensureInitialized()
        contentDataSource.deleteImage(imageId)
    }

    override suspend fun setPrimaryImage(imageId: String) {
        ensureInitialized()
        contentDataSource.setPrimaryImage(imageId)
    }
}
