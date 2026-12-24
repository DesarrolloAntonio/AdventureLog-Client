import SwiftUI
import ComposeApp

/// Collections, laid out as Android's: a search field with Filter & sort beside it (a menu here),
/// Mine / Shared / Archived / Invites under it, the trip status filter when one is on, then the
/// collections. Ordered by date (iOS's default) they read as a travel diary, Claude Design's 2b:
/// what is coming up as posters, folders in rows, the trips already made down a timeline by year.
/// Ordered by name or by last update they are a plain list in that order. Their actions open on a
/// long press.
struct CollectionsView: View {
    @StateObject private var host = ViewModelHost()
    @State private var tab: CollectionsTab = .mine
    @State private var mine: [UltraSlimCollection] = []
    @State private var status = PagingStatus(isRefreshing: true, isLoadingMore: false, endReached: false, error: nil)
    @State private var content = CollectionsTabContent(collections: [], invites: [], isLoading: false, error: nil)
    @State private var invites: [CollectionInvite] = []
    @State private var count: Int32 = 0
    @State private var message: String?
    @State private var deleteError: String?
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
    @State private var sort = Self.defaultSort
    /// Whether the date order has been handed to the view model yet: it starts on Android's.
    @State private var sortSet = false
    @State private var statusFilter: TripStatus?

    private var vm: CollectionsViewModel { host.owner.collectionsViewModel() }
    private var presenter: PagingListPresenter<UltraSlimCollection> { host.owner.collectionsPresenter() }

    // In parts - the list, its bar and sheets, its messages, what it listens to: as one
    // expression it was more than the compiler on CI could type-check.
    var body: some View {
        withMessages
            .onChange(of: query) { _, v in vm.onSearchQueryChange(query: v.trimmingCharacters(in: .whitespaces)) }
            .task {
                // The diary needs the list by date; Android's default is the last updated first.
                if !sortSet { sortSet = true; applySort(Self.defaultSort.sortField, Self.defaultSort.sortDirection) }
                for await o in vm.sortOptions { sort = o }
            }
            .task { for await f in vm.statusFilter { statusFilter = f } }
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
            .task {
                for await d in vm.deleteState {
                    switch onEnum(of: d) {
                    case .success:
                        presenter.refresh()
                        vm.clearDeleteState()
                    case .error(let e):
                        deleteError = e.message
                        vm.clearDeleteState()
                    default: break
                    }
                }
            }
    }

    private var list: some View {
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
        // Dragging the list puts the keyboard away. The search field scrolls off with the list,
        // so without this a search typed without Return left the keyboard up for good.
        .scrollDismissesKeyboard(.immediately)
        .mistBackground()
    }

    private var screen: some View {
        list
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
        .sheet(isPresented: Binding(get: { editingId != nil }, set: { if !$0 { editingId = nil } })) {
            CollectionFormView(collectionId: editingId) { presenter.refresh() }
        }
        .refreshable {
            if tab == .mine { presenter.refresh() } else { vm.refresh() }
        }
    }

