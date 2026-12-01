import SwiftUI
import ComposeApp

/// Collections, laid out as Android's: a search field with Filter & sort beside it (a menu here),
/// Mine / Shared / Archived / Invites under it, the trip status filter when one is on, then the
/// collections in the chosen order as grouped rows: the cover the full height on the left, the
/// name, the dates and size, where the trip stands, and the "…" menu.
struct CollectionsView: View {
    @StateObject private var host = ViewModelHost()
    @State private var tab: CollectionsTab = .mine
    @State private var mine: [UltraSlimCollection] = []
    @State private var status = PagingStatus(isRefreshing: true, isLoadingMore: false, endReached: false, error: nil)
    @State private var content = CollectionsTabContent(collections: [], invites: [], isLoading: false, error: nil)
    @State private var invites: [CollectionInvite] = []
    @State private var count: Int32 = 0
    @State private var message: String?
    /// What the server is rendering (a share image, a PDF, a ZIP) while the phone waits for it.
    @State private var busy: String?
    /// The collection whose "Share with People" sheet is open, with who it is shared with.
    @State private var sharing: SharingTarget?
    @State private var deleting: UltraSlimCollection?
    /// Who is signed in: a collection shared with you offers none of its owner's actions.
    @State private var userId: String?
    @State private var creating = false
    @State private var editingId: String?
    @State private var query = ""
    @State private var sort = CollectionSortOptions(sortField: .updatedAt, sortDirection: .descending)
    @State private var statusFilter: TripStatus?

