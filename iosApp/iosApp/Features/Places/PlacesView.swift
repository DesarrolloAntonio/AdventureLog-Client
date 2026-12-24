import SwiftUI
import ComposeApp

/// Places, as Android lays it out: the library's totals under the title, a search field with the
/// list / photos switch beside it, All · Visited · Planned with their counts, then three pills that
/// each open a sheet (Filters, Category, Sort), and the places as rows with their photos or as
/// photo cards.
struct PlacesView: View {
    /// How the places are drawn; kept between launches, as Android keeps it.
    enum Layout: String { case rows, photos }

    @StateObject private var host = ViewModelHost()
    // Photos first; under a new key, so a list chosen under the old default starts on photos too.
    @AppStorage("places.view") private var layout: Layout = .photos
    @State private var places: [Location] = []
    @State private var status = PagingStatus(isRefreshing: true, isLoadingMore: false, endReached: false, error: nil)
    @State private var counts: UserStats?
    @State private var filters: LocationFilters?
    @State private var categories: [ComposeApp.Category] = []
    @State private var query = ""
    @State private var sheet: Sheet?
    @State private var creating = false
    @State private var message: String?
    @State private var deleteError: String?
    @State private var deleting: Location?
    @State private var managing: Location?
    @State private var opened: Location?
    /// Every place grouped by country, when that is the sort; the shared code loads them all.
    @State private var countryGroups: (any LocationsViewModelCountryGroupsState)?
    /// A place opened in its form from its menu, and whether for a new photo.
    @State private var editing: (place: Location, photo: Bool)?
    @State private var collections: [UltraSlimCollection] = []
    @State private var collectionsLoading = false
    @State private var savingCollections = false
    @State private var collectionsError: String?

    private enum Sheet: Identifiable { case filters, category; var id: Self { self } }