    private var withMessages: some View {
        screen
        .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { vm.clearActionMessage() } })) {
            Button("OK", role: .cancel) {}
        }
        .alert(deleteError ?? "", isPresented: Binding(get: { deleteError != nil }, set: { if !$0 { deleteError = nil } })) {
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
            collectionsBody(mine) { shown in
                if let index = mine.firstIndex(where: { $0.id == shown.id }) { presenter.itemAccessed(index: Int32(index)) }
            }
            if status.isLoadingMore {
                ProgressView().frame(maxWidth: .infinity, minHeight: 56)
            }
        }
    }

    // MARK: Search and filters

    /// Sort and status away from the default, for the button's badge (the tab has its own picker).
    private var activeFilters: Int {
        (statusFilter != nil ? 1 : 0) + (sort.sortField != Self.defaultSort.sortField || sort.sortDirection != Self.defaultSort.sortDirection ? 1 : 0)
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
                    applySort(Self.defaultSort.sortField, Self.defaultSort.sortDirection)
                }
            }
        } label: {
            RoundFieldLabel(systemImage: "line.3.horizontal.decrease", badge: activeFilters)
        }
        .disabled(tab == .invites)
        .accessibilityLabel(activeFilters > 0 ? "Filter and sort, \(activeFilters) on" : "Filter and sort")
    }

    /// By date, newest first: the order the diary reads in.
    private static let defaultSort = CollectionSortOptions(sortField: .startDate, sortDirection: .descending)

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
                // resetFilters() puts back Android's order; iOS's is by date.
                applySort(Self.defaultSort.sortField, Self.defaultSort.sortDirection)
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
            collectionsBody(collections)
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

    /// The collections as a travel diary: what is coming up as posters to swipe through, soonest
    /// first; folders in rows of their own; the trips already made down a timeline by year,
    /// newest first. `onShow` tells the paged list how far down the reader has got.
    @ViewBuilder
    private func collectionsBody(_ collections: [UltraSlimCollection], onShow: @escaping (UltraSlimCollection) -> Void = { _ in }) -> some View {
        if sort.sortField == .startDate {
            diary(collections, newestFirst: sort.sortDirection == .descending, onShow: onShow)
        } else {
            plainRows(collections, onShow: onShow)
        }
    }

    /// Ordered by name or by last update: one row each, in that order, on a single card.
    private func plainRows(_ collections: [UltraSlimCollection], onShow: @escaping (UltraSlimCollection) -> Void) -> some View {
        LazyVStack(spacing: 0) {
            ForEach(Array(collections.enumerated()), id: \.element.id) { index, c in
                link(c, radius: 14) { CollectionRow(collection: c) }.onAppear { onShow(c) }
                if index < collections.count - 1 { Divider().padding(.leading, 70) }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 4)
        .mistCard()
    }

    @ViewBuilder
    private func diary(_ collections: [UltraSlimCollection], newestFirst: Bool, onShow: @escaping (UltraSlimCollection) -> Void) -> some View {
        let upcoming = collections.filter { $0.status == .upcoming || $0.status == .inProgress }
            .sorted { ($0.startDate ?? "") < ($1.startDate ?? "") }
        let folders = collections.filter { $0.status == .folder }
            .sorted { $0.name.localizedCaseInsensitiveCompare($1.name) == .orderedAscending }
        let made = collections.filter { $0.status == .completed }
            .sorted { newestFirst ? ($0.startDate ?? "") > ($1.startDate ?? "") : ($0.startDate ?? "") < ($1.startDate ?? "") }
        let years = Dictionary(grouping: made) { String(($0.startDate ?? "").prefix(4)) }
        VStack(alignment: .leading, spacing: 14) {
            if !upcoming.isEmpty {
                HStack(alignment: .firstTextBaseline) {
                    Text("Coming up").font(.title3.weight(.bold)).foregroundStyle(Theme.ink)
                    Spacer()
                    Text(upcoming.count == 1 ? "1 trip" : "\(upcoming.count) trips")
                        .font(.subheadline.weight(.semibold)).foregroundStyle(Theme.accent)
                }
                .padding(.horizontal, 4)
                if let only = upcoming.first, upcoming.count == 1 {
                    // A single poster on the left of an empty row looked lost, and its name was cut.
                    link(only, radius: 24) { CollectionPoster(collection: only, wide: true) }.onAppear { onShow(only) }
                } else {
                    ScrollView(.horizontal, showsIndicators: false) {
                        LazyHStack(spacing: 12) {
                            ForEach(upcoming, id: \.id) { c in
                                link(c, radius: 24) { CollectionPoster(collection: c) }.onAppear { onShow(c) }
                            }
                        }
                        .scrollTargetLayout()
                    }
                    .scrollTargetBehavior(.viewAligned)
                    .contentMargins(.horizontal, 16, for: .scrollContent)
                    .scrollClipDisabled()
                    .padding(.horizontal, -16)
                }
            }
            ForEach(years.keys.sorted(by: newestFirst ? (>) : (<)), id: \.self) { year in
                let trips = years[year] ?? []
                VStack(alignment: .leading, spacing: 0) {
                    HStack(alignment: .firstTextBaseline, spacing: 10) {
                        Text(year).font(.title.weight(.heavy)).foregroundStyle(Theme.ink)
                        Text(trips.count == 1 ? "1 trip" : "\(trips.count) trips").font(.subheadline).foregroundStyle(Theme.muted)
                    }
                    .padding(.horizontal, 4)
                    .padding(.top, 4)
                    ForEach(trips, id: \.id) { c in
                        link(c, radius: 12) { TimelineRow(collection: c) }.onAppear { onShow(c) }
                    }
                }
            }
            if !folders.isEmpty {
                // Folders have no dates, so no place on the timeline. Some people keep most of their
                // collections as folders (one per province): a grid of albums, A to Z, as Photos
                // lays out its albums.
                HStack(alignment: .firstTextBaseline, spacing: 10) {
                    Text("Folders").font(.title3.weight(.bold)).foregroundStyle(Theme.ink)
                    Text("\(folders.count)").font(.subheadline).foregroundStyle(Theme.muted)
                }
                .padding(.horizontal, 4)
                .padding(.top, 6)
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 104), spacing: 12, alignment: .top)], spacing: 18) {
                    ForEach(folders, id: \.id) { c in
                        link(c, radius: 18) { FolderTile(collection: c) }.onAppear { onShow(c) }
                    }
                }
            }
        }
    }

    /// A collection that opens its trip on a tap and its actions on a long press.
    private func link<Content: View>(_ collection: UltraSlimCollection, radius: CGFloat, @ViewBuilder _ content: () -> Content) -> some View {
        NavigationLink(value: collection) { content() }
            .buttonStyle(.plain)
            .contentShape(.contextMenuPreview, .rect(cornerRadius: radius, style: .continuous))
            .contextMenu { menu(collection) }
    }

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