    private var vm: CollectionsViewModel { host.owner.collectionsViewModel() }
    private var presenter: PagingListPresenter<UltraSlimCollection> { host.owner.collectionsPresenter() }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 8) {
                    SearchField(text: $query, prompt: "Search collections")
                    filterMenu
                }
                CountSegments(
                    options: [(CollectionsTab.mine, "Mine", nil), (CollectionsTab.shared, "Shared", nil),
                              (CollectionsTab.archived, "Archived", nil), (CollectionsTab.invites, "Invites", invites.isEmpty ? nil : invites.count)],
                    selection: Binding(get: { tab }, set: { vm.onTabSelected(tab: $0) })
                )
                .padding(.top, 12)
                .padding(.bottom, statusFilter == nil || tab == .invites ? 16 : 10)

                if let statusFilter, tab != .invites {
                    SheetPill(title: Self.statusName(statusFilter), systemImage: Self.statusLook(statusFilter).image,
                              trailingImage: "xmark", active: true) {
                        vm.onStatusFilterChanged(status: nil)
                    }
                    .accessibilityLabel("\(Self.statusName(statusFilter)), remove filter")
                    .padding(.bottom, 16)
                }

                switch tab {
                case .mine: mineList
                case .invites: invitesList
                default: plainList(narrowed(content.collections), loading: content.isLoading, error: content.error)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 4)
            .padding(.bottom, 120)
        }
        .mistBackground()
        .navigationTitle("Collections")
        .navigationSubtitle(count == 1 ? "1 collection" : "\(count) collections")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button { creating = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("New collection")
            }
        }
        .navigationDestination(for: UltraSlimCollection.self) { TripView(collectionId: $0.id, name: $0.name, subtitle: dates($0)) }
        .sheet(isPresented: $creating) { CollectionFormView { presenter.refresh() } }
        .onChange(of: query) { _, v in vm.onSearchQueryChange(query: v.trimmingCharacters(in: .whitespaces)) }
        .task { for await o in vm.sortOptions { sort = o } }
        .task { for await f in vm.statusFilter { statusFilter = f } }
        .sheet(isPresented: Binding(get: { editingId != nil }, set: { if !$0 { editingId = nil } })) {
            CollectionFormView(collectionId: editingId) { presenter.refresh() }
        }
        .refreshable {
            if tab == .mine { presenter.refresh() } else { vm.refresh() }
        }
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { vm.clearActionMessage() } })) {
            Button("OK", role: .cancel) {}
        }
        .confirmationDialog(
            "Delete \(deleting?.name ?? "")?",
            isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }),
            titleVisibility: .visible,
            presenting: deleting
        ) { collection in
            Button("Delete", role: .destructive) { vm.deleteCollection(collectionId: collection.id) }
        } message: { _ in
            Text("Its places stay in Places. Its notes, lists, stays and journeys go with it.")
        }
        // Sent here by Home's invitations banner.
        .onAppear {
            if InvitesRequest.pending { InvitesRequest.pending = false; vm.showInvites() }
        }
        .task { for await t in vm.tab { tab = t } }
        .task { for await c in presenter.items { mine = c } }
        .task { for await s in presenter.status { status = s } }
        .task { for await c in vm.tabContent { content = c } }
        .task { for await i in vm.pendingInvites { invites = i } }
        .task { for await user in host.owner.sessionFlow() { userId = user?.uuid } }
        .task { for await n in vm.collectionCount { count = n.int32Value } }
        .task { for await m in vm.actionMessage { message = m } }
        .task { for await b in vm.busyLabel { busy = b } }
        .task { for await t in vm.sharing { sharing = t } }
        .sheet(isPresented: Binding(get: { sharing != nil }, set: { if !$0 { vm.closeSharing() } })) {
            if let sharing { ShareCollectionView(vm: vm, target: sharing) }
        }
        .overlay(alignment: .bottom) {
            if let busy {
                Label { Text(busy) } icon: { ProgressView() }
                    .font(.subheadline.weight(.medium))
                    .padding(.horizontal, 18).padding(.vertical, 12)
                    .glassEffect(.regular, in: .capsule)
                    .padding(.bottom, 24)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(.snappy, value: busy)
        .task {
            for await d in vm.deleteState {
                if case .success = onEnum(of: d) {
                    presenter.refresh()
                    vm.clearDeleteState()
                }
            }
        }
    }

    // MARK: Mine

    @ViewBuilder
    private var mineList: some View {
        if mine.isEmpty, status.isRefreshing {
            ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 80)
        } else if mine.isEmpty, let error = status.error {
            failed(error) { presenter.retry() }
        } else if mine.isEmpty, narrowing {
            noMatch
        } else if mine.isEmpty {
            ContentUnavailableView("No collections yet", systemImage: "rectangle.stack",
                                   description: Text("Group places into a trip, or into a folder of your own."))
        } else {
            // In the order the filter sheet sets (last updated, newest first, by default), as Android.
            LazyVStack(spacing: 0) {
                ForEach(Array(mine.enumerated()), id: \.element.id) { index, collection in
                    CollectionCard(collection: collection, last: index == mine.count - 1, menu: { menu(collection) })
                        .onAppear { presenter.itemAccessed(index: Int32(index)) }
                }
            }
            .modifier(RowsCard(on: true))
            if status.isLoadingMore {
                ProgressView().frame(maxWidth: .infinity, minHeight: 56)
            }
        }
    }

    // MARK: Search and filters

    /// Sort and status away from the default, for the button's badge (the tab has its own picker).
    private var activeFilters: Int {
        (statusFilter != nil ? 1 : 0) + (sort.sortField != .updatedAt || sort.sortDirection != .descending ? 1 : 0)
    }

    static func statusName(_ status: TripStatus) -> String {
        switch status {
        case .folder: "Folder"
        case .upcoming: "Upcoming"
        case .inProgress: "In progress"
        default: "Completed"
        }
    }

    static func statusLook(_ status: TripStatus) -> (tone: Theme.Tone, image: String) {
        switch status {
        case .folder: (.blue, "folder")
        case .upcoming: (.blue, "airplane")
        case .inProgress: (.amber, "location.fill")
        default: (.green, "checkmark")
        }
    }

    /// Filter & sort, Android's sheet as a menu: the trip status (on Mine, where the server's list
    /// is paged), the order and which way. Each choice applies as it is tapped.
    private var filterMenu: some View {
        Menu {
            if tab == .mine {
                Picker("Trip status", selection: Binding(get: { statusFilter }, set: { vm.onStatusFilterChanged(status: $0) })) {
                    Text("All").tag(TripStatus?.none)
                    ForEach([TripStatus.folder, .upcoming, .inProgress, .completed], id: \.self) { s in
                        Label(Self.statusName(s), systemImage: Self.statusLook(s).image).tag(TripStatus?.some(s))
                    }
                }
            }
            Picker("Sort by", selection: Binding(get: { sort.sortField }, set: { applySort($0, $0 == .name ? .ascending : .descending) })) {
                Label("Recently updated", systemImage: "clock.arrow.circlepath").tag(CollectionSortField.updatedAt)
                Label("Start date", systemImage: "calendar").tag(CollectionSortField.startDate)
                Label("Name", systemImage: "textformat").tag(CollectionSortField.name)
            }
            Picker("Direction", selection: Binding(get: { sort.sortDirection }, set: { applySort(sort.sortField, $0) })) {
                Text(sort.sortField == .name ? "A → Z" : "Oldest first").tag(SortDirection.ascending)
                Text(sort.sortField == .name ? "Z → A" : "Newest first").tag(SortDirection.descending)
            }
            if activeFilters > 0 {
                Button("Reset", systemImage: "arrow.counterclockwise") {
                    vm.onStatusFilterChanged(status: nil)
                    applySort(.updatedAt, .descending)
                }
            }
        } label: {
            RoundFieldLabel(systemImage: "line.3.horizontal.decrease", badge: activeFilters)
        }
        .disabled(tab == .invites)
        .accessibilityLabel(activeFilters > 0 ? "Filter and sort, \(activeFilters) on" : "Filter and sort")
    }

    private func applySort(_ field: CollectionSortField, _ direction: SortDirection) {
        vm.onSortOptionsChanged(options: CollectionSortOptions(sortField: field, sortDirection: direction))
    }

    private var narrowing: Bool { !query.trimmingCharacters(in: .whitespaces).isEmpty || statusFilter != nil }

    /// Shared and archived come whole from the server; the search and status narrow them here,
    /// as the paged list of one's own does in the shared code.
    private func narrowed(_ list: [UltraSlimCollection]) -> [UltraSlimCollection] {
        let q = query.trimmingCharacters(in: .whitespaces)
        var out = list.filter { (q.isEmpty || $0.name.localizedCaseInsensitiveContains(q)) && (statusFilter == nil || $0.status == statusFilter) }
        switch sort.sortField {
        case .name: out.sort { $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending }
        case .startDate: out.sort { ($0.startDate ?? "~") < ($1.startDate ?? "~") }
        default: break
        }
        if sort.sortField != .updatedAt, sort.sortDirection == .descending { out.reverse() }
        return out
    }

    private var noMatch: some View {
        ContentUnavailableView {
            Label("No collections match", systemImage: "magnifyingglass")
        } description: {
            Text(query.isEmpty ? "Nothing here with that status." : "Nothing called “\(query)” here.")
        } actions: {
            Button("Show All") {
                query = ""
                // resetFilters() also goes back to Mine; on Shared or Archived stay where you are.
                if tab == .mine { vm.resetFilters() } else { vm.onStatusFilterChanged(status: nil) }
            }
            .buttonStyle(.glass)
        }
        .padding(.top, 40)
    }

    // MARK: Shared and archived

    @ViewBuilder
    private func plainList(_ collections: [UltraSlimCollection], loading: Bool, error: String?) -> some View {
        if collections.isEmpty, loading {
            ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 80)
        } else if collections.isEmpty, let error {
            failed(error) { vm.refresh() }
        } else if collections.isEmpty, narrowing {
            noMatch
        } else if collections.isEmpty {
            ContentUnavailableView(
                tab == .shared ? "Nothing shared with you" : "Nothing archived",
                systemImage: tab == .shared ? "person.2" : "archivebox",
                description: Text(tab == .shared ? "Collections other people share with you show up here." : "Collections you archive wait here.")
            )
        } else {
            LazyVStack(spacing: 0) {
                ForEach(collections, id: \.id) { collection in
                    CollectionCard(collection: collection, last: collection.id == collections.last?.id, menu: { menu(collection) })
                }
            }
            .modifier(RowsCard(on: true))
        }
    }

    // MARK: Invites

    @ViewBuilder
    private var invitesList: some View {
        if content.invites.isEmpty, content.isLoading {
            ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 80)
        } else if content.invites.isEmpty {
            ContentUnavailableView("No invitations", systemImage: "envelope.open",
                                   description: Text("When someone shares a collection with you, it waits here."))
        } else {
            VStack(spacing: 10) {
                ForEach(content.invites, id: \.id) { invite in
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(spacing: 12) {
                            ToneBadge(systemImage: "envelope.fill", tone: .blue, size: 38)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(invite.collectionName).font(.body.weight(.semibold)).foregroundStyle(Theme.ink)
                                Text("From \(invite.ownerDisplayName)").font(.subheadline).foregroundStyle(Theme.muted)
                            }
                        }
                        HStack(spacing: 10) {
                            Button("Decline") { vm.respondToInvite(invite: invite, accept: false) }
                                .buttonStyle(.glass)
                            Button("Accept") { vm.respondToInvite(invite: invite, accept: true) }
                                .buttonStyle(.glassProminent)
                        }
                        .frame(maxWidth: .infinity, alignment: .trailing)
                    }
                    .padding(14)
                    .mistCard()
                }
            }
        }
    }

    // MARK: Shared pieces

    @ViewBuilder
    private func menu(_ collection: UltraSlimCollection) -> some View {
        let owned = OwnershipKt.ownedBy(ownerId: collection.ownerId, currentUserId: userId)
        // The server renders all three; the share image and the PDF are anyone's, the ZIP the owner's.
        Section {
            Button("Share Image", systemImage: "square.and.arrow.up") { vm.exportCollection(collection: collection, what: .shareCard) }
            Button("Download PDF", systemImage: "doc.richtext") { vm.exportCollection(collection: collection, what: .pdf) }
            if owned {
                Button("Export ZIP", systemImage: "doc.zipper") { vm.exportCollection(collection: collection, what: .zip) }
            }
        }
        .disabled(busy != nil)
        if owned {
            ownerMenu(collection)
        } else {
            // The server refuses these to anyone but the owner, as Android hides them.
            Text("Shared with you. Only its owner can change or delete it.")
        }
    }

    @ViewBuilder
    private func ownerMenu(_ collection: UltraSlimCollection) -> some View {
        Button("Share with People", systemImage: "person.badge.plus") { vm.openSharing(collection: collection) }
        Button("Edit", systemImage: "pencil") { editingId = collection.id }
        Button("Duplicate", systemImage: "plus.square.on.square") { vm.duplicateCollection(collection: collection) }
        if collection.isArchived {
            Button("Restore", systemImage: "tray.and.arrow.up") { vm.setArchived(collection: collection, archived: false) }
        } else {
            Button("Archive", systemImage: "archivebox") { vm.setArchived(collection: collection, archived: true) }
        }
        Button("Delete", systemImage: "trash", role: .destructive) { deleting = collection }
    }

    private func failed(_ error: String, retry: @escaping () -> Void) -> some View {
        ContentUnavailableView {
            Label("Couldn't load collections", systemImage: "wifi.exclamationmark")
        } description: {
            Text(error)
        } actions: {
            Button("Try again", action: retry).buttonStyle(.glassProminent)
        }
    }
}

