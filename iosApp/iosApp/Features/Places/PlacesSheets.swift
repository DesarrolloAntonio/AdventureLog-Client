import SwiftUI
import ComposeApp

/// What the three pills under Places' search open, as Android splits them: Sort, Categories and
/// Filters, each the iOS way. Sort is a menu with ticks; Categories and Filters are sheets with
/// grouped lists. Sort and Categories change the list as they are tapped; Filters waits for Apply.

// MARK: - Sort

/// The Sort pill's menu: the field, then which way, in words that fit the field ("A → Z",
/// "Newest first"). Picking a field puts it in its natural direction.
struct PlacesSortMenu: View {
    let vm: LocationsViewModel
    let filters: LocationFilters?

    var body: some View {
        let field = filters?.sortField ?? .updatedAt
        let direction = filters?.sortDirection ?? .descending
        let active = field != .updatedAt || direction != .descending
        Menu {
            Picker("Sort by", selection: Binding(get: { field }, set: { apply($0, PlaceSort.natural($0)) })) {
                ForEach(PlaceSort.fields, id: \.self) { f in
                    Label(PlaceSort.name(f), systemImage: PlaceSort.icon(f)).tag(f)
                }
            }
            Picker("Direction", selection: Binding(get: { direction }, set: { apply(field, $0) })) {
                let words = PlaceSort.directionWords(field)
                Text(words.ascending).tag(SortDirection.ascending)
                Text(words.descending).tag(SortDirection.descending)
            }
        } label: {
            PillLabel(title: PlaceSort.short(field), systemImage: direction == .ascending ? "arrow.up" : "arrow.down",
                      active: active)
        }
        .pillBackground(active)
        .disabled(filters == nil)
        .accessibilityLabel("Sort, \(PlaceSort.name(field)), \(PlaceSort.directionWord(field, direction))")
    }

    private func apply(_ field: LocationSortField, _ direction: SortDirection) {
        guard let filters else { return }
        vm.onFiltersChanged(filters: filters.doCopy(
            categoryNames: filters.categoryNames, sortField: field, sortDirection: direction,
            visitedFilter: filters.visitedFilter, includeCollections: filters.includeCollections
        ))
    }
}

/// Names, icons and natural directions of Places' sort fields, as Android words them.
enum PlaceSort {
    static let fields: [LocationSortField] = [.updatedAt, .visitDate, .name, .rating, .country]

    static func name(_ field: LocationSortField) -> String {
        switch field {
        case .visitDate: "Visit date"
        case .name: "Name"
        case .rating: "Rating"
        case .country: "Country"
        default: "Recently updated"
        }
    }

    /// The pill's word: "Updated".
    static func short(_ field: LocationSortField) -> String {
        field == .updatedAt ? "Updated" : name(field)
    }

    static func icon(_ field: LocationSortField) -> String {
        switch field {
        case .visitDate: "calendar"
        case .name: "textformat"
        case .rating: "star"
        case .country: "globe"
        default: "clock.arrow.circlepath"
        }
    }

    static func natural(_ field: LocationSortField) -> SortDirection {
        field == .name || field == .country ? .ascending : .descending
    }

    static func directionWord(_ field: LocationSortField, _ direction: SortDirection) -> String {
        let words = directionWords(field)
        return direction == .ascending ? words.ascending : words.descending
    }

    static func directionWords(_ field: LocationSortField) -> (ascending: String, descending: String) {
        switch field {
        case .name, .country: ("A → Z", "Z → A")
        case .rating: ("Lowest first", "Highest first")
        default: ("Oldest first", "Newest first")
        }
    }
}

// MARK: - Categories

/// Every category as a grouped list with a search field, so a library with thousands of them is a
/// scroll and a few letters, not a wall of chips. Each row says how many places use it; a tap
/// ticks it. Swipe or long-press a row to change or delete it; New Category is at the end.
struct CategoryList: View {
    let vm: LocationsViewModel
    @Binding var selected: Set<String>
    /// Called after each tick, for sheets that apply at once.
    var onChange: (Set<String>) -> Void = { _ in }