/// A trip coming up as a poster: the cover photo with the name over a dark fade, or, without one,
/// the day it starts in large type on a Coast Mist wash; how soon it starts in a pill on top.
private struct CollectionPoster: View {
    let collection: UltraSlimCollection
    /// The only trip coming up: the whole width, not a poster stranded on the left.
    var wide = false
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        let photo = !(collection.featuredImage ?? "").isEmpty
        let large = typeSize.isAccessibilitySize
        Color.clear
            .frame(width: wide ? nil : (large ? 300 : 196), height: large ? 320 : (wide ? 220 : 244))
            .frame(maxWidth: wide ? .infinity : nil)
            .overlay { RemoteImage(url: collection.featuredImage) { DiaryCover(collection: collection, poster: true) } }
            .overlay {
                if photo {
                    LinearGradient(colors: [.black.opacity(0), .black.opacity(0.78)], startPoint: UnitPoint(x: 0.5, y: 0.38), endPoint: .bottom)
                }
            }
            .overlay(alignment: .topLeading) {
                Label(soon(collection) ?? "", systemImage: collection.status == .inProgress ? "location.fill" : "airplane")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(Color(light: 0x0B5F67, dark: 0x0B5F67))
                    .padding(.horizontal, 10).padding(.vertical, 5)
                    .background(.white.opacity(0.86), in: .capsule)
                    .padding(12)
            }
            .overlay(alignment: .bottomLeading) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(collection.name).font(wide ? .title2.weight(.heavy) : .title3.weight(.heavy)).lineLimit(2)
                        .minimumScaleFactor(0.8)
                        .foregroundStyle(photo ? .white : Theme.ink)
                    Text(when).font(.footnote.weight(.medium)).lineLimit(1)
                        .foregroundStyle(photo ? .white.opacity(0.88) : Theme.muted)
                }
                .padding(14)
            }
            .clipShape(.rect(cornerRadius: 24, style: .continuous))
            .shadow(color: .black.opacity(0.08), radius: 9, y: 6)
    }

    /// "Jan 15 – 20 · 6 places": no year, the pill already says how soon.
    private var when: String {
        let places = collection.adventureCount == 1 ? "1 place" : "\(collection.adventureCount) places"
        guard case let .range(a, b)? = DayRange(start: collection.startDate, end: collection.endDate) else { return places }
        let days = Calendar.current.isDate(a, inSameDayAs: b)
            ? a.formatted(.dateTime.day().month(.abbreviated))
            : (a..<b).formatted(Date.IntervalFormatStyle().day().month(.abbreviated))
        return "\(days) · \(places)"
    }
}