/// "5–9 Sep · 2 places": the dates when there are any, then the size.
func dates(_ collection: UltraSlimCollection) -> String {
    let places = collection.adventureCount == 1 ? "1 place" : "\(collection.adventureCount) places"
    guard let range = DayRange(start: collection.startDate, end: collection.endDate) else { return places }
    return "\(range.shortText) · \(places)"
}

/// A collection as a grouped row, laid out as Android's card: the cover the full height of the row
/// on the left, the name, "Oct 10–22 · 3 places", where the trip stands, and the "…" menu.
private struct CollectionCard<Menu: View>: View {
    let collection: UltraSlimCollection
    var last = false
    @ViewBuilder let menu: () -> Menu
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        let coverWidth: CGFloat = typeSize.isAccessibilitySize ? 60 : 76
        HStack(spacing: 0) {
            NavigationLink(value: collection) {
                HStack(spacing: 12) {
                    RemoteImage(url: collection.featuredImage) {
                        Rectangle().fill(Theme.Tone.teal.fill)
                            .overlay(Image(systemName: "rectangle.stack").font(.title3).foregroundStyle(Theme.Tone.teal.ink))
                    }
                    .frame(width: coverWidth)
                    .frame(maxHeight: .infinity)
                    .clipped()
                    VStack(alignment: .leading, spacing: 3) {
                        Text(collection.name).font(.body.weight(.semibold)).foregroundStyle(Theme.ink).lineLimit(2)
                        Text(dates(collection)).font(.subheadline).foregroundStyle(Theme.muted)
                        let look = CollectionsView.statusLook(collection.status)
                        ToneTag(text: CollectionsView.statusName(collection.status), tone: look.tone, systemImage: look.image)
                            .padding(.top, 3)
                    }
                    .padding(.vertical, 12)
                    Spacer(minLength: 4)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)

            SwiftUI.Menu { menu() } label: {
                Image(systemName: "ellipsis")
                    .font(.body.weight(.semibold))
                    .foregroundStyle(Theme.glyph)
                    .frame(width: 40, height: 44)
                    .contentShape(.rect)
            }
            .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
            .accessibilityLabel("More for \(collection.name)")
        }
        .frame(minHeight: 84)
        .fixedSize(horizontal: false, vertical: true)
        .overlay(alignment: .bottom) {
            if !last { Rectangle().fill(Theme.separator).frame(height: 0.5).padding(.leading, coverWidth + 12) }
        }
        .contextMenu { menu() }
        .accessibilityElement(children: .contain)
    }
}
