package com.desarrollodroide.adventurelog.feature.collections.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cash.paging.PagingData
import app.cash.paging.cachedIn
import app.cash.paging.filter
import app.cash.paging.map
import com.desarrollodroide.adventurelog.core.common.Either
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionsPagingUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetAllCollectionsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.DeleteCollectionUseCase
import com.desarrollodroide.adventurelog.core.model.UltraSlimCollection
import com.desarrollodroide.adventurelog.core.model.SortDirection
import com.desarrollodroide.adventurelog.feature.collections.model.CollectionSortOptions
import com.desarrollodroide.adventurelog.feature.collections.model.CollectionSortField
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.desarrollodroide.adventurelog.core.model.TripStatus
import com.desarrollodroide.adventurelog.core.domain.usecase.ObserveCollectionsUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import com.desarrollodroide.adventurelog.core.domain.usecase.ArchiveCollectionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.DuplicateCollectionUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.ExportCollectionUseCase
import com.desarrollodroide.adventurelog.core.model.CollectionExport
import com.desarrollodroide.adventurelog.core.model.toSafeFileName
import com.desarrollodroide.adventurelog.feature.ui.util.PlatformFiles
import com.desarrollodroide.adventurelog.core.domain.usecase.GetArchivedCollectionsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetSharedCollectionsUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.GetCollectionInvitesUseCase
import com.desarrollodroide.adventurelog.core.domain.usecase.RespondToCollectionInviteUseCase
import com.desarrollodroide.adventurelog.core.model.CollectionInvite
import com.desarrollodroide.adventurelog.feature.collections.model.CollectionsTab
import com.desarrollodroide.adventurelog.feature.collections.model.CollectionsTabContent
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.desarrollodroide.adventurelog.core.domain.repository.SharingRepository
import com.desarrollodroide.adventurelog.core.model.PublicUser
import com.desarrollodroide.adventurelog.feature.collections.ui.components.ShareSheetState
import com.desarrollodroide.adventurelog.feature.collections.ui.components.SheetMessage

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class CollectionsViewModel(
    private val getCollectionsPagingUseCase: GetCollectionsPagingUseCase,
    private val getAllCollectionsUseCase: GetAllCollectionsUseCase,
    private val deleteCollectionUseCase: DeleteCollectionUseCase,
    private val observeCollectionsUseCase: ObserveCollectionsUseCase,
    private val duplicateCollectionUseCase: DuplicateCollectionUseCase,
    private val archiveCollectionUseCase: ArchiveCollectionUseCase,
    private val exportCollectionUseCase: ExportCollectionUseCase,
    private val platformFiles: PlatformFiles,
    private val getArchivedCollectionsUseCase: GetArchivedCollectionsUseCase,
    private val getSharedCollectionsUseCase: GetSharedCollectionsUseCase,
    private val getCollectionInvitesUseCase: GetCollectionInvitesUseCase,
    private val respondToCollectionInviteUseCase: RespondToCollectionInviteUseCase,
    private val sharingRepository: SharingRepository
) : ViewModel() {

    private val _tab = MutableStateFlow(CollectionsTab.MINE)
    val tab: StateFlow<CollectionsTab> = _tab.asStateFlow()

    /**
     * The archived, shared and invite endpoints answer a whole list rather than pages, so those
     * tabs are held here instead of going through paging.
     */
    private val _tabContent = MutableStateFlow(CollectionsTabContent())
    val tabContent: StateFlow<CollectionsTabContent> = _tabContent.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    /** What the sheet is waiting for, so a slow server-side render does not look like nothing. */
    private val _busyLabel = MutableStateFlow<String?>(null)
    val busyLabel: StateFlow<String?> = _busyLabel.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOptions = MutableStateFlow(CollectionSortOptions())
    val sortOptions: StateFlow<CollectionSortOptions> = _sortOptions.asStateFlow()

    /**
     * Null means every collection. The server computes `status` but does not accept it as a
     * query, so this filters what has been loaded - the same way search here already works, and
     * the same way the web does it.
     */
    private val _statusFilter = MutableStateFlow<TripStatus?>(null)
    val statusFilter: StateFlow<TripStatus?> = _statusFilter.asStateFlow()

    /**
     * How many collections the account holds, for the header. Archived ones are excluded: the
     * list this number sits above comes from /api/collections/, which leaves them out, while the
     * flow behind this count comes from /api/collections/all/, which does not.
     */
    val collectionCount: StateFlow<Int> = observeCollectionsUseCase()
        .map { collections -> collections.count { !it.isArchived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /**
     * Invitations, fetched on entry rather than when a tab is opened.
     *
     * There is no tab any more: an invitation only announces itself when one exists, and the
     * screen cannot know whether one exists without asking.
     */
    private val _pendingInvites = MutableStateFlow<List<CollectionInvite>>(emptyList())
    val pendingInvites: StateFlow<List<CollectionInvite>> = _pendingInvites.asStateFlow()

    /** The collection whose sharing is open, and what is known about who can see it. */
    private val _sharing = MutableStateFlow<SharingTarget?>(null)
    val sharing: StateFlow<SharingTarget?> = _sharing.asStateFlow()

    private val _showSortSheet = MutableStateFlow(false)
    val showSortSheet: StateFlow<Boolean> = _showSortSheet.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _deleteState = MutableStateFlow<DeleteState>(DeleteState.Idle)
    val deleteState: StateFlow<DeleteState> = _deleteState.asStateFlow()

    sealed class DeleteState {
        data object Idle : DeleteState()
        data object Loading : DeleteState()
        /** Carries the id, for the same reason as in the places list. */
        data class Success(val collectionId: String) : DeleteState()
        data class Error(val message: String) : DeleteState()
    }

    val collectionsPagingData: Flow<PagingData<UltraSlimCollection>> = combine(
        _searchQuery.debounce(300).distinctUntilChanged(),
        _sortOptions,
        _statusFilter
    ) { query, sortOptions, status ->
        Triple(query, sortOptions, status)
    }.flatMapLatest { (query, sortOptions, status) ->
        getCollectionsPagingUseCase(
            sortField = sortOptions.sortField.name,
            sortDirection = sortOptions.sortDirection.name
        )
            .map { pagingData ->
                pagingData
                    .filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }
                    .filter { status == null || it.status == status }
            }
    }.cachedIn(viewModelScope)

    init {
        // The count comes from the shared collections flow, which nothing has filled if this is
        // the first screen opened. Paging only ever loads a page at a time, so it cannot answer
        // "how many are there" on its own.
        viewModelScope.launch {
            if (observeCollectionsUseCase().value.isEmpty()) {
                getAllCollectionsUseCase(forceRefresh = false)
            }
        }
        loadPendingInvites()
    }

    private fun loadPendingInvites() {
        viewModelScope.launch {
            val result = getCollectionInvitesUseCase()
            if (result is Either.Right) _pendingInvites.value = result.value
        }
    }

    fun duplicateCollection(collection: UltraSlimCollection) {
        run("Duplicating…") {
            when (val result = duplicateCollectionUseCase(collection.id)) {
                is Either.Left -> result.value
                is Either.Right -> {
                    refresh()
                    "Duplicated as \"${result.value.name}\""
                }
            }
        }
    }

    fun setArchived(collection: UltraSlimCollection, archived: Boolean) {
        run(if (archived) "Archiving…" else "Restoring…") {
            when (val result = archiveCollectionUseCase(collection.id, archived)) {
                is Either.Left -> result.value
                is Either.Right -> {
                    refresh()
                    if (_tab.value == CollectionsTab.ARCHIVED) loadTab(CollectionsTab.ARCHIVED)
                    if (archived) "Moved to the archive" else "Restored from the archive"
                }
            }
        }
    }

    /**
     * Shares or saves one of the files the server renders. All three go through the platform
     * share sheet: the phone has nowhere useful to put a file otherwise, and the server is on a
     * private network so a link would be no use to whoever receives it.
     */
    fun exportCollection(collection: UltraSlimCollection, what: CollectionExport) {
        val label = when (what) {
            CollectionExport.SHARE_CARD -> "Building the share image…"
            CollectionExport.PDF -> "Building the PDF…"
            CollectionExport.ZIP -> "Building the export…"
        }

        run(label) {
            when (val result = exportCollectionUseCase(collection.id, what)) {
                is Either.Left -> result.value
                is Either.Right -> {
                    val fileName = collection.name.toSafeFileName(extension = what.fileExtension)
                    if (platformFiles.share(result.value, fileName)) {
                        null
                    } else {
                        "Nothing on this device can open a .${what.fileExtension} file."
                    }
                }
            }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    private fun run(busy: String, block: suspend () -> String?) {
        if (_busyLabel.value != null) return

        viewModelScope.launch {
            _busyLabel.value = busy
            _actionMessage.value = block()
            _busyLabel.value = null
        }
    }

    /**
     * Straight to pending invitations, asked for again even when that tab is already showing: the
     * way in from Home is a banner saying one is waiting, and a list read earlier may predate it.
     */
    fun showInvites() {
        _tab.value = CollectionsTab.INVITES
        loadTab(CollectionsTab.INVITES)
    }

    fun onTabSelected(tab: CollectionsTab) {
        if (_tab.value == tab) return
        _tab.value = tab
        if (tab != CollectionsTab.MINE) loadTab(tab)
    }

    private fun loadTab(tab: CollectionsTab) {
        viewModelScope.launch {
            _tabContent.value = _tabContent.value.copy(isLoading = true, error = null)

            when (tab) {
                CollectionsTab.MINE -> Unit

                CollectionsTab.ARCHIVED -> when (val r = getArchivedCollectionsUseCase()) {
                    is Either.Left -> _tabContent.value =
                        CollectionsTabContent(error = r.value)
                    is Either.Right -> _tabContent.value =
                        CollectionsTabContent(collections = r.value)
                }

                CollectionsTab.SHARED -> when (val r = getSharedCollectionsUseCase()) {
                    is Either.Left -> _tabContent.value =
                        CollectionsTabContent(error = r.value)
                    is Either.Right -> _tabContent.value =
                        CollectionsTabContent(collections = r.value)
                }

                CollectionsTab.INVITES -> when (val r = getCollectionInvitesUseCase()) {
                    is Either.Left -> _tabContent.value =
                        CollectionsTabContent(error = r.value)
                    is Either.Right -> {
                        _tabContent.value = CollectionsTabContent(invites = r.value)
                        _pendingInvites.value = r.value
                    }
                }
            }
        }
    }

    fun respondToInvite(invite: CollectionInvite, accept: Boolean) {
        run(if (accept) "Accepting…" else "Declining…") {
            when (val r = respondToCollectionInviteUseCase(invite.collectionId, accept)) {
                is Either.Left -> r.value
                is Either.Right -> {
                    refresh()
                    if (accept) {
                        "Joined \"${invite.collectionName}\""
                    } else {
                        "Declined \"${invite.collectionName}\""
                    }
                }
            }
        }
    }

    fun openSharing(collection: UltraSlimCollection) {
        _sharing.value = SharingTarget(
            collectionId = collection.id,
            collectionName = collection.name,
            state = ShareSheetState(sharedWith = collection.sharedWith.toSet())
        )
        viewModelScope.launch {
            val result = sharingRepository.getPublicUsers()
            _sharing.update { target ->
                target?.copy(
                    state = when (result) {
                        is Either.Left -> target.state.copy(isLoading = false, error = result.value)
                        is Either.Right -> target.state.copy(
                            isLoading = false,
                            people = result.value,
                            error = null
                        )
                    }
                )
            }
        }
    }

    /** Ask again for the list of people, keeping the collection the sheet is already open for. */
    fun retrySharing() {
        val target = _sharing.value ?: return
        _sharing.update { it?.copy(state = it.state.copy(isLoading = true, error = null)) }
        viewModelScope.launch {
            val result = sharingRepository.getPublicUsers()
            _sharing.update { current ->
                current?.copy(
                    state = when (result) {
                        is Either.Left -> current.state.copy(isLoading = false, error = result.value)
                        is Either.Right -> current.state.copy(
                            isLoading = false,
                            people = result.value,
                            error = null
                        )
                    }
                )
            }
        }
    }

    fun closeSharing() {
        _sharing.value = null
    }

    fun invite(person: PublicUser) = sharingAction(person) { target ->
        sharingRepository.share(target.collectionId, person.uuid).also { result ->
            if (result is Either.Right) {
                _sharing.update {
                    it?.copy(
                        state = it.state.copy(
                            invitedThisVisit = it.state.invitedThisVisit + person.uuid
                        )
                    )
                }
                say("Invitation sent to @${person.username}")
            }
        }
    }

    fun revoke(person: PublicUser) = sharingAction(person) { target ->
        sharingRepository.revokeInvite(target.collectionId, person.uuid).also { result ->
            if (result is Either.Right) {
                _sharing.update {
                    it?.copy(
                        state = it.state.copy(
                            invitedThisVisit = it.state.invitedThisVisit - person.uuid
                        )
                    )
                }
                say("Invitation to @${person.username} withdrawn")
            }
        }
    }

    fun unshare(person: PublicUser) = sharingAction(person) { target ->
        sharingRepository.unshare(target.collectionId, person.uuid).also { result ->
            if (result is Either.Right) {
                _sharing.update {
                    it?.copy(state = it.state.copy(sharedWith = it.state.sharedWith - person.uuid))
                }
                say("@${person.username} no longer has access")
                refresh()
            }
        }
    }

    private fun sharingAction(
        person: PublicUser,
        block: suspend (SharingTarget) -> Either<String, Unit>
    ) {
        val target = _sharing.value ?: return
        if (target.state.busyUuid != null) return
        _sharing.update { it?.copy(state = it.state.copy(busyUuid = person.uuid, message = null)) }
        viewModelScope.launch {
            val result = block(target)
            _sharing.update { it?.copy(state = it.state.copy(busyUuid = null)) }
            if (result is Either.Left) say(result.value, isError = true)
        }
    }

    /**
     * Where a sharing message goes. The sheet is a window of its own, so the screen's snackbar is
     * drawn behind it and nobody ever saw one - the server's own "Invite already sent to this
     * user", and every failure, included. While the sheet is up it says so itself; once it is
     * closed the snackbar is visible again.
     */
    private fun say(message: String, isError: Boolean = false) {
        if (_sharing.value != null) {
            _sharing.update {
                it?.copy(state = it.state.copy(message = SheetMessage(message, isError)))
            }
        } else {
            _actionMessage.value = message
        }
    }

    fun onStatusFilterChanged(status: TripStatus?) {
        _statusFilter.value = status
    }


    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onSortOptionsChanged(options: CollectionSortOptions) {
        _sortOptions.value = options
    }

    fun showSortSheet() {
        _showSortSheet.value = true
    }

    fun hideSortSheet() {
        _showSortSheet.value = false
    }

    /**
     * How many of the list's settings differ from the defaults, for the filter button's badge.
     * With no controls left on the screen this number is the only thing saying the list has been
     * narrowed at all.
     */
    fun activeFilterCount(): Int {
        val options = _sortOptions.value
        var count = 0
        if (_tab.value != CollectionsTab.MINE) count++
        if (_statusFilter.value != null) count++
        if (options.sortField != CollectionSortField.UPDATED_AT ||
            options.sortDirection != SortDirection.DESCENDING
        ) count++
        return count
    }

    /** Back to the default view: my own collections, every status, newest first. */
    fun resetFilters() {
        _tab.value = CollectionsTab.MINE
        _statusFilter.value = null
        _sortOptions.value = CollectionSortOptions()
    }

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            getAllCollectionsUseCase(forceRefresh = true)
            // An invitation that arrived after the screen was built used to be unreachable: the
            // invites were read once in init, and the banner that opens the Invites tab is drawn
            // from that same list. A refresh asks again.
            loadPendingInvites()
            if (_tab.value != CollectionsTab.MINE) loadTab(_tab.value)
            _isRefreshing.value = false
        }
    }

    fun deleteCollection(collectionId: String) {
        viewModelScope.launch {
            _deleteState.value = DeleteState.Loading
            when (val result = deleteCollectionUseCase(collectionId)) {
                is Either.Left -> {
                    _deleteState.value = DeleteState.Error(result.value)
                }
                is Either.Right -> {
                    // Archived and Shared are held here, not paged, so nothing else takes it out.
                    _tabContent.update { content ->
                        content.copy(collections = content.collections.filterNot { it.id == collectionId })
                    }
                    _deleteState.value = DeleteState.Success(collectionId)
                }
            }
        }
    }

    fun clearDeleteState() {
        _deleteState.value = DeleteState.Idle
    }
}

/** The collection a share sheet is open for. */
data class SharingTarget(
    val collectionId: String,
    val collectionName: String,
    val state: ShareSheetState
)