    private var vm: LocationsViewModel { host.owner.locationsViewModel() }
    private var presenter: PagingListPresenter<Location> { host.owner.locationsPresenter() }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 8) {
                    SearchField(text: $query, prompt: "Search places") { submit() }
                    RoundFieldButton(systemImage: layout == .rows ? "rectangle.grid.1x2" : "list.bullet",
                                     label: layout == .rows ? "Show photos" : "Show as a list") {
                        withAnimation(.snappy) { layout = layout == .rows ? .photos : .rows }
                    }
                }
                CountSegments(
                    options: [(VisitedFilter.all, "All", counts.map { Int($0.locationCount) }),
                              (VisitedFilter.visited, "Visited", counts.map { Int($0.visitedLocationCount) }),
                              (VisitedFilter.notVisited, "Planned", counts.map { Int($0.locationCount - $0.visitedLocationCount) })],
                    selection: Binding(get: { visited }, set: { setVisited($0) })
                )
                pills
                content.padding(.top, 4)
            }
            .padding(.horizontal, 16)
            .padding(.top, 4)
            .padding(.bottom, 120)
        }
        // Dragging the list puts the keyboard away. The search field scrolls off with the list,
        // so without this a search typed without Return left the keyboard up for good.
        .scrollDismissesKeyboard(.immediately)
        .mistBackground()
        .navigationTitle("Places")
        .navigationSubtitle(subtitle)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button { creating = true } label: { Image(systemName: "plus") }
                    .accessibilityLabel("New place")
            }
        }
        .navigationDestination(item: $opened) { PlaceView(placeId: $0.id, name: $0.name, subtitle: whereabouts($0)) }
        .sheet(isPresented: $creating) { PlaceFormView {} }
        .sheet(isPresented: Binding(get: { editing != nil }, set: { if !$0 { editing = nil } })) {
            if let editing { PlaceFormView(placeId: editing.place.id, addingPhoto: editing.photo) {} }
        }
        .sheet(item: $managing) { place in
            CollectionsPickerView(
                place: place,
                collections: collections,
                loading: collectionsLoading,
                saving: savingCollections,
                error: collectionsError,
                clearError: { collectionsError = nil; vm.clearUpdateCollectionsState() },
                refresh: { vm.refreshCollections() },
                save: { vm.updateAdventureCollections(adventureId: place.id, collectionIds: $0) }
            )
        }
        .sheet(item: $sheet) { which in
            if let filters {
                switch which {
                case .filters: PlacesFiltersSheet(vm: vm, filters: filters, categories: categories)
                case .category: PlacesCategorySheet(vm: vm, filters: filters)
                }
            }
        }
        .refreshable {
            presenter.refresh()
            vm.loadLibraryCounts()
        }
        .onChange(of: query) { _, v in
            vm.onSearchQueryChange(query: v)
            // Emptying the field brings every place back without a Return.
            if v.isEmpty { vm.executeSearch() }
        }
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
        ) { place in
            Button("Delete", role: .destructive) { vm.deleteAdventure(adventureId: place.id) }
        } message: { _ in
            Text("Its visits and photos go with it. This can't be undone.")
        }
        // A place saved anywhere, here or from its own page, reloads the list and its counts.
        .onReceive(NotificationCenter.default.publisher(for: .placeSaved)) { _ in
            presenter.refresh()
            vm.loadLibraryCounts()
        }
        .task { for await p in presenter.items { places = p } }
        .task { for await s in presenter.status { status = s } }
        .task { for await c in vm.libraryCounts { counts = c } }
        .task { for await f in vm.filters { filters = f } }
        .task { for await c in vm.categories { categories = c } }
        .task { for await m in vm.actionMessage { message = m } }
        .task { for await g in vm.countryGroups { countryGroups = g } }
        .task { for await c in vm.collections { collections = c } }
        .task { for await l in vm.collectionsLoading { collectionsLoading = l.boolValue } }
        .task {
            for await s in vm.updateCollectionsState {
                savingCollections = false
                switch onEnum(of: s) {
                case .loading: savingCollections = true
                case .success:
                    managing = nil
                    vm.clearUpdateCollectionsState()
                    NotificationCenter.default.post(name: .placeSaved, object: nil)
                case .error(let e): collectionsError = e.message
                case .idle: break
                }
            }
        }
        .task {
            // A deleted place leaves the list at once; the totals follow, here and on Home.
            for await d in vm.deleteState {
                switch onEnum(of: d) {
                case .success:
                    NotificationCenter.default.post(name: .placeSaved, object: nil)
                    vm.clearDeleteState()
                case .error(let e):
                    deleteError = e.message
                    vm.clearDeleteState()
                default: break
                }
            }
        }
    }

    private func submit() {
        vm.onSearchQueryChange(query: query)
        vm.executeSearch()
    }

    /// "22 places · 7 countries visited", as Android heads the screen.
    private var subtitle: String {
        guard let c = counts else { return " " }
        return "\(plural(Int(c.locationCount), "place")) · \(plural(Int(c.visitedCountryCount), "country", "countries")) visited"
    }

    // MARK: Filters

    private var visited: VisitedFilter { filters?.visitedFilter ?? .all }

    private func setVisited(_ v: VisitedFilter) {
        guard let f = filters else { return }
        vm.onFiltersChanged(filters: f.doCopy(
            categoryNames: f.categoryNames, sortField: f.sortField, sortDirection: f.sortDirection,
            visitedFilter: v, includeCollections: f.includeCollections, tags: f.tags
        ))
    }

    /// Filters, Category and Sort, as Android lines them up: each says what it is set to, and is
    /// teal while it changes the list. Sort is a menu; the other two open a sheet.
    private var pills: some View {
        let f = filters
        let picked = f?.categoryNames ?? []
        let filterCount = picked.count + (f?.tags.count ?? 0) + ((f?.includeCollections ?? true) ? 0 : 1)
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                SheetPill(title: filterCount > 0 ? "Filters · \(filterCount)" : "Filters", systemImage: "slider.horizontal.3",
                          active: filterCount > 0) { sheet = .filters }
                SheetPill(title: categoryTitle(picked), trailingImage: "chevron.down", active: !picked.isEmpty) { sheet = .category }
                PlacesSortMenu(vm: vm, filters: f)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 2)
        }
        .padding(.horizontal, -16)
        .disabled(filters == nil)
    }

    /// "Category", "Hiking", or "Hiking +2".
    private func categoryTitle(_ names: [String]) -> String {
        guard let first = names.first else { return "Category" }
        let label = categories.first { $0.name == first }?.displayName ?? first
        return names.count == 1 ? label : "\(label) +\(names.count - 1)"
    }

    private var isFiltered: Bool {
        guard let f = filters else { return false }
        return f.visitedFilter != .all || !f.categoryNames.isEmpty || !f.tags.isEmpty || !f.includeCollections || !query.isEmpty
    }

    // MARK: List

    @ViewBuilder
    private var content: some View {
        if filters?.sortField == .country {
            byCountry
        } else if places.isEmpty, status.isRefreshing {
            ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 80)
        } else if places.isEmpty, let error = status.error {
            ContentUnavailableView {
                Label("Couldn't load places", systemImage: "wifi.exclamationmark")
            } description: {
                Text(error)
            } actions: {
                Button("Try again") { presenter.retry() }.buttonStyle(.glassProminent)
            }
        } else if places.isEmpty {
            ContentUnavailableView {
                Label(isFiltered ? "No places match" : "No places yet", systemImage: "mappin.slash")
            } description: {
                Text(isFiltered ? "Try other filters or another search." : "Places you add show up here.")
            } actions: {
                if isFiltered {
                    Button("Show All") { query = ""; vm.clearFilters() }.buttonStyle(.glass)
                }
            }
        } else {
            LazyVStack(spacing: layout == .rows ? 10 : 14) {
                ForEach(Array(places.enumerated()), id: \.element.id) { index, place in
                    item(place)
                        .onAppear { presenter.itemAccessed(index: Int32(index)) }
                }
            }
            Group {
                if status.isLoadingMore {
                    ProgressView().frame(maxWidth: .infinity, minHeight: 56)
                } else if status.error != nil {
                    Button("Couldn't load more. Try again") { presenter.retry() }
                        .frame(maxWidth: .infinity, minHeight: 56)
                }
            }
        }
    }

    @ViewBuilder
    private func item(_ place: Location) -> some View {
        switch layout {
        case .rows: PlaceListRow(place: place, open: { opened = place }) { actions(place) }
        case .photos: PlacePhotoCard(place: place, open: { opened = place }) { actions(place) }
        }
    }

    @ViewBuilder
    private func actions(_ place: Location) -> some View {
        Button("Edit", systemImage: "pencil") { editing = (place, false) }
        Button("Add Photo", systemImage: "photo.badge.plus") { editing = (place, true) }
        Divider()
        Button("Share", systemImage: "square.and.arrow.up") { vm.shareLocation(location: place) }
        Button("Duplicate", systemImage: "plus.square.on.square") { vm.duplicateLocation(location: place) }
        Button("Collections", systemImage: "rectangle.stack") { managing = place }
        Button("Delete", systemImage: "trash", role: .destructive) { deleting = place }
    }

    /// Android's Country sort: a heading per country, with its flag and how many places are in it.
    @ViewBuilder
    private var byCountry: some View {
        switch countryGroups.map({ onEnum(of: $0) }) {
        case .ready(let r)?:
            if r.groups.isEmpty {
                ContentUnavailableView {
                    Label("No places match", systemImage: "mappin.slash")
                } actions: {
                    Button("Show All") { query = ""; vm.clearFilters() }.buttonStyle(.glass)
                }
            } else {
                LazyVStack(alignment: .leading, spacing: 8) {
                    ForEach(Array(r.groups.enumerated()), id: \.offset) { _, group in
                        let title = group.country.map { name in group.countryCode.map { "\(flag($0)) \(name)" } ?? name } ?? "No country"
                        SectionLabel(text: title, trailing: "\(group.locations.count)").padding(.top, 6)
                        VStack(spacing: layout == .rows ? 10 : 14) {
                            ForEach(group.locations, id: \.id) { place in item(place) }
                        }
                    }
                }
            }
        case .error(let e)?:
            ContentUnavailableView {
                Label("Couldn't load places", systemImage: "wifi.exclamationmark")
            } description: {
                Text(e.message)
            } actions: {
                Button("Try again") { presenter.refresh() }.buttonStyle(.glassProminent)
            }
        default:
            ProgressView().controlSize(.large).frame(maxWidth: .infinity).padding(.top, 80)
        }
    }
}