/// A folder as an album: its cover (a photo of one of its places, or its initial on a Coast Mist
/// wash), the name and how many places it holds. `side` nil fills the grid cell.
private struct FolderTile: View {
    let collection: UltraSlimCollection
    var side: CGFloat? = nil

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Color.clear
                .aspectRatio(1, contentMode: .fit)
                .frame(width: side)
                .overlay { RemoteImage(url: collection.featuredImage, thumbnail: 160) { cover } }
                .clipShape(.rect(cornerRadius: 18, style: .continuous))
            VStack(alignment: .leading, spacing: 1) {
                Text(collection.name).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.ink).lineLimit(1)
                Text(collection.adventureCount == 1 ? "1 place" : "\(collection.adventureCount) places")
                    .font(.footnote).foregroundStyle(Theme.muted).lineLimit(1)
            }
            .padding(.horizontal, 2)
        }
        .frame(width: side, alignment: .leading)
        .contentShape(.rect)
    }

    private var cover: some View {
        DiaryCover.wash(collection.name)
            .overlay {
                Text(String(collection.name.prefix(1)).uppercased())
                    .font(.system(size: 56, weight: .heavy))
                    .foregroundStyle(DiaryCover.ink.opacity(0.85))
            }
            .overlay(alignment: .bottomTrailing) {
                Image(systemName: "folder.fill").font(.footnote).foregroundStyle(DiaryCover.ink.opacity(0.55)).padding(10)
            }
    }
}