    @State private var categories: LocationsViewModel.CategoriesState = LocationsViewModel.CategoriesStateLoading.shared
    @State private var query = ""
    @State private var editing: (id: String?, name: String, icon: String)?
    @State private var deleting: ComposeApp.Category?
    @State private var error: String?

    var body: some View {
        List {
            switch onEnum(of: categories) {
            case .loading:
                ProgressView().frame(maxWidth: .infinity).listRowBackground(Color.clear)
            case .error(let e):
                Section {
                    Text(e.message).foregroundStyle(.secondary)
                    Button("Try again") { vm.retryLoadCategories() }
                }
            case .success(let s):
                let shown = s.categories.filter {
                    query.isEmpty || $0.displayName.localizedCaseInsensitiveContains(query) || $0.name.localizedCaseInsensitiveContains(query)
                }
                Section {
                    if shown.isEmpty {
                        Text(s.categories.isEmpty ? "No categories yet" : "No category called “\(query)”")
                            .foregroundStyle(.secondary)
                    }
                    ForEach(shown, id: \.id) { row($0) }
                }
                Section {
                    Button("New Category", systemImage: "plus") { editing = (nil, "", "") }
                        .accessibilityIdentifier("newCategory")
                }
            }
        }
        .searchable(text: $query, placement: .navigationBarDrawer(displayMode: .always), prompt: "Search categories")
        .task { for await c in vm.categoriesState { categories = c } }
        .task {
            for await op in vm.categoryOperationState {
                if case .error(let e) = onEnum(of: op) { error = e.message; vm.clearCategoryOperationState() }
            }
        }
        .alert(editing?.id == nil ? "New Category" : "Edit Category",
               isPresented: Binding(get: { editing != nil }, set: { if !$0 { editing = nil } })) {
            TextField("Name", text: Binding(get: { editing?.name ?? "" }, set: { editing?.name = $0 }))
            TextField("Emoji", text: Binding(get: { editing?.icon ?? "" }, set: { editing?.icon = $0 }))
            Button("Cancel", role: .cancel) {}
            Button(editing?.id == nil ? "Create" : "Save") { save() }
        }
        .confirmationDialog("Delete \(deleting?.displayName ?? "")?",
                            isPresented: Binding(get: { deleting != nil }, set: { if !$0 { deleting = nil } }),
                            titleVisibility: .visible) {
            Button("Delete Category", role: .destructive) {
                guard let category = deleting else { return }
                selected.remove(category.name)
                onChange(selected)
                vm.deleteCategory(categoryId: category.id)
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            let places = Int(deleting?.numAdventures ?? "") ?? 0
            Text(places == 0 ? "No place uses it. This can't be undone."
                 : "\(places) \(places == 1 ? "place uses" : "places use") it. This can't be undone.")
        }
        .alert(error ?? "", isPresented: Binding(get: { error != nil }, set: { if !$0 { error = nil } })) {
            Button("OK", role: .cancel) {}
        }
    }

    private func row(_ category: ComposeApp.Category) -> some View {
        let on = selected.contains(category.name)
        let places = Int(category.numAdventures) ?? 0
        return Button {
            if on { selected.remove(category.name) } else { selected.insert(category.name) }
            onChange(selected)
        } label: {
            HStack(spacing: 12) {
                Text(category.icon.isEmpty ? "📍" : category.icon).font(.title3)
                VStack(alignment: .leading, spacing: 1) {
                    Text(category.displayName).foregroundStyle(Theme.ink)
                    Text(places == 1 ? "1 place" : "\(places) places").font(.footnote).foregroundStyle(Theme.muted)
                }
                Spacer(minLength: 8)
                if on { Image(systemName: "checkmark").font(.body.weight(.semibold)).foregroundStyle(Theme.accent) }
            }
            .contentShape(.rect)
        }
        .accessibilityAddTraits(on ? .isSelected : [])
        .swipeActions {
            Button("Delete", systemImage: "trash", role: .destructive) { deleting = category }
            Button("Edit", systemImage: "pencil") { editing = (category.id, category.displayName, category.icon) }
        }
        .contextMenu {
            Button("Edit", systemImage: "pencil") { editing = (category.id, category.displayName, category.icon) }
            Button("Delete", systemImage: "trash", role: .destructive) { deleting = category }
        }
    }

    private func save() {
        guard let edit = editing else { return }
        let name = edit.name.trimmingCharacters(in: .whitespaces)
        guard !name.isEmpty else { return }
        let typed = edit.icon.trimmingCharacters(in: .whitespaces)
        let icon = typed.isEmpty ? "📍" : String(typed.prefix(2))
        if let id = edit.id { vm.updateCategory(categoryId: id, name: name, icon: icon) } else { vm.createCategory(name: name, icon: icon) }
    }
}

/// The Category pill's sheet: the list above, ticked as it is tapped, with Clear.
struct PlacesCategorySheet: View {
    let vm: LocationsViewModel
    let filters: LocationFilters
    @State private var selected: Set<String>
    @Environment(\.dismiss) private var dismiss

