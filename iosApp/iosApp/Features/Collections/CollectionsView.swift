import SwiftUI
import ComposeApp

/// Collections, as Android lays it out: a search field with Filter & sort beside it, Mine / Shared
/// / Archived / Invites under it, the trip status filter when one is on, then the collections in
/// the chosen order as tickets: the cover the full height on the left, the name, DATES and PLACES,
/// and the "…" menu.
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
    @State private var showFilters = false

    private var vm: CollectionsViewModel { host.owner.collectionsViewModel() }
    private var presenter: PagingListPresenter<UltraSlimCollection> { host.owner.collectionsPresenter() }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 10) {
                    SearchField(text: $query, prompt: "Search collections")
                    RoundFieldButton(systemImage: "slider.horizontal.3", label: "Filter and sort", badge: activeFilters) {
                        showFilters = true
                    }
                    .disabled(tab == .invites)
                }
                CountSegments(
                    options: [(CollectionsTab.mine, "Mine", nil), (CollectionsTab.shared, "Shared", nil),
                              (CollectionsTab.archived, "Archived", nil), (CollectionsTab.invites, "Invites", invites.isEmpty ? nil : invites.count)],
                    selection: Binding(get: { tab }, set: { vm.onTabSelected(tab: $0) })
                )
                .padding(.top, 12)
                .padding(.bottom, statusFilter == nil || tab == .invites ? 16 : 10)

                if let statusFilter, tab != .invites {
                    SheetPill(title: Self.statusName(statusFilter), trailingImage: "xmark", active: true) {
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
        .sheet(isPresented: $showFilters) { CollectionsFilterSheet(vm: vm, sort: sort, status: statusFilter, showsStatus: tab == .mine) }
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
            LazyVStack(spacing: 10) {
                ForEach(Array(mine.enumerated()), id: \.element.id) { index, collection in
                    CollectionCard(collection: collection, menu: { menu(collection) })
                        .onAppear { presenter.itemAccessed(index: Int32(index)) }
                }
                if status.isLoadingMore {
                    ProgressView().frame(maxWidth: .infinity, minHeight: 56)
                }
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
        case .folder: "📁 Folder"
        case .upcoming: "🚀 Upcoming"
        case .inProgress: "🎯 In progress"
        default: "🏁 Completed"
        }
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
            LazyVStack(spacing: 10) {
                ForEach(collections, id: \.id) { collection in
                    CollectionCard(collection: collection, menu: { menu(collection) })
                }
            }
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

/// A collection as Android's ticket: the cover the full height of the card on the left, past a
/// perforation the name, then DATES and PLACES as the stubs a ticket would print, and the "…" menu.
private struct CollectionCard<Menu: View>: View {
    let collection: UltraSlimCollection
    @ViewBuilder let menu: () -> Menu
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        NavigationLink(value: collection) {
            HStack(spacing: 0) {
                RemoteImage(url: collection.featuredImage) {
                    Rectangle().fill(Theme.Tone.teal.fill)
                        .overlay(Image(systemName: "rectangle.stack").font(.title2).foregroundStyle(Theme.Tone.teal.ink))
                }
                .frame(width: typeSize.isAccessibilitySize ? 88 : 116)
                .frame(maxHeight: .infinity)
                .overlay(alignment: .trailing) {
                    Rectangle()
                        .stroke(Theme.separator, style: StrokeStyle(lineWidth: 1, dash: [4, 4]))
                        .frame(width: 1)
                }

                VStack(alignment: .leading, spacing: 12) {
                    Text(collection.name)
                        .font(.title3.weight(.heavy))
                        .foregroundStyle(Theme.ink)
                        .lineLimit(2)
                        .padding(.trailing, 32)
                    HStack(alignment: .top, spacing: 18) {
                        stub("Dates", dates)
                        stub("Places", "\(collection.adventureCount)")
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 14)
                .padding(.vertical, 14)
            }
            .frame(minHeight: 116)
            .fixedSize(horizontal: false, vertical: true)
            .clipShape(.rect(cornerRadius: Theme.Radius.card, style: .continuous))
            .mistCard()
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .overlay(alignment: .topTrailing) {
            SwiftUI.Menu { menu() } label: {
                Image(systemName: "ellipsis")
                    .font(.body.weight(.semibold))
                    .foregroundStyle(Theme.glyph)
                    .frame(width: 44, height: 44)
                    .contentShape(.rect)
            }
            .padding(.top, 2)
            .padding(.trailing, 2)
            .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
            .accessibilityLabel("More for \(collection.name)")
        }
        .contextMenu { menu() }
        .accessibilityElement(children: .contain)
    }

    /// "10–22 OCT", or "—" for a folder with no dates.
    private var dates: String {
        DayRange(start: collection.startDate, end: collection.endDate)?.shortText.uppercased() ?? "—"
    }

    private func stub(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label.uppercased())
                .font(.caption2.weight(.bold)).tracking(0.8)
                .foregroundStyle(Theme.muted)
            Text(value)
                .font(.headline.weight(.heavy))
                .foregroundStyle(Theme.ink)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
    }
}