/// "Vestland, Norway": region and country, or what the place was saved with.
func whereabouts(_ place: Location) -> String {
    let parts = [place.region?.name, place.country?.name].compactMap { $0 }.filter { !$0.isEmpty }
    return parts.isEmpty ? (place.location ?? "") : parts.joined(separator: ", ")
}

/// The canvas colours categories by kind; a category's tone stays the same wherever it shows.
/// Green and coral are left out: they mean Visited and Planned.
func categoryTone(_ name: String) -> Theme.Tone {
    let tones: [Theme.Tone] = [.blue, .mint, .amber]
    let sum = name.unicodeScalars.reduce(0) { $0 + Int($1.value) }
    return tones[sum % tones.count]
}

/// "Visited" in green, or "Planned" in coral with the next visit's date when one is booked.
/// A visit today is not "next": the server already counts the place as visited, as the list does.
///
/// Without `undated` a place with no visit booked carries no tag: down a list, "Planned" on row
/// after row said nothing that the missing "Visited" did not.
@ViewBuilder
func visitTag(_ place: Location, undated: Bool = true) -> some View {
    let today = Calendar.current.startOfDay(for: .now)
    let next = place.visits.compactMap { $0.startDate.flatMap(DayRange.day) }.filter { $0 > today }.min()
    if let next {
        ToneTag(text: "Planned · \(next.formatted(.dateTime.day().month(.abbreviated)))", tone: .coral)
    } else if place.isVisited {
        ToneTag(text: "Visited", tone: .green, systemImage: "checkmark")
    } else if undated {
        ToneTag(text: "Planned", tone: .coral)
    }
}

/// The canvas's inline search field: a frosted rounded box with a magnifier.
struct SearchField: View {
    @Binding var text: String
    let prompt: String
    var onSubmit: () -> Void = {}

    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass").font(.subheadline.weight(.semibold)).foregroundStyle(Theme.muted)
            TextField(prompt, text: $text)
                .submitLabel(.search)
                .onSubmit(onSubmit)
                .autocorrectionDisabled()
                .foregroundStyle(Theme.ink)
            if !text.isEmpty {
                Button { text = "" } label: { Image(systemName: "xmark.circle.fill").foregroundStyle(Theme.glyph) }
                    .accessibilityLabel("Clear search")
            }
        }
        .padding(.horizontal, 12)
        .frame(minHeight: 40)
        .mistCard(radius: Theme.Radius.field)
    }
}