    init(vm: LocationsViewModel, filters: LocationFilters) {
        self.vm = vm
        self.filters = filters
        _selected = State(initialValue: Set(filters.categoryNames))
    }

    var body: some View {
        NavigationStack {
            CategoryList(vm: vm, selected: $selected) { apply($0) }
                .navigationTitle("Categories")
                .navigationSubtitle(selected.isEmpty ? "All categories" : (selected.count == 1 ? "1 selected" : "\(selected.count) selected"))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Clear") { selected = []; apply([]) }.disabled(selected.isEmpty)
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done", systemImage: "checkmark") { dismiss() }
                    }
                }
        }
        .presentationDetents([.medium, .large])
    }

    private func apply(_ names: Set<String>) {
        vm.onFiltersChanged(filters: filters.doCopy(
            categoryNames: names.sorted(), sortField: filters.sortField, sortDirection: filters.sortDirection,
            visitedFilter: filters.visitedFilter, includeCollections: filters.includeCollections
        ))
    }
}

// MARK: - Filters

/// The Filters pill's sheet, as Android's: the categories and whether places filed in collections
/// count, applied together. The categories are a row that opens the same searchable list, so this
/// sheet stays short however many there are.
struct PlacesFiltersSheet: View {
    let vm: LocationsViewModel
    let filters: LocationFilters
    /// For their names: the filters hold the categories' keys ("nature"), not what they are called.
    var categories: [ComposeApp.Category] = []
    @State private var selected: Set<String>
    @State private var includeCollections: Bool
    @Environment(\.dismiss) private var dismiss

    init(vm: LocationsViewModel, filters: LocationFilters, categories: [ComposeApp.Category]) {
        self.vm = vm
        self.filters = filters
        self.categories = categories
        _selected = State(initialValue: Set(filters.categoryNames))
        _includeCollections = State(initialValue: filters.includeCollections)
    }

    private var pickedNames: String {
        selected.map { key in categories.first { $0.name == key }?.displayName ?? key }
            .sorted().joined(separator: ", ")
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    NavigationLink {
                        CategoryList(vm: vm, selected: $selected)
                            .navigationTitle("Categories")
                            .navigationBarTitleDisplayMode(.inline)
                    } label: {
                        LabeledContent("Categories", value: selected.isEmpty ? "All" : pickedNames)
                    }
                }
                Section {
                    Toggle(isOn: $includeCollections) {
                        Text("Places in collections")
                        Text("Show the places that belong to a collection too")
                    }
                    .tint(Theme.accent)
                }
                Section {
                    Button("Reset Filters") { selected = []; includeCollections = true }
                        .disabled(selected.isEmpty && includeCollections)
                }
            }
            .navigationTitle("Filters")
            .navigationSubtitle(summary)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel", systemImage: "xmark") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Apply", systemImage: "checkmark") { apply(); dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private var summary: String {
        let n = selected.count + (includeCollections ? 0 : 1)
        return n == 0 ? "No filters applied" : (n == 1 ? "1 filter" : "\(n) filters")
    }

    private func apply() {
        vm.onFiltersChanged(filters: filters.doCopy(
            categoryNames: selected.sorted(), sortField: filters.sortField, sortDirection: filters.sortDirection,
            visitedFilter: filters.visitedFilter, includeCollections: includeCollections
        ))
    }
}