/// A trip already made on the year's timeline: the day it started, a dot on the spine, its cover
/// with two more behind it (an album, not a single place), the name and how long it lasted.
private struct TimelineRow: View {
    let collection: UltraSlimCollection
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        let start = collection.startDate.flatMap(DayRange.day)
        if typeSize.isAccessibilitySize {
            // No room for the date column and the spine: the date joins the line under the name.
            VStack(alignment: .leading, spacing: 6) {
                StackedCover(side: 80, radius: 14) {
                    RemoteImage(url: collection.featuredImage, thumbnail: 80) { DiaryCover(collection: collection, poster: false) }
                }
                Text(collection.name).font(.callout.weight(.semibold)).foregroundStyle(Theme.ink)
                Text([start.map { $0.formatted(.dateTime.day().month(.abbreviated)) }, length].compactMap { $0 }.joined(separator: " · "))
                    .font(.subheadline).foregroundStyle(Theme.muted)
            }
            .padding(.vertical, 10)
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(.rect)
        } else {
            timeline(start)
        }
    }

    private func timeline(_ start: Date?) -> some View {
        HStack(spacing: 10) {
            VStack(spacing: 3) {
                Text(start.map { $0.formatted(.dateTime.month(.abbreviated)).uppercased() } ?? "")
                    .font(.caption2.weight(.bold)).tracking(1).foregroundStyle(Theme.accent)
                Text(start.map { $0.formatted(.dateTime.day()) } ?? "").font(.title3.weight(.bold)).foregroundStyle(Theme.ink)
            }
            .frame(width: 40)
            ZStack {
                Rectangle().fill(Theme.accent.opacity(0.2)).frame(width: 2).frame(maxHeight: .infinity)
                Circle().fill(Theme.accent).frame(width: 10, height: 10)
                    .background(Circle().fill(Color(light: 0xEEF2F2, dark: 0x0C1518)).padding(-3))
            }
            .frame(width: 14)
            StackedCover(side: 60, radius: 12) {
                RemoteImage(url: collection.featuredImage, thumbnail: 60) { DiaryCover(collection: collection, poster: false) }
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(collection.name).font(.callout.weight(.semibold)).foregroundStyle(Theme.ink).lineLimit(2)
                Text(length).font(.subheadline).foregroundStyle(Theme.muted).lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(minHeight: 76)
        .fixedSize(horizontal: false, vertical: true)
        .contentShape(.rect)
    }

    /// "9 days · 3 places": how long it lasted rather than its dates again.
    private var length: String {
        let places = collection.adventureCount == 1 ? "1 place" : "\(collection.adventureCount) places"
        guard let range = DayRange(start: collection.startDate, end: collection.endDate) else { return places }
        let days = range.nights + 1
        return "\(days == 1 ? "1 day" : "\(days) days") · \(places)"
    }
}

/// A cover with two more peeking out behind it, the way an album reads as many photos.
private struct StackedCover<Content: View>: View {
    let side: CGFloat
    let radius: CGFloat
    @ViewBuilder var content: Content

    var body: some View {
        content
            .frame(width: side, height: side)
            .clipShape(.rect(cornerRadius: radius, style: .continuous))
            .background(alignment: .top) {
                ZStack(alignment: .top) {
                    RoundedRectangle(cornerRadius: 8, style: .continuous).fill(Theme.accent.opacity(0.12))
                        .frame(width: side - 16, height: 18).offset(y: -6)
                    RoundedRectangle(cornerRadius: 9, style: .continuous).fill(Theme.accent.opacity(0.24))
                        .frame(width: side - 8, height: 18).offset(y: -3)
                }
            }
            .padding(.top, 6)
    }
}

/// The cover of a collection without photos: a Coast Mist wash with the day it starts (a folder
/// shows a folder), rather than an empty square.
private struct DiaryCover: View {
    let collection: UltraSlimCollection
    let poster: Bool

    private static let washes: [(UInt32, UInt32, UInt32, UInt32)] = [
        (0xFCE4D6, 0xF4CBB6, 0x3D2D2A, 0x2B201E),
        (0xDEE9FB, 0xC2D5F4, 0x22314B, 0x172238),
        (0xD7F2EB, 0xB6E2D6, 0x1D3B37, 0x122926),
    ]

    static let ink = Color(light: 0x0B5F67, dark: 0xA6E3E8)

    /// One of three Coast Mist washes, always the same for the same name.
    static func wash(_ name: String) -> LinearGradient {
        let wash = washes[name.unicodeScalars.reduce(0) { $0 + Int($1.value) } % washes.count]
        return LinearGradient(colors: [Color(light: wash.0, dark: wash.2), Color(light: wash.1, dark: wash.3)],
                              startPoint: .topLeading, endPoint: .bottomTrailing)
    }

    var body: some View {
        let ink = Self.ink
        let start = collection.startDate.flatMap(DayRange.day)
        Self.wash(collection.name)
            .overlay(alignment: poster ? .top : .center) {
                if let start {
                    VStack(spacing: poster ? 4 : 2) {
                        Text(start.formatted(.dateTime.month(.abbreviated)).uppercased())
                            .font(.system(size: poster ? 14 : 9, weight: .bold)).tracking(poster ? 2.2 : 0.9)
                        Text(start.formatted(.dateTime.day()))
                            .font(.system(size: poster ? 92 : 22, weight: poster ? .heavy : .bold))
                            .tracking(poster ? -4 : 0)
                    }
                    .foregroundStyle(ink)
                    .padding(.top, poster ? 44 : 0)
                } else {
                    Image(systemName: "folder").font(.system(size: poster ? 44 : 22)).foregroundStyle(ink)
                }
            }
    }
}

/// A collection in a plain list (ordered by name or by last update): its stacked cover, the name,
/// "Sep 5 – 9 · 2 places", and on the right how soon it starts when it has not yet.
private struct CollectionRow: View {
    let collection: UltraSlimCollection
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        let layout = typeSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: 8)) : AnyLayout(HStackLayout(spacing: 13))
        layout {
            StackedCover(side: 56, radius: 11) {
                RemoteImage(url: collection.featuredImage, thumbnail: 56) { DiaryCover(collection: collection, poster: false) }
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(collection.name).font(.body.weight(.semibold)).foregroundStyle(Theme.ink).lineLimit(2)
                Text(collection.status == .folder ? "Folder · \(dates(collection))" : dates(collection))
                    .font(.subheadline).foregroundStyle(Theme.muted).lineLimit(2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if let soon = soon(collection) {
                Text(soon).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.accent)
            }
        }
        .padding(.vertical, 10)
        .contentShape(.rect)
    }
}

/// How soon a trip starts, said only when there is news: "In 8 days", "Tomorrow", "Today", "Now".
private func soon(_ collection: UltraSlimCollection) -> String? {
    switch collection.status {
    case .inProgress: return "Now"
    case .upcoming:
        switch collection.daysUntilStart?.intValue {
        case nil: return "Upcoming"
        case 0: return "Today"
        case 1: return "Tomorrow"
        case let days?: return "In \(days) days"
        }
    default: return nil
    }
}
